package app.memoria

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.IndexControl
import app.memoria.data.Tile
import app.memoria.data.VaultKeys
import app.memoria.data.VaultStore
import app.memoria.data.vaultKeys
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.vault.LockedScreen
import java.io.File
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Share's plain copies of locked files (mockup "Preparing to share") go as soon as the app is on screen again, sent or not. */
@RunWith(AndroidJUnit4::class)
class ShareCopiesTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun copies_goWhenTheAppIsBack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // no question from Android or the app may cover it, or the activity never comes back to resumed
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (p in listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.POST_NOTIFICATIONS)) {
            ui.grantRuntimePermission(context.packageName, p)
        }
        IndexControl.pause(context)
        context.getSharedPreferences("media", 0).edit().putBoolean("asked", true).commit()
        val copy = File(VaultStore.shareDir(context), "1/IMG_1.jpg")
        copy.parentFile!!.mkdirs()
        copy.writeText("plain")
        rule.setContent { MemoriaTheme { Surface { App(File(context.filesDir, "test")) } } }
        rule.waitUntil(5_000) { !copy.exists() } // the app's start, after Android killed it in the other app

        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED) // paused, as under the share sheet
        copy.parentFile!!.mkdirs()
        copy.writeText("plain")
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED) // back on screen
        rule.waitUntil(5_000) { !copy.exists() }
    }

    // Leaving the app while "Preparing to share" is up cancels it: no sheet opens later
    @Test fun leavingWhilePreparing_cancelsTheShare() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        VaultStore.dir(context).run { deleteRecursively(); mkdirs() }
        VaultStore.shareDir(context).deleteRecursively()
        vaultKeys = VaultKeys(VaultKeys.random())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "sharetest-${System.nanoTime()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ShareTest")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        context.contentResolver.openOutputStream(uri)!!.use { it.write(ByteArray(100_000)) }
        var sheet = false
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_CHOOSER) return null
                sheet = true
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            runBlocking { VaultStore.lock(context, listOf(Tile(ContentUris.parseId(uri), uri, 0L, null))) }
            context.contentResolver.delete(uri, null, null)
            val item = runBlocking { VaultStore.items(context) }.single()
            // the plain copy is a pipe: the share stops mid-copy until the test reads it
            val copy = File(VaultStore.shareDir(context), "${item.n}/${item.name}")
            copy.parentFile!!.mkdirs()
            Os.mkfifo(copy.path, OsConstants.S_IRUSR or OsConstants.S_IWUSR)
            rule.setContent { MemoriaTheme { Surface { LockedScreen(onBack = {}) } } }
            rule.waitUntil(5_000) { rule.onAllNodesWithTag("vault-${item.n}").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("vault-${item.n}").performTouchInput { longClick() }
            rule.onNodeWithText("Share").performClick()
            // the total shows once the share holds the keys
            rule.waitUntil(5_000) { rule.onAllNodesWithText("0.0 of 0.1 MB").fetchSemanticsNodes().isNotEmpty() }

            rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED) // Home
            rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED) // and back
            thread { copy.inputStream().use { it.readBytes() } }
            rule.waitUntil(5_000) { sheet || !VaultStore.shareDir(context).exists() }
            assertFalse("the share sheet opened after the app was left", sheet)
        } finally {
            instrumentation.removeMonitor(monitor)
            VaultStore.dir(context).deleteRecursively()
            VaultStore.shareDir(context).deleteRecursively()
            vaultKeys = null
        }
    }
}
