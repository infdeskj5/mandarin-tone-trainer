package app.tonetrainer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.Gap

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(topBar = { AppBar("Sobre e créditos", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Tons do Mandarim", style = MaterialTheme.typography.titleLarge)
            Text("Treino de percepção dos tons do mandarim com gravações de falantes nativos.")
            Gap()
            Section(
                "Áudio",
                "• Audio-CMN (CC BY-SA 4.0, 2015), Chen Wang, Hugo Pierre Lopez — sílabas (incluídas no app).\n" +
                    "• Audio-CMN (CC BY-SA 4.0, 2015), Yue Tan, Nicolas Vion, Hugo Pierre Lopez — palavras HSK (baixadas sob demanda de github.com/hugolpz/audio-cmn).\n" +
                    "• Lingua Libre / Wikimedia Commons — palavras gravadas por Fake estate, CanonNi, Jouketou, Luilui6666, 雲角 e outros " +
                    "(CC BY-SA 4.0, CC BY 4.0 ou CC0, conforme o falante; tocadas a partir de commons.wikimedia.org).\n" +
                    "• Tatoeba (tatoeba.org) — frases gravadas por fucongcong, LeviHighway, GlossaMatik, zhoucantd e outros. " +
                    "A licença de cada gravação é escolhida pelo autor (exibida no exercício); gravações sem licença livre são apenas reproduzidas a partir do tatoeba.org, nunca redistribuídas.\n" +
                    "• Suas gravações importadas (android.db) ficam só no seu aparelho.",
            )
            Section(
                "Texto",
                "• CC-CEDICT (CC BY-SA 4.0), MDBG — dicionário e pinyin.\n" +
                    "• complete-hsk-vocabulary (MIT), drkameleon — listas HSK 2.0.\n" +
                    "• Frases e traduções do Tatoeba (CC BY 2.0 FR).",
            )
            Section(
                "Ciência por trás do app",
                "• Treinamento fonético de alta variabilidade (HVPT): várias vozes melhoram a generalização (Logan, Lively & Pisoni 1991; Wang, Spence, Jongman & Sereno 1999).\n" +
                    "• Feedback imediato com contraste entre a resposta e o correto.\n" +
                    "• Prática de recuperação e repetição espaçada com FSRS (Roediger & Karpicke 2006; Cepeda et al. 2006; Ye 2022–2024).\n" +
                    "• Itens errados voltam na mesma sessão; combinações de tons com mais erros são sorteadas com mais frequência.\n" +
                    "• Dificuldade progressiva (monossílabos → dissílabos → 3+ sílabas) e prática intercalada (combinações de tons e tamanhos de palavra misturados em cada sessão).\n" +
                    "• Sandhi tonal aceito na correção: 3+3→2+3, 不 e 一.",
            )
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    Gap()
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(body, style = MaterialTheme.typography.bodyMedium)
}
