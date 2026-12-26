# Tons do Mandarim 声调 — Mandarin tone trainer (Android)

App Android (Kotlin + Jetpack Compose) para aprender a **ouvir** os tons do mandarim com gravações de falantes nativos.

## Exercícios

| Modo | O que faz |
|---|---|
| **Adivinhe os tons** | Toca uma palavra. Cada sílaba tem uma coluna com 5 botões (1º, 2º, 3º, 4º, neutro). Depois da resposta, a palavra aparece com caracteres, pinyin, significado, nível HSK e a voz. |
| **Escolha a sílaba** | Igual, mas os botões trazem a própria sílaba nos 5 tons (shēng, shéng, shěng, shèng, sheng). |
| **Tons em frases** | Frase nativa do Tatoeba. Você marca o tom de cada sílaba e depois escolhe o significado. Dicas opcionais: velocidade lenta, pinyin sem tons, caracteres, tradução. No fim, toque nas palavras para ver o verbete e adicionar à revisão. |
| **Sons parecidos** | Pares mínimos: -n × -ng (shen × sheng), zh/ch/sh × z/c/s × j/q/x, aspiradas (b × p, d × t, g × k), l × n × r, u × ü… Depois da resposta você compara os áudios das opções. |
| **Tom neutro** | Ouça uma palavra e escolha entre duas pronúncias, com e sem sílaba neutra (xiānsheng × xiānshēng). Usa só palavras de neutro obrigatório; a correção explica a altura do neutro conforme o tom anterior. |
| **Digite o pinyin** | Difícil: escreva o pinyin exato com tons. Ao digitar letras aparecem sugestões com tom (shēng, shéng…), ou termine com o número (`sheng1`, `lv4`). |
| **Revisão espaçada** | Mostra a palavra **sem áudio**: lembre os tons. Se errar ou tocar em “Não sei”, ouça e tente de novo. O agendamento usa **FSRS-5**. As palavras vêm do **Dicionário** (busca por 汉字, pinyin com ou sem tons, ou inglês, com selo de nível HSK) ou de um nível HSK inteiro. |

Antes de cada sessão aparecem **dicas de escuta**: contornos, meio 3º tom, 2º × 3º, **轻声** (tom neutro e sua altura conforme o tom anterior), sandhi 3+3, 不, 一, erhua, -n × -ng, aspiração…

**Sandhi na correção:** a resposta vale com o tom do dicionário ou com o tom falado: 3+3 → 2+3 (inclusive em sequências), 不 → bú antes do 4º tom, 一 → yí / yì. Onde o neutro é opcional (书记 shūji ou shūjì; não em partículas, sufixos, reduplicações ou palavras como 东西 em que o neutro muda o sentido), o tom cheio também vale. Para aceitar só o neutro, ligue **Aceitar só o tom neutro** nas configurações (desligado por padrão). Sílabas neutras isoladas (们, 呀) não aparecem nos exercícios.

## Ciência aplicada

- **HVPT (treino fonético de alta variabilidade):** o app alterna os falantes de propósito, e há o botão “Outra voz” (Logan et al. 1991; Wang et al. 1999).
- **Feedback imediato com contraste:** ouça o áudio certo e a sua resposta, sílaba por sílaba.
- **Prática de recuperação e repetição espaçada (FSRS):** tente lembrar antes de ouvir.
- **Prática direcionada:** as combinações de tons com mais erros são sorteadas com mais frequência, e os itens errados voltam na mesma sessão.
- **Dificuldade adaptativa:** monossílabos → dissílabos → 3+ sílabas conforme o acerto (≥ 75%).
- **Estatísticas:** matriz de confusão dos tons e combinações mais difíceis.

## Fontes de áudio nativo (pesquisadas)

| Fonte | Conteúdo | Uso no app |
|---|---|---|
| [Audio-CMN](https://github.com/hugolpz/audio-cmn) — Chen Wang | 1.660 sílabas, 4 tons (CC BY-SA) | incluídas no APK (offline) |
| Audio-CMN — Yue Tan | 8.134 palavras do HSK com leitura única (CC BY-SA) | baixadas sob demanda e guardadas em cache |
| [Lingua Libre](https://lingualibre.org) (Wikimedia Commons) | 3.093 palavras de 16 falantes (principais: Fake estate, CanonNi, Jouketou, Luilui6666, 雲角), filtradas como o android.db: simplificado, leitura única | MP3 tocado a partir do Commons e guardado em cache |
| [Tatoeba](https://tatoeba.org) | 4.401 frases com áudio e tradução, classificadas por HSK 2.0 e 3.0 | áudio tocado a partir do tatoeba.org |
| Seu `android.db` | gravações do Forvo etc. (Local Audio Server do Anki) | importado e filtrado no aparelho |

Fontes avaliadas e descartadas: *Tone Perfect* (MSU), que exige cadastro e não permite redistribuir; *no7z/hsk-sentences-audio*, que usa voz sintética; AISHELL e THCHS-30, que são noticiário fora do HSK; Common Voice, de qualidade irregular e sem nível.

**Frases por HSK (2.0 ou 3.0, à escolha nas configurações):** cada frase é segmentada (usando a transcrição do Tatoeba, com pypinyin/jieba como reserva) e recebe o **maior nível HSK entre suas palavras**. Nomes próprios não contam. No app aparecem só as frases até o nível escolhido nas configurações. Contagem por nível — HSK 2.0: 1: 110 · 2: 234 · 3: 282 · 4: 353 · 5: 343 · 6: 209; HSK 3.0: 1: 444 · 2: 568 · 3: 631 · 4: 463 · 5: 398 · 6: 242 · 7–9: 658 (o resto tem vocabulário fora da lista). As gravações de palavras de Yue Tan cobrem a lista do HSK 2.0; no HSK 3.0, palavras novas só têm áudio pela base importada ou por homofonia.

**Sotaque de Taiwan/HK:** falantes cuja maioria das gravações está em caracteres tradicionais (por exemplo, LeviHighway no Tatoeba) recebem um ⚠ e vêm **desativados**. Dá para reativá-los em *Configurações → Vozes*.

## Importar o seu `android.db`

*Configurações → Importar áudios nativos* aceita o `android.db` do add-on **Local Audio Server** (tabelas `entries` e `android`). O app:

1. copia o arquivo para o armazenamento interno (o SQLite precisa de um arquivo real);
2. aprova só **pronúncias comprovadas**: a palavra precisa estar em **chinês simplificado** (formas tradicionais e grafias ambíguas são descartadas), ter **uma única leitura** no CC-CEDICT e não ter nota de pronúncia de Taiwan diferente;
3. grava os áudios aprovados numa nova base (`native_audio.db`), indexada pelo pinyin. Assim cada áudio também serve para os **homófonos exatos** (实事 → 时事);
4. marca os falantes que gravam sobretudo formas tradicionais (≥ 30%) como prováveis Taiwan/HK, desativados por padrão;
5. **apaga a cópia** de ~750 MB.

Cada autor pode ser ligado ou desligado em *Configurações → Vozes*.

## Compilar

Requer Android SDK 34 e JDK 17 ou mais recente (serve o JBR do Android Studio).

```bash
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest    # testes (sandhi, pinyin, FSRS, importador, busca)
```

O APK release é assinado com a chave de debug para instalar direto (troque por uma chave própria antes de distribuir).

### Regenerar os dados

```bash
pip install -r tools/requirements.txt
python tools/build_content.py   # baixa as fontes em tools/.cache e gera assets/content.db + assets/syllables
```

## Licenças

O código é MIT. Os dados mantêm as licenças das fontes (CC-CEDICT CC BY-SA, Audio-CMN CC BY-SA, Tatoeba CC BY): veja [DATA_LICENSES.md](DATA_LICENSES.md).
