package com.gostupid.launcher.sayit

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * The model's file: Qwen3 1.7B, 4-bit, about 1.1 GB. It is not in the app; it is fetched once over
 * Wi-Fi (or pushed from a computer), checked against a known fingerprint, and kept in the app's own
 * storage. Nothing typed on the phone is ever sent anywhere: the download is the only network use.
 */
object ModelFile {
    const val NAME = "Qwen3 1.7B"
    const val URL_ = "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf"
    const val BYTES = 1_107_409_472L
    /** SHA-256 of the exact file the prompt and grammar were tested against. */
    const val SHA256 = "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897"
    private const val TAG = "GoSay"

    /** Download progress 0..1, or null when nothing is being fetched. */
    var progress by mutableStateOf<Float?>(null)
        private set
    /** Bumped whenever the file appears or goes, so screens showing its state re-read it. */
    var version by mutableStateOf(0)
        private set
    @Volatile private var stop = false

    private fun dir(context: Context) = File(context.filesDir, "sayit").apply { mkdirs() }
    fun file(context: Context) = File(dir(context), "model.gguf")
    private fun part(context: Context) = File(dir(context), "model.gguf.part")
    /** Where a file pushed from a computer lands: adb push model.gguf /sdcard/Android/data/com.gostupid.launcher/files/sayit.gguf */
    fun pushed(context: Context): File? = context.getExternalFilesDir(null)?.let { File(it, "sayit.gguf") }

    fun present(context: Context) = file(context).let { it.exists() && it.length() > 100_000_000 }

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Takes in a file pushed from a computer, if there is one. You put it there, so it is taken as it is. */
    fun adopt(context: Context): Boolean {
        val from = pushed(context)?.takeIf { it.exists() && it.length() > 100_000_000 } ?: return false
        val ok = runCatching { from.copyTo(file(context), overwrite = true); from.delete(); true }.getOrDefault(false)
        if (ok) { SayModel.forget(context); version++; SayModel.prepare(context) }
        return ok
    }

    fun remove(context: Context) {
        stop = true
        SayModel.release()
        file(context).delete(); part(context).delete()
        SayModel.forget(context)
        version++
    }

    fun cancel() { stop = true }

    /**
     * Fetches the model in the background, carrying on from where an earlier try stopped. Only on a
     * connection that isn't metered. [done] is told how it went, on a background thread.
     */
    fun download(context: Context, done: (String) -> Unit) {
        if (progress != null) return
        val app = context.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (cm.activeNetwork == null) return done("No connection")
        if (cm.isActiveNetworkMetered) return done("Connect to Wi-Fi first: the model is 1.1 GB")
        stop = false
        progress = 0f
        thread(name = "sayit-download") {
            val part = part(app)
            val result = runCatching {
                var have = if (part.exists()) part.length() else 0L
                if (have > BYTES) { part.delete(); have = 0 }
                if (have < BYTES) {
                    val c = (URL(URL_).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000; readTimeout = 30_000
                        if (have > 0) setRequestProperty("Range", "bytes=$have-")
                    }
                    try {
                        val code = c.responseCode
                        if (code == 200) have = 0 else if (code != 206) error("The server said $code")
                        RandomAccessFile(part, "rw").use { out ->
                            out.seek(have)
                            c.inputStream.use { input ->
                                val buf = ByteArray(1 shl 16)
                                while (!stop) {
                                    val n = input.read(buf); if (n < 0) break
                                    out.write(buf, 0, n); have += n
                                    progress = (have.toFloat() / BYTES).coerceIn(0f, .99f)
                                }
                            }
                        }
                    } finally { c.disconnect() }
                }
                if (stop) return@runCatching "Stopped. It will carry on from here next time"
                if (have != BYTES) error("The download came up short")
                progress = .995f
                if (sha256(part) != SHA256) { part.delete(); error("The file didn't match its fingerprint, so it was thrown away") }
                if (!part.renameTo(file(app))) error("Couldn't keep the file")
                SayModel.forget(app)
                SayModel.prepare(app)
                "The model is on the phone"
            }
            progress = null
            version++
            result.onFailure { Log.w(TAG, "download failed", it) }
            done(result.getOrElse { it.message ?: "The download failed" })
        }
    }
}
