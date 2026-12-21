# Data and audio licenses

The source code is MIT. The data files keep the licenses of their sources.

| What | Where | Source | License |
|---|---|---|---|
| Dictionary, pinyin | `assets/content.db` → `words` | [CC-CEDICT](https://www.mdbg.net/chinese/dictionary?page=cedict), MDBG | CC BY-SA 4.0 |
| HSK 2.0 levels | `assets/content.db` → `words.hsk` | [complete-hsk-vocabulary](https://github.com/drkameleon/complete-hsk-vocabulary), drkameleon | MIT |
| Syllable recordings (1,660 mp3) | `assets/syllables/` | [Audio-CMN](https://github.com/hugolpz/audio-cmn) (2015), Chen Wang, Hugo Pierre Lopez | CC BY-SA 4.0 |
| HSK word recordings (8,134) | streamed from GitHub, cached on device; only URLs are stored | Audio-CMN (2015), Yue Tan, Nicolas Vion, Hugo Pierre Lopez | CC BY-SA 4.0 |
| Sentences, translations, pinyin transcriptions | `assets/content.db` → `sentences` | [Tatoeba](https://tatoeba.org) | CC BY 2.0 FR |
| Sentence recordings | **not redistributed**: only the Tatoeba audio id is stored; the app plays `https://tatoeba.org/audio/download/<id>` | Tatoeba contributors (fucongcong, LeviHighway, GlossaMatik, zhoucantd) | per contributor, shown in the app. fucongcong's and LeviHighway's recordings have no free license, so they are only played from tatoeba.org and never copied into this repository. |

Recordings the user imports from their own `android.db` stay on the device. They are never uploaded.
