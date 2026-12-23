package app.tonetrainer

import android.app.Application
import app.tonetrainer.audio.AudioIndex
import app.tonetrainer.audio.AudioPlayer
import app.tonetrainer.data.ContentDb
import app.tonetrainer.data.NativeAudioDb
import app.tonetrainer.data.Neutral
import app.tonetrainer.data.Prefs
import app.tonetrainer.data.UserDb
import app.tonetrainer.practice.Generator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs by lazy { Prefs(this) }
    val content by lazy { ContentDb(this) { prefs.hskVersion } }
    val native by lazy { NativeAudioDb(this) }
    val user by lazy { UserDb(this) }
    val audioIndex by lazy { AudioIndex(content, native, prefs) }
    val player by lazy { AudioPlayer(this, native) }
    val generator by lazy { Generator(this) }
    val neutral by lazy { Neutral(content) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // warm up the content database and the recording index off the main thread
        appScope.launch { runCatching { audioIndex.rebuild() } }
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
