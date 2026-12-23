package app.tonetrainer.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import app.tonetrainer.data.NativeAudioDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.resume

/** Where a recording comes from. [speaker] is used for speaker selection (HVPT). */
sealed class AudioRef {
    abstract val speaker: String
    abstract val key: String

    /** Bundled syllable recording (assets/syllables). */
    data class Asset(val path: String, override val speaker: String) : AudioRef() { override val key get() = "a:$path" }
    /** Streamed once, then cached on disk. */
    data class Remote(val url: String, override val speaker: String, val recordedWord: String? = null) : AudioRef() { override val key get() = "u:$url" }
    /** Clip from the user's imported native database. */
    data class Clip(val id: Long, override val speaker: String, val recordedWord: String) : AudioRef() { override val key get() = "c:$id" }
    /** Several references played one after another (e.g. separate syllables). */
    data class Seq(val parts: List<AudioRef>, override val speaker: String) : AudioRef() { override val key get() = parts.joinToString("+") { it.key } }
}

class AudioPlayer(private val context: Context, private val native: NativeAudioDb) {
    private var player: MediaPlayer? = null
    private val mutex = Mutex()
    private val cacheDir = File(context.filesDir, "audio-cache").apply { mkdirs() }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Downloads (if needed) and returns a local file for [ref]; null for assets. */
    suspend fun fetch(ref: AudioRef): File? = withContext(Dispatchers.IO) {
        when (ref) {
            is AudioRef.Asset -> null
            is AudioRef.Seq -> { ref.parts.forEach { fetch(it) }; null }
            is AudioRef.Clip -> {
                val f = File(cacheDir, "clip_${ref.id}.mp3")
                if (!f.exists()) {
                    val data = native.blob(ref.id) ?: throw IOException("gravação não encontrada")
                    f.writeBytes(data)
                }
                f
            }
            is AudioRef.Remote -> {
                val f = File(cacheDir, hash(ref.url) + ".mp3")
                if (!f.exists() || f.length() == 0L) {
                    val tmp = File(f.path + ".part")
                    var url = URL(ref.url)
                    var conn: HttpURLConnection
                    var hops = 0
                    while (true) {
                        conn = url.openConnection() as HttpURLConnection
                        conn.connectTimeout = 10_000; conn.readTimeout = 20_000
                        conn.instanceFollowRedirects = false
                        conn.setRequestProperty("User-Agent", "MandarinToneTrainer/0.1 (Android)")
                        val code = conn.responseCode
                        if (code in 300..399 && hops < 5) {
                            url = URL(url, conn.getHeaderField("Location")); conn.disconnect(); hops++; continue
                        }
                        if (code != 200) { conn.disconnect(); throw IOException("HTTP $code") }
                        break
                    }
                    conn.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    conn.disconnect()
                    tmp.renameTo(f)
                }
                f
            }
        }
    }

    /** Plays [ref] and suspends until playback finishes. */
    suspend fun play(ref: AudioRef, speed: Float = 1f) {
        if (ref is AudioRef.Seq) {
            for (p in ref.parts) play(p, speed)
            return
        }
        val file = fetch(ref)
        mutex.withLock {
            stopInternal()
            val mp = MediaPlayer()
            player = mp
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            withContext(Dispatchers.IO) {
                if (ref is AudioRef.Asset) context.assets.openFd(ref.path).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
                else mp.setDataSource(file!!.path)
                mp.prepare()
            }
            if (speed != 1f) runCatching { mp.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f) }
            suspendCancellableCoroutine { cont ->
                mp.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
                mp.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resume(Unit); true }
                cont.invokeOnCancellation { runCatching { mp.stop() } }
                mp.start()
            }
            stopInternal()
        }
    }

    private fun stopInternal() {
        player?.let { runCatching { it.reset(); it.release() } }
        player = null
    }

    fun stop() { player?.let { runCatching { it.stop() } } }

    fun clearCache() { cacheDir.listFiles()?.forEach { it.delete() } }
    fun cacheSize(): Long = cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
}
