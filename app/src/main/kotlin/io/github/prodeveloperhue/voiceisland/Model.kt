package io.github.prodeveloperhue.voiceisland

import android.content.Context
import android.os.Environment
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

/** The speech model: downloaded once. This is the app's only use of the internet. */
object Model {
    private const val URL_ = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
    private const val SHA256 = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"

    @Volatile var percent: Int? = null // non-null while downloading
        private set
    @Volatile var error: String? = null
        private set

    /** Where a move is heading (true = SD card), non-null while moving. */
    @Volatile var movingTo: Boolean? = null
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun onSd(context: Context) = prefs(context).getBoolean("sd", false)

    /** The app's own folder on a removable card (no permission needed), or null. */
    fun sdRoot(context: Context): File? = context.getExternalFilesDirs(null).filterNotNull()
        .firstOrNull {
            Environment.isExternalStorageRemovable(it) &&
                Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED
        }

    private fun root(context: Context, sd: Boolean) = if (sd) sdRoot(context) else context.filesDir

    fun dir(context: Context) = File(root(context, onSd(context)) ?: context.filesDir, "model")
    fun ready(context: Context) = File(dir(context), ".ok").exists()

    @Synchronized
    fun download(context: Context) {
        if (percent != null || movingTo != null || ready(context)) return
        val app = context.applicationContext
        val root = root(app, onSd(app))
        if (root == null) {
            error = "SD card missing"
            return
        }
        percent = 0
        error = null
        thread {
            // Zip and unpacked files stay on the chosen storage.
            val zip = File(root, "model.zip")
            val tmp = File(root, "model.tmp")
            try {
                if (root.usableSpace < 150L shl 20) throw IOException("need 150 MB free")
                fetch(zip)
                tmp.deleteRecursively()
                unzip(zip, tmp)
                File(tmp, ".ok").createNewFile()
                replace(File(root, "model"), tmp)
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                zip.delete()
                tmp.deleteRecursively()
                percent = null
            }
        }
    }

    /** Switches storage, carrying over an already downloaded model. */
    @Synchronized
    fun move(context: Context, toSd: Boolean) {
        if (percent != null || movingTo != null || toSd == onSd(context)) return
        val app = context.applicationContext
        val from = dir(app)
        error = null
        if (!ready(app)) {
            prefs(app).edit().putBoolean("sd", toSd).apply()
            return
        }
        movingTo = toSd
        thread {
            var tmp: File? = null
            try {
                val root = root(app, toSd) ?: throw IOException("SD card missing")
                if (root.usableSpace < 100L shl 20) throw IOException("need 100 MB free")
                val copy = File(root, "model.tmp").also { tmp = it }
                copy.deleteRecursively()
                from.copyRecursively(copy)
                replace(File(root, "model"), copy)
                prefs(app).edit().putBoolean("sd", toSd).commit()
                from.deleteRecursively()
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                tmp?.deleteRecursively()
                movingTo = null
            }
        }
    }

    private fun replace(target: File, fresh: File) {
        target.deleteRecursively()
        if (!fresh.renameTo(target)) throw IOException("could not save")
    }

    private fun fetch(to: File) {
        val link = URL(URL_).openConnection() as HttpURLConnection
        link.connectTimeout = 20_000
        link.readTimeout = 30_000
        try {
            if (link.responseCode != 200) throw IOException("server said ${link.responseCode}")
            val total = link.contentLength
            val hash = MessageDigest.getInstance("SHA-256")
            var got = 0L
            link.inputStream.use { input ->
                to.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        hash.update(buffer, 0, n)
                        got += n
                        if (total > 0) percent = (got * 100 / total).toInt()
                    }
                }
            }
            val hex = hash.digest().joinToString("") { "%02x".format(it) }
            if (SHA256.isNotEmpty() && hex != SHA256) throw IOException("file check failed")
        } finally {
            link.disconnect()
        }
    }

    /** Extracts without the zip's top folder. */
    private fun unzip(zip: File, into: File) {
        val root = into.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                val name = entry.name.substringAfter('/')
                if (entry.isDirectory || name.isEmpty()) continue
                val file = File(into, name)
                if (!file.canonicalPath.startsWith(root)) throw IOException("bad zip")
                file.parentFile?.mkdirs()
                file.outputStream().use { input.copyTo(it) }
            }
        }
    }
}
