package app.memoria

import android.Manifest
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.os.SystemClock
import android.provider.MediaStore.Images.Media
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * Black-box checks on the minified release (-PreleaseSmoke): R8 renames the app's own classes and libraries,
 * so this uses Android framework APIs (accessibility tree, SQLite, prefs) and only [MainActivity] from the app.
 * Covers start, Room, theme, navigation, the scan worker and LiteRT's native errors.
 */
class ReleaseSmokeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val ui = instrumentation.uiAutomation

    @Before fun setUp() {
        for (p in listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            ui.grantRuntimePermission(context.packageName, p)
        }
        // no first-open question, and no model download on Wi-Fi while the test runs
        context.getSharedPreferences("media", 0).edit().putBoolean("asked", true).commit()
        context.getSharedPreferences("models", 0).edit().putBoolean("stopped", true).commit()
    }

    private fun waitUntil(what: String, timeoutMs: Long = 10_000, check: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (runCatching(check).getOrDefault(false)) return
            Thread.sleep(100)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    private fun nodes(): List<AccessibilityNodeInfo> {
        val root = ui.rootInActiveWindow ?: return emptyList()
        val out = ArrayList<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            out.add(n)
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return out
    }

    private fun has(label: String) = nodes().any { it.text?.toString() == label || it.contentDescription?.toString() == label }

    private fun waitFor(label: String) = waitUntil(label) { has(label) }

    /** Clicks the node with this text or content description, or its closest clickable parent. */
    private fun click(label: String) {
        waitFor(label)
        var node = nodes().firstOrNull { it.text?.toString() == label || it.contentDescription?.toString() == label }
        while (node != null) {
            if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            node = node.parent
        }
        throw AssertionError("Nothing clickable for $label")
    }

    private fun openSettings() {
        waitFor("Search")
        click("Library")
        click("Settings")
        waitFor("Scan mode")
    }

    @Test fun start_roomDb_navigation() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Search")
            // Room's generated code created the DB at v18, with its tables
            waitUntil("Room database v18") {
                val file = context.getDatabasePath("memoria.db")
                file.exists() && runCatching {
                    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                        val tables = db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('photo', 'face', 'person', 'photo_cluster')", null).use { c ->
                            c.moveToFirst() && c.getInt(0) == 4
                        }
                        tables && db.version == 18
                    }
                }.getOrDefault(false)
            }
            openSettings()
            // Settings reads the people count from Room; the row shows once the query returns
            waitFor("None")
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            waitUntil("back on Library") { has("Settings") && !has("Scan mode") }
        }
    }

    @Test fun theme_isSavedByItsName() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openSettings()
            click("Dark")
            // ThemeMode's names are kept by R8; a renamed constant would be saved under another name
            waitUntil("theme saved") { context.getSharedPreferences("theme", 0).getString("mode", null) == "Dark" }
            assertEquals("Dark", context.getSharedPreferences("theme", 0).getString("mode", null))
            waitFor("Settings")
        }
    }

    /** LiteRT's native code finds its exception class by name; without the keep rules the app crashes here. */
    @Test fun badModel_isRefusedByLiteRt_andMarked() {
        val dir = File(context.getExternalFilesDir(null), "models").apply { mkdirs() }
        // the exact sizes from Models.kt, so the app takes these empty files for models and starts a scan
        val models = mapOf("detector_raw" to 42_198_336L, "recognizer" to 130_504_752L, "quality" to 4_045_216L, "tagger" to 184_129_376L)
            .map { (name, size) -> File(dir, "$name.tflite").apply { RandomAccessFile(this, "rw").use { it.setLength(size) } } }
        val resolver = context.contentResolver
        val photo = resolver.insert(Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(Media.DISPLAY_NAME, "smoke.jpg")
            put(Media.MIME_TYPE, "image/jpeg")
        })!!
        try {
            resolver.openOutputStream(photo)!!.use { Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
            ActivityScenario.launch(MainActivity::class.java).use {
                waitUntil("the bad tagger marked", 60_000) {
                    context.getSharedPreferences("index", 0).getStringSet("brokenModels", null).orEmpty().any { it.startsWith("tagger.tflite:") }
                }
            }
        } finally {
            resolver.delete(photo, null, null)
            models.forEach { it.delete() }
        }
    }
}
