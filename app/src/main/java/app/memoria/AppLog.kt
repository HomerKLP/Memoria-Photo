package app.memoria

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import app.memoria.ui.common.ThemeMode
import java.io.File
import java.io.RandomAccessFile
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MemoriaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.start(this)
        ThemeMode.load(this)
    }
}

/**
 * Logcat, and in debug builds also `memoria.log` in the app's files folder: some phones drop an app's logcat lines.
 * Read it with `adb shell cat /sdcard/Android/data/app.memoria.debug/files/memoria.log`.
 * Debug builds write crashes there too. At 1 MB it moves to `memoria.log.1`, so the last 1-2 MB stay.
 */
object AppLog {
    private const val TAG = "Memoria"
    private const val MAX_BYTES = 1_000_000L
    private var file: File? = null

    fun start(context: Context) {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            file = File(context.getExternalFilesDir(null), "memoria.log")
            logCrashes()
        }
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        i("app start: $version, Android ${Build.VERSION.SDK_INT}, chip ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}")
    }

    /** A crash goes to the file with its stack, then on to Android as before: logcat keeps it only for a while. */
    private fun logCrashes() {
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                write("E", "crash on ${thread.name}: ${e.stackTraceToString().trimEnd()}", null)
            } finally {
                next?.uncaughtException(thread, e)
            }
        }
    }

    fun i(msg: String) { Log.i(TAG, msg); write("I", msg, null) }
    fun w(msg: String, e: Throwable? = null) { Log.w(TAG, msg, e); write("W", msg, e) }

    /** The last [n] lines of `memoria.log`, newest last, the date cut to the time; for Dev tools. Empty in release builds. */
    fun tail(n: Int = 50): String {
        val f = file ?: return ""
        return try {
            RandomAccessFile(f, "r").use { r ->
                val size = r.length()
                val from = (size - 32_768).coerceAtLeast(0) // 50 lines fit easily
                val bytes = ByteArray((size - from).toInt()).also { r.seek(from); r.readFully(it) }
                String(bytes).lines().drop(if (from > 0) 1 else 0).filter { it.isNotEmpty() }.takeLast(n)
                    .joinToString("\n") { it.replace(STAMP, "$1") }
            }
        } catch (_: Exception) {
            "" // rotated or not written yet; the next read gets it
        }
    }
    // always with seconds, so every time in Dev tools has the same width (toString drops ":00")
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val STAMP = Regex("""^\d{4}-\d\d-\d\d (\d\d:\d\d(?::\d\d)?)\S*""")

    @Synchronized
    private fun write(level: String, msg: String, e: Throwable?) {
        val f = file ?: return
        try {
            if (f.length() > MAX_BYTES) f.renameTo(File(f.path + ".1"))
            f.appendText("${LocalDateTime.now().format(TIME)} $level $msg${e?.let { " | $it" }.orEmpty()}\n")
        } catch (_: Exception) {
            // a full disk or a missing folder must never stop the index
        }
    }
}
