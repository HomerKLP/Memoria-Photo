package app.memoria.ml

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import app.memoria.AppLog
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The models, downloaded once from GitHub releases by Android's DownloadManager (`models-v1` the face models, `models-v2` the tagger,
 * `models-v3` the object detector and pet vectors), so the download goes on with the app closed. A file lands as `.part` and gets its real name only once its SHA-256
 * matches, so [modelsReady] never sees a half or broken file. `adb push` into the same folder still works.
 */
object Models {
    enum class Status { Ready, Missing, Downloading, Stopped }

    /** Bumped when a download starts or stops, so a card that read Missing before an auto-download reloads. */
    val changed = MutableStateFlow(0)

    private const val URL = "https://github.com/HomerKLP/Memoria-Photo/releases/download/"
    private class Model(val name: String, val release: String, val size: Long, val sha256: String)
    private val FILES = listOf(
        Model("detector_raw", "models-v1", 42_198_336, "2c72b06c7776541c515eaf832160e018102be228326c8b98210173a054a4cb66"),
        Model("recognizer", "models-v1", 130_504_752, "651c0272e24f5f074bf76506d7aa4f59f06aade74eb5b44024608fdf7c241c09"),
        Model("quality", "models-v1", 4_045_216, "9914a7b2054e92a6747e4c2672b1400eb8350979388a56ffee7a773d9db6cae6"),
        Model("tagger", "models-v2", 184_129_376, "bd1a62d03c718770af3c63c6d092a8d868a2710c2b32d4e8a02df50a53f4777b"),
        Model("objects", "models-v3", 41_091_088, "9e97e214f08f112c01772b7ef5816268bb00e48191e6b0f0f6945bdf0b354a48"),
        Model("pets", "models-v3", 44_138_000, "2311c603eee8d8a0a32db7c2a07a485531b69055b809c4e8cb76448ff7a68b33"),
    )
    val TOTAL = FILES.sumOf { it.size }
    private val SIZES = FILES.associate { "${it.name}.tflite" to it.size }

    /** A model is there only with its exact size, so a cut `adb push` or copy counts as missing and gets downloaded again. */
    fun present(file: File) = file.length() == SIZES[file.name]

    private fun prefs(context: Context) = context.getSharedPreferences("models", Context.MODE_PRIVATE)
    private fun dir(context: Context) = File(context.getExternalFilesDir(null), "models")
    private fun manager(context: Context) = context.getSystemService(DownloadManager::class.java)

    /** Download ids of the files still coming, by model name. */
    private fun ids(context: Context): Map<String, Long> =
        FILES.mapNotNull { m -> prefs(context).getLong(m.name, -1).takeIf { it >= 0 }?.let { m.name to it } }.toMap()

    /** Download and Retry: starts every file that is not here and not coming. */
    fun download(context: Context, wifiOnly: Boolean = false) {
        val coming = ids(context)
        val edit = prefs(context).edit().putBoolean("stopped", false)
        var started = 0
        for (m in FILES) {
            if (m.name in coming || present(File(dir(context), "${m.name}.tflite"))) continue
            File(dir(context), "${m.name}.tflite.part").delete() // DownloadManager will not write over a file
            val request = DownloadManager.Request(Uri.parse("$URL${m.release}/${m.name}.tflite"))
                .setTitle("Memoria models").setDestinationInExternalFilesDir(context, "models", "${m.name}.tflite.part")
                .setAllowedOverMetered(!wifiOnly)
            edit.putLong(m.name, manager(context).enqueue(request))
            started++
        }
        edit.apply()
        AppLog.i("models: download started for $started files${if (wifiOnly) ", Wi-Fi only" else ""}")
        changed.value++
    }

    /** Cancel: drops the files still coming, DownloadManager deletes their parts. Finished files stay. */
    fun cancel(context: Context) {
        val ids = ids(context).values
        if (ids.isNotEmpty()) manager(context).remove(*ids.toLongArray())
        prefs(context).edit().clear().putBoolean("stopped", true).apply()
        AppLog.i("models: download cancelled, ${ids.size} files dropped")
        changed.value++
    }

    /** Dev tools' Delete models: stops any download, then removes the model files and their parts. Missing after, not Stopped. */
    fun delete(context: Context) {
        cancel(context)
        prefs(context).edit().clear().apply()
        for (m in FILES) for (ext in listOf(".tflite", ".tflite.part")) File(dir(context), m.name + ext).delete()
        changed.value++
    }

    /** The row's state and the bytes so far: finished files plus the parts still coming. */
    fun status(context: Context): Pair<Status, Long> {
        val here = FILES.filter { present(File(dir(context), "${it.name}.tflite")) }.sumOf { it.size }
        if (here == TOTAL) return Status.Ready to TOTAL
        val ids = ids(context)
        if (ids.isEmpty()) return (if (prefs(context).getBoolean("stopped", false)) Status.Stopped else Status.Missing) to here
        val coming = manager(context).query(DownloadManager.Query().setFilterById(*ids.values.toLongArray()))?.use { c ->
            var sum = 0L
            while (c.moveToNext()) sum += c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)).coerceAtLeast(0)
            sum
        } ?: 0L
        return Status.Downloading to here + coming
    }

    /**
     * Checks the finished files and gives them their real name; a failed or damaged one is dropped and the row
     * says Stopped. Hashes up to 176 MB, so off the main thread. True when this call added a model.
     */
    @SuppressLint("ApplySharedPref") // runs on Dispatchers.IO; the sync write cannot lose a finished download id in a crash
    fun settle(context: Context): Boolean {
        val ids = ids(context)
        if (ids.isEmpty()) return false
        val edit = prefs(context).edit()
        var added = false
        for ((name, id) in ids) {
            val status = manager(context).query(DownloadManager.Query().setFilterById(id))?.use { c ->
                if (c.moveToFirst()) c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
            }
            // pending, running, or paused while it waits for the network: DownloadManager goes on by itself
            if (status != DownloadManager.STATUS_SUCCESSFUL && status != DownloadManager.STATUS_FAILED && status != null) continue
            val part = File(dir(context), "$name.tflite.part")
            val good = status == DownloadManager.STATUS_SUCCESSFUL && sha256(part) == FILES.first { it.name == name }.sha256
            if (good) added = part.renameTo(File(dir(context), "$name.tflite")) || added else edit.putBoolean("stopped", true)
            AppLog.i("models: $name ${if (good) "downloaded" else "failed, status $status"}")
            manager(context).remove(id) // deletes the part if it is still there; null status: cleared in the system's Downloads
            edit.remove(name)
        }
        edit.commit()
        if (added) changed.value++
        return added
    }

    internal fun sha256(file: File): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        runCatching {
            file.inputStream().use { s ->
                val buf = ByteArray(1 shl 16)
                while (true) { val n = s.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
            }
        }.onFailure { return null }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** "169": sizes in the row are MiB, like the mockup. */
    fun mb(bytes: Long) = (bytes + 524_288) / 1_048_576
}
