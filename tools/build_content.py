#!/usr/bin/env python3
"""
Builds app/src/main/assets/content.db (and the bundled syllable recordings)
from open data sources:

  * CC-CEDICT (CC BY-SA 4.0)                   -> dictionary + readings
  * complete-hsk-vocabulary (MIT)              -> HSK 2.0 levels (tags o1..o6) and HSK 3.0 levels (n1..n7, 7 = 7–9)
  * Lingua Libre / Wikimedia Commons (CC0, CC BY, CC BY-SA per speaker)
                                               -> native word audio from several speakers
  * hugolpz/audio-cmn (CC BY-SA 4.0)           -> native word audio (Yue Tan) and
                                                  syllable audio (Chen Wang)
  * Tatoeba (sentences CC BY 2.0 FR; audio per contributor) -> native sentences

Usage:  python tools/build_content.py            (downloads into tools/.cache)
        python tools/build_content.py --no-syllables   (skip mp3 download)

Requires: pypinyin, jieba (pip install -r tools/requirements.txt)
"""
import argparse
import bz2
import concurrent.futures as cf
import gzip
import io
import json
import time
import os
import re
import sqlite3
import sys
import tarfile
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(ROOT, "tools", ".cache")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
OUT_DB = os.path.join(ASSETS, "content.db")
SYL_DIR = os.path.join(ASSETS, "syllables")

UA = {"User-Agent": "tone-trainer-content-builder/1.0"}
TATOEBA = "https://downloads.tatoeba.org/exports"
SOURCES = {
    "cedict.txt.gz": "https://www.mdbg.net/chinese/export/cedict/cedict_1_0_ts_utf-8_mdbg.txt.gz",
    "hsk.json": "https://raw.githubusercontent.com/drkameleon/complete-hsk-vocabulary/main/complete.min.json",
    "cmn_sentences.tsv.bz2": f"{TATOEBA}/per_language/cmn/cmn_sentences.tsv.bz2",
    "cmn-por_links.tsv.bz2": f"{TATOEBA}/per_language/cmn/cmn-por_links.tsv.bz2",
    "cmn-eng_links.tsv.bz2": f"{TATOEBA}/per_language/cmn/cmn-eng_links.tsv.bz2",
    "por_sentences.tsv.bz2": f"{TATOEBA}/per_language/por/por_sentences.tsv.bz2",
    "eng_sentences.tsv.bz2": f"{TATOEBA}/per_language/eng/eng_sentences.tsv.bz2",
    "sentences_with_audio.tar.bz2": f"{TATOEBA}/sentences_with_audio.tar.bz2",
    "transcriptions.tar.bz2": f"{TATOEBA}/transcriptions.tar.bz2",
}
AUDIO_CMN_API = "https://api.github.com/repos/hugolpz/audio-cmn"
AUDIO_CMN_RAW = "https://raw.githubusercontent.com/hugolpz/audio-cmn/master"

# Speakers whose recordings are mostly traditional-script sentences are very likely
# Taiwanese; they are kept but flagged (disabled by default in the app).
TRAD_FLAG_RATIO = 0.5

HAN = re.compile(r"[\u3400-\u9fff\uf900-\ufaff]")
PUNCT = set("，。！？、；：“”‘’（）《》…—,.!?;:\"'()~～·「」『』 ")


def log(*a):
    print(*a, flush=True)


def fetch(name):
    os.makedirs(CACHE, exist_ok=True)
    path = os.path.join(CACHE, name)
    if not os.path.exists(path):
        log("downloading", SOURCES[name])
        req = urllib.request.Request(SOURCES[name], headers=UA)
        with urllib.request.urlopen(req, timeout=300) as r, open(path + ".part", "wb") as f:
            while True:
                b = r.read(1 << 20)
                if not b:
                    break
                f.write(b)
        os.replace(path + ".part", path)
    return path


def open_text(name):
    path = fetch(name)
    if name.endswith(".gz"):
        return io.TextIOWrapper(gzip.open(path), encoding="utf-8")
    if name.endswith(".tsv.bz2"):
        return io.TextIOWrapper(bz2.open(path), encoding="utf-8")
    if name.endswith(".tar.bz2"):
        tf = tarfile.open(path, "r:bz2")
        member = next(m for m in tf.getmembers() if m.isfile())
        return io.TextIOWrapper(tf.extractfile(member), encoding="utf-8")
    return open(path, encoding="utf-8")


# ---------------------------------------------------------------- pinyin utils
SYL_RE = re.compile(r"([a-zü:v]+?r?)([1-5])", re.I)


def norm_syllables(pinyin_num):
    """'Yi1 dian3 r5' -> ['yi1','dianr3'] ; u: -> v. Returns None if invalid."""
    out = []
    for raw in pinyin_num.replace(",", " ").split():
        s = raw.lower().replace("u:", "v").replace("ü", "v")
        if s == "r5" and out:  # erhua merges into previous syllable
            prev = out[-1]
            out[-1] = prev[:-1] + "r" + prev[-1]
            continue
        m = re.fullmatch(r"([a-z]+)([1-5])", s)
        if not m:
            return None
        out.append(s)
    return out


def syl_base(s):
    b = s[:-1]
    return b[:-1] if b.endswith("r") and b not in ("er",) and len(b) > 1 else b


# ---------------------------------------------------------------- dictionary
def load_cedict():
    entries = []
    rx = re.compile(r"^(\S+) (\S+) \[([^\]]*)\] /(.*)/\s*$")
    for line in open_text("cedict.txt.gz"):
        if line.startswith("#"):
            continue
        m = rx.match(line)
        if not m:
            continue
        trad, simp, py, defs = m.groups()
        sy = norm_syllables(py)
        if not sy:
            continue
        if not all(HAN.match(c) for c in simp):
            continue
        # characters vs syllables must align (erhua 儿 counts as merged)
        merges = sum(1 for x in sy if x[:-1].endswith("r") and x[:-1] != "er")
        if len(simp) != len(sy) + merges:
            continue
        entries.append({
            "trad": trad, "simp": simp, "sy": sy, "proper": py[:1].isupper(),
            "defs": defs.split("/"), "taiwan": "Taiwan pr." in defs,
        })
    return entries


def load_hsk3():
    """HSK 3.0 (2021) levels 1–6 plus the combined 7–9 band, stored as 7."""
    data = json.load(open_text("hsk.json"))
    level, readings, freq = {}, {}, {}
    for e in data:
        new = [int(x[1:]) for x in e["l"] if x.startswith("n")]
        if not new:
            continue
        s = e["s"]
        level[s] = min(level.get(s, 9), min(new))
        freq[s] = e.get("q", 999999)
        for f in e["f"]:
            sy = norm_syllables(f["i"]["n"])
            if sy:
                readings.setdefault(s, set()).add(" ".join(sy))
    return level, readings, freq


def load_hsk():
    data = json.load(open_text("hsk.json"))
    level = {}
    readings = {}
    freq = {}
    for e in data:
        old = [int(x[1:]) for x in e["l"] if x.startswith("o")]
        if not old:
            continue
        lv = min(old)
        s = e["s"]
        level[s] = min(level.get(s, 9), lv)
        freq[s] = e.get("q", 999999)
        for f in e["f"]:
            sy = norm_syllables(f["i"]["n"])
            if sy:
                readings.setdefault(s, set()).add(" ".join(sy))
    return level, readings, freq


# ---------------------------------------------------------------- Lingua Libre
COMMONS_API = "https://commons.wikimedia.org/w/api.php"
LL_CATEGORY = "Category:Lingua Libre pronunciation-cmn"
LL_FLAG_RATIO = 0.2   # share of traditional-only words that marks a likely Taiwan/HK speaker


def lingua_libre_files():
    """All files of the Mandarin Lingua Libre category with URL and licence (cached)."""
    cache = os.path.join(CACHE, "lingualibre-cmn.json")
    if os.path.exists(cache):
        return json.load(open(cache, encoding="utf-8"))
    out, cont = [], {}
    while True:
        q = {"action": "query", "generator": "categorymembers", "gcmtitle": LL_CATEGORY, "gcmtype": "file",
             "gcmlimit": "50", "prop": "imageinfo", "iiprop": "url|extmetadata",
             "iiextmetadatafilter": "LicenseShortName", "format": "json", **cont}
        for attempt in range(6):
            try:
                req = urllib.request.Request(COMMONS_API + "?" + urllib.parse.urlencode(q), headers=UA)
                d = json.load(urllib.request.urlopen(req, timeout=60))
                break
            except urllib.error.HTTPError as e:
                if e.code != 429:
                    raise
                time.sleep(10 * (attempt + 1))
        for pg in d.get("query", {}).get("pages", {}).values():
            ii = (pg.get("imageinfo") or [{}])[0]
            lic = ii.get("extmetadata", {}).get("LicenseShortName", {}).get("value", "")
            out.append({"title": pg["title"], "url": ii.get("url", ""), "license": lic})
        if "continue" not in d:
            break
        cont = {k: v for k, v in d["continue"].items()}
        time.sleep(1.5)
    json.dump(out, open(cache, "w", encoding="utf-8"), ensure_ascii=False)
    return out


def add_lingua_libre(c, by_simp, hsk_readings):
    """Adds unambiguous simplified-Chinese word recordings from Lingua Libre (streamed as MP3)."""
    files = lingua_libre_files()
    trad_only = {e["trad"] for es in by_simp.values() for e in es if e["trad"] != e["simp"]} - set(by_simp)
    per = {}
    for f in files:
        # LL-Q9192 (cmn)-<speaker>-<word>.wav ; Q9192 = Mandarin (Q727694 = Taiwanese Mandarin is skipped)
        m = re.match(r"File:LL-Q9192 \(cmn\)-(.+?)-(.+)\.(wav|ogg|mp3|flac)$", f["title"])
        if not m or not f["url"]:
            continue
        spk, word = m.group(1), m.group(2).strip()
        st = per.setdefault(spk, {"n": 0, "trad": 0, "rows": [], "lic": {}})
        st["n"] += 1
        st["lic"][f["license"]] = st["lic"].get(f["license"], 0) + 1
        if word in trad_only or any(ch in trad_only for ch in word):
            st["trad"] += 1
            continue
        if not all(HAN.match(ch) for ch in word) or word not in by_simp:
            continue
        readings = {" ".join(e["sy"]) for e in by_simp[word] if not e["proper"]} or \
                   {" ".join(e["sy"]) for e in by_simp[word]}
        hr = hsk_readings.get(word, set()) & readings
        if len(readings) == 1:
            py = next(iter(readings))
        elif len(hr) == 1:
            py = next(iter(hr))
        else:
            continue
        if any(e["taiwan"] for e in by_simp[word]):
            continue
        # Commons serves an MP3 transcode next to every WAV: ~7x smaller
        u = f["url"].split("?")[0]
        head, name = u.rsplit("/", 1)
        mp3 = head.replace("/wikipedia/commons/", "/wikipedia/commons/transcoded/") + f"/{name}/{name}.mp3" \
            if not name.lower().endswith(".mp3") else u
        st["rows"].append((word, py, spk, mp3))
    total = 0
    for spk, st in sorted(per.items(), key=lambda x: -x[1]["n"]):
        if not st["rows"]:
            continue
        ratio = st["trad"] / st["n"]
        flagged = int(ratio >= LL_FLAG_RATIO)
        lic = max(st["lic"].items(), key=lambda x: x[1])[0] or "licença livre (Lingua Libre)"
        c.executemany("INSERT INTO word_audio(simp,pinyin,speaker,url) VALUES (?,?,?,?)", st["rows"])
        note = "Lingua Libre (Wikimedia Commons) — palavras" + \
            (" — muitas formas tradicionais (provável Taiwan/HK)" if flagged else "")
        c.execute("INSERT INTO speakers VALUES (?,?,?,?,?,?,?)",
                  (spk, "word", len(st["rows"]), ratio, flagged, lic, note))
        total += len(st["rows"])
        log(f"  Lingua Libre {spk}: {len(st['rows'])} of {st['n']} files, traditional {ratio:.0%}, {lic}"
            + (" [flagged]" if flagged else ""))
    log("Lingua Libre word audio:", total)
    return total


# ---------------------------------------------------------------- audio-cmn
def audio_cmn_tree(folder):
    cache = os.path.join(CACHE, f"audio-cmn-{folder}.json")
    if not os.path.exists(cache):
        req = urllib.request.Request(f"{AUDIO_CMN_API}/contents/", headers=UA)
        root = json.load(urllib.request.urlopen(req, timeout=60))
        sha = next(x["sha"] for x in root if x["path"] == folder)
        req = urllib.request.Request(f"{AUDIO_CMN_API}/git/trees/{sha}?recursive=1", headers=UA)
        tree = json.load(urllib.request.urlopen(req, timeout=120))
        files = [t["path"] for t in tree["tree"] if t["type"] == "blob"]
        json.dump(files, open(cache, "w", encoding="utf-8"), ensure_ascii=False)
    return json.load(open(cache, encoding="utf-8"))


def download_syllables(names):
    os.makedirs(SYL_DIR, exist_ok=True)

    def one(n):
        dst = os.path.join(SYL_DIR, n)
        if os.path.exists(dst):
            return
        url = f"{AUDIO_CMN_RAW}/24k-abr/syllabs/cmn-{n}"
        req = urllib.request.Request(url, headers=UA)
        data = urllib.request.urlopen(req, timeout=60).read()
        open(dst, "wb").write(data)

    with cf.ThreadPoolExecutor(16) as ex:
        list(ex.map(one, names))


# ---------------------------------------------------------------- build
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--no-syllables", action="store_true")
    args = ap.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")

    log("CC-CEDICT…")
    ced = load_cedict()
    hsk_level, hsk_readings, hsk_freq = load_hsk()
    hsk3_level, hsk3_readings, hsk3_freq = load_hsk3()
    log(len(hsk3_level), "HSK 3.0 words")
    log(len(ced), "entries;", len(hsk_level), "HSK 2.0 words")

    # readings per simplified headword (common-noun readings preferred)
    by_simp = {}
    for e in ced:
        by_simp.setdefault(e["simp"], []).append(e)
    simp_set = set(by_simp)
    trad_only_chars = set()
    simp_chars = set()
    for e in ced:
        if len(e["trad"]) == len(e["simp"]):
            for a, b in zip(e["trad"], e["simp"]):
                simp_chars.add(b)
                if a != b:
                    trad_only_chars.add(a)
    trad_only_chars -= simp_chars
    trad_to_simp = {}
    for e in ced:
        if e["trad"] != e["simp"] and e["trad"] not in simp_set:
            trad_to_simp.setdefault(e["trad"], e["simp"])

    if os.path.exists(OUT_DB):
        os.remove(OUT_DB)
    os.makedirs(ASSETS, exist_ok=True)
    db = sqlite3.connect(OUT_DB)
    c = db.cursor()
    c.executescript("""
    CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT);
    CREATE TABLE words(
        id INTEGER PRIMARY KEY, simp TEXT NOT NULL, trad TEXT NOT NULL,
        pinyin TEXT NOT NULL, plain TEXT NOT NULL, defs TEXT NOT NULL,
        hsk INTEGER NOT NULL DEFAULT 0, freq INTEGER NOT NULL DEFAULT 999999,
        proper INTEGER NOT NULL DEFAULT 0, taiwan INTEGER NOT NULL DEFAULT 0,
        nread INTEGER NOT NULL DEFAULT 1, hsk3 INTEGER NOT NULL DEFAULT 0,
        freq3 INTEGER NOT NULL DEFAULT 999999);
    CREATE TABLE word_audio(
        id INTEGER PRIMARY KEY, simp TEXT NOT NULL, pinyin TEXT NOT NULL,
        speaker TEXT NOT NULL, url TEXT NOT NULL);
    CREATE TABLE syllables(pinyin TEXT PRIMARY KEY, asset TEXT NOT NULL);
    CREATE TABLE speakers(
        name TEXT PRIMARY KEY, kind TEXT NOT NULL, items INTEGER NOT NULL,
        trad_ratio REAL NOT NULL, flagged INTEGER NOT NULL, license TEXT NOT NULL,
        note TEXT NOT NULL);
    CREATE TABLE sentences(
        id INTEGER PRIMARY KEY, text TEXT NOT NULL, tokens TEXT NOT NULL,
        nsyl INTEGER NOT NULL, hsk INTEGER NOT NULL, tr_pt TEXT, tr_en TEXT,
        speaker TEXT NOT NULL, audio_id INTEGER NOT NULL, license TEXT NOT NULL,
        orig_script TEXT NOT NULL, hsk3 INTEGER NOT NULL);
    """)

    # ---- words
    rows = []
    for simp, es in by_simp.items():
        distinct = {" ".join(e["sy"]) for e in es}
        def level_of(levels, readings_of, e, py):
            hl = levels.get(simp, 0)
            hr = readings_of.get(simp, set())
            lv = hl if hl and (not hr or py in hr or len(distinct) == 1) else 0
            if lv and e["proper"] and not (py in hr):
                lv = 0
            return lv
        for e in es:
            py = " ".join(e["sy"])
            lv = level_of(hsk_level, hsk_readings, e, py)
            lv3 = level_of(hsk3_level, hsk3_readings, e, py)
            plain = "".join(syl_base(s) for s in e["sy"])
            rows.append((simp, e["trad"], py, plain, "/".join(e["defs"]), lv,
                         hsk_freq.get(simp, 999999) if lv else 999999,
                         int(e["proper"]), int(e["taiwan"]), len(distinct), lv3,
                         hsk3_freq.get(simp, 999999) if lv3 else 999999))
    c.executemany("INSERT INTO words(simp,trad,pinyin,plain,defs,hsk,freq,proper,taiwan,nread,hsk3,freq3)"
                  " VALUES (?,?,?,?,?,?,?,?,?,?,?,?)", rows)
    c.execute("CREATE INDEX w_simp ON words(simp)")
    c.execute("CREATE INDEX w_plain ON words(plain)")
    c.execute("CREATE INDEX w_pinyin ON words(pinyin)")
    c.execute("CREATE INDEX w_hsk ON words(hsk)")
    c.execute("CREATE INDEX w_hsk3 ON words(hsk3)")
    log("words:", len(rows))

    # ---- syllables (Chen Wang)
    syl_files = [p.split("/", 1)[1] for p in audio_cmn_tree("24k-abr") if p.startswith("syllabs/cmn-")]
    syl_files = [f for f in syl_files if not f.startswith("cmn-_") and re.fullmatch(r"cmn-[a-z]+[1-4]\.mp3", f)]
    names = [f[4:] for f in syl_files]
    valid_bases = {n[:-5] for n in names}
    if not args.no_syllables:
        log("downloading", len(names), "syllable files…")
        download_syllables(names)
    c.executemany("INSERT INTO syllables VALUES (?,?)", [(n[:-4], "syllables/" + n) for n in names])

    # ---- HSK word audio (Yue Tan): only words whose reading is unambiguous
    hsk_files = [p.split("/", 1)[1] for p in audio_cmn_tree("64k") if p.startswith("hsk/cmn-")]
    wa = 0
    for f in hsk_files:
        word = f[4:-4]
        if "_" in word or word not in by_simp:
            continue
        readings = {" ".join(e["sy"]) for e in by_simp[word] if not e["proper"]} or \
                   {" ".join(e["sy"]) for e in by_simp[word]}
        hr = hsk_readings.get(word, set()) & readings
        if len(readings) == 1:
            py = next(iter(readings))
        elif len(hr) == 1:
            py = next(iter(hr))
        else:
            continue
        if any(e["taiwan"] for e in by_simp[word]):
            continue
        url = f"{AUDIO_CMN_RAW}/64k/hsk/{urllib.parse.quote(f)}"
        c.execute("INSERT INTO word_audio(simp,pinyin,speaker,url) VALUES (?,?,?,?)",
                  (word, py, "Yue Tan", url))
        wa += 1
    wa_ll = add_lingua_libre(c, by_simp, hsk_readings)
    c.execute("CREATE INDEX wa_py ON word_audio(pinyin)")
    c.execute("CREATE INDEX wa_simp ON word_audio(simp)")
    log("word audio:", wa)
    c.execute("INSERT INTO speakers VALUES (?,?,?,?,?,?,?)",
              ("Yue Tan", "word", wa, 0.0, 0, "CC BY-SA 4.0",
               "audio-cmn (Yue Tan, Nicolas Vion, Hugo Lopez) — palavras HSK"))
    c.execute("INSERT INTO speakers VALUES (?,?,?,?,?,?,?)",
              ("Chen Wang", "syllable", len(names), 0.0, 0, "CC BY-SA 4.0",
               "audio-cmn (Chen Wang, Hugo Lopez) — todas as sílabas, 4 tons"))

    # ---- sentences
    log("Tatoeba…")
    cmn = {}
    for line in open_text("cmn_sentences.tsv.bz2"):
        p = line.rstrip("\n").split("\t")
        if len(p) == 3:
            cmn[p[0]] = p[2]
    audio = {}
    for line in open_text("sentences_with_audio.tar.bz2"):
        p = line.rstrip("\n").split("\t")
        if len(p) >= 4 and p[0] in cmn and p[0] not in audio:
            audio[p[0]] = (int(p[1]), p[2], p[3])
    trans = {}
    for line in open_text("transcriptions.tar.bz2"):
        p = line.rstrip("\n").split("\t")
        if len(p) >= 5 and p[0] in audio and p[1] == "cmn":
            trans.setdefault(p[0], {})[p[2]] = p[4]
    links = {"por": {}, "eng": {}}
    need = {"por": set(), "eng": set()}
    for lang in ("por", "eng"):
        for line in open_text(f"cmn-{lang}_links.tsv.bz2"):
            a, b = line.rstrip("\n").split("\t")
            if a in audio:
                links[lang].setdefault(a, []).append(b)
                need[lang].add(b)
    texts = {"por": {}, "eng": {}}
    for lang in ("por", "eng"):
        for line in open_text(f"{lang}_sentences.tsv.bz2"):
            p = line.rstrip("\n").split("\t")
            if len(p) == 3 and p[0] in need[lang]:
                texts[lang][p[0]] = p[2]

    from pypinyin import lazy_pinyin, Style
    import jieba
    jieba.setLogLevel(60)

    def word_level(w, hsk_words=hsk_level, above=7):
        if w in hsk_words:
            return hsk_words[w]
        # max-match decomposition into HSK words
        best = [0] + [99] * len(w)
        for i in range(len(w)):
            if best[i] >= 99:
                continue
            for j in range(i + 1, len(w) + 1):
                sub = w[i:j]
                if sub in hsk_words:
                    best[j] = min(best[j], max(best[i], hsk_words[sub]))
        return best[len(w)] if best[len(w)] < 99 else above

    def tokens_from_latn(text, latn):
        """Align Tatoeba's numbered pinyin (word-grouped) with the characters."""
        groups = latn.split()
        toks = []
        i = 0
        for g in groups:
            sy = re.findall(r"[A-Za-züÜv:]+[1-5]", g)
            if not sy:
                # punctuation group: consume matching non-Han chars
                while i < len(text) and not HAN.match(text[i]):
                    toks.append({"t": text[i]})
                    i += 1
                continue
            while i < len(text) and not HAN.match(text[i]):
                toks.append({"t": text[i]})
                i += 1
            norm = norm_syllables(" ".join(sy))
            if not norm:
                return None
            # erhua written as 'dianr3' or 'dian3r5'
            nchar = 0
            w = ""
            for s in norm:
                if i + nchar >= len(text) or not HAN.match(text[i + nchar]):
                    return None
                w += text[i + nchar]
                nchar += 1
                if s[-2] == "r" and s[:-1] not in ("er",) and i + nchar < len(text) and text[i + nchar] == "儿":
                    w += "儿"
                    nchar += 1
            i += nchar
            # Tatoeba capitalises the first word of every sentence: only later
            # capitalised words are proper names
            is_name = sy[0][:1].isupper() and any("w" in t for t in toks)
            toks.append({"w": w, "p": " ".join(norm), "n": int(is_name)})
        while i < len(text):
            if HAN.match(text[i]):
                return None
            toks.append({"t": text[i]})
            i += 1
        return toks

    def tokens_from_pypinyin(text):
        toks = []
        for w in jieba.cut(text):
            if not HAN.search(w):
                for ch in w:
                    toks.append({"t": ch})
                continue
            if not all(HAN.match(ch) for ch in w):
                return None
            py = lazy_pinyin(w, style=Style.TONE3, neutral_tone_with_five=True)
            sy = norm_syllables(" ".join(py))
            if not sy or len(sy) != len(w):
                return None
            toks.append({"w": w, "p": " ".join(sy), "n": 0})
        return toks

    sent_rows = []
    spk_stats = {}
    for sid, (aid, user, lic) in audio.items():
        text = cmn[sid]
        is_trad = any(ch in trad_only_chars for ch in text)
        st = spk_stats.setdefault(user, [0, 0, lic])
        st[0] += 1
        st[1] += int(is_trad)
        if re.search(r"[0-9A-Za-z０-９Ａ-Ｚａ-ｚ]", text):
            continue
        tr = trans.get(sid, {})
        simp = tr.get("Hans") if is_trad else text
        if not simp:
            continue
        if any(not HAN.match(ch) and ch not in PUNCT for ch in simp):
            continue
        toks = None
        if tr.get("Latn"):
            toks = tokens_from_latn(simp, tr["Latn"])
        if toks is None:
            toks = tokens_from_pypinyin(simp)
        if toks is None:
            continue
        words = [t for t in toks if "w" in t]
        nsyl = sum(len(t["p"].split()) for t in words)
        if nsyl < 3 or nsyl > 28:
            continue
        lv = lv3 = 1
        for t in words:
            if t.get("n"):
                continue  # proper names don't count against the level
            lv = max(lv, word_level(t["w"]))
            lv3 = max(lv3, word_level(t["w"], hsk3_level, 8))
        pt = [texts["por"][x] for x in links["por"].get(sid, []) if x in texts["por"]]
        en = [texts["eng"][x] for x in links["eng"].get(sid, []) if x in texts["eng"]]
        if not pt and not en:
            continue
        sent_rows.append((int(sid), simp, json.dumps(toks, ensure_ascii=False, separators=(",", ":")),
                          nsyl, lv, pt[0] if pt else None, en[0] if en else None, user, aid,
                          lic or "sem licença livre (reprodução via tatoeba.org)",
                          "T" if is_trad else "S", lv3))
    c.executemany("INSERT INTO sentences VALUES (?,?,?,?,?,?,?,?,?,?,?,?)", sent_rows)
    c.execute("CREATE INDEX s_hsk ON sentences(hsk)")
    c.execute("CREATE INDEX s_hsk3 ON sentences(hsk3)")
    from collections import Counter
    log("sentences:", len(sent_rows), "HSK 2.0:", sorted(Counter(r[4] for r in sent_rows).items()),
        "HSK 3.0:", sorted(Counter(r[11] for r in sent_rows).items()))
    for user, (n, ntrad, lic) in spk_stats.items():
        ratio = ntrad / n if n else 0.0
        flagged = int(ratio >= TRAD_FLAG_RATIO)
        note = "Tatoeba — frases" + (" — maioria em caracteres tradicionais (provável Taiwan)" if flagged else "")
        c.execute("INSERT INTO speakers VALUES (?,?,?,?,?,?,?)",
                  (user, "sentence", sum(1 for r in sent_rows if r[7] == user), ratio, flagged,
                   lic or "sem licença livre (streaming de tatoeba.org)", note))
    c.execute("INSERT INTO meta VALUES ('version', '1')")
    db.commit()
    c.execute("VACUUM")
    db.close()
    log("wrote", OUT_DB, os.path.getsize(OUT_DB) // 1024, "KiB")


if __name__ == "__main__":
    main()
