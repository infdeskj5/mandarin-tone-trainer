package app.tonetrainer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.tonetrainer.practice.Mode
import app.tonetrainer.ui.screens.AboutScreen
import app.tonetrainer.ui.screens.AllTipsScreen
import app.tonetrainer.ui.screens.DictionaryScreen
import app.tonetrainer.ui.screens.HomeScreen
import app.tonetrainer.ui.screens.NeutralSessionScreen
import app.tonetrainer.ui.screens.PairSessionScreen
import app.tonetrainer.ui.screens.SentenceSessionScreen
import app.tonetrainer.ui.screens.SessionSummary
import app.tonetrainer.ui.screens.SettingsScreen
import app.tonetrainer.ui.screens.SrsSessionScreen
import app.tonetrainer.ui.screens.StatsScreen
import app.tonetrainer.ui.screens.TipsScreen
import app.tonetrainer.ui.screens.WordSessionScreen
import app.tonetrainer.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                // Opaque themed background behind every screen and navigation transition.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { AppNav() }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as App).player.stop()
    }
}

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    val modeArg = listOf(navArgument("mode") { type = NavType.StringType })
    NavHost(nav, startDestination = "home") {
        composable("home") { HomeScreen { nav.navigate(it) } }
        composable("tips/{mode}", modeArg) { e ->
            val mode = Mode.valueOf(e.arguments!!.getString("mode")!!)
            TipsScreen(mode, onStart = {
                nav.navigate("practice/${mode.name}") { popUpTo("tips/{mode}") { inclusive = true } }
            }, onBack = back)
        }
        composable("practice/{mode}", modeArg) { e ->
            val mode = Mode.valueOf(e.arguments!!.getString("mode")!!)
            val done: (Int, Int) -> Unit = { c, t ->
                nav.navigate("summary/${mode.name}/$c/$t") { popUpTo("practice/{mode}") { inclusive = true } }
            }
            when (mode) {
                Mode.SENTENCE -> SentenceSessionScreen(back, done)
                Mode.MINIMAL_PAIRS -> PairSessionScreen(back, done)
                Mode.NEUTRAL -> NeutralSessionScreen(back, done)
                Mode.SRS -> SrsSessionScreen(back, done)
                else -> WordSessionScreen(mode, back, done)
            }
        }
        composable(
            "summary/{mode}/{c}/{t}",
            listOf(navArgument("mode") { type = NavType.StringType }, navArgument("c") { type = NavType.IntType }, navArgument("t") { type = NavType.IntType }),
        ) { e ->
            val mode = e.arguments!!.getString("mode")!!
            SessionSummary(e.arguments!!.getInt("c"), e.arguments!!.getInt("t"),
                onAgain = { nav.navigate("practice/$mode") { popUpTo("home") } },
                onHome = { nav.popBackStack("home", false) })
        }
        composable("dictionary") { DictionaryScreen(back) }
        composable("settings") { SettingsScreen(back) }
        composable("stats") { StatsScreen(back) }
        composable("alltips") { AllTipsScreen(back) }
        composable("about") { AboutScreen(back) }
    }
}
