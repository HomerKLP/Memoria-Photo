package app.memoria

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Tile
import app.memoria.data.VaultItem
import app.memoria.data.VaultKeys
import app.memoria.data.VaultStore
import app.memoria.data.trash
import app.memoria.data.vaultKeys
import app.memoria.ui.common.MemoriaTheme
import app.memoria.data.PhotosRepository
import app.memoria.ui.photos.viewerTile
import app.memoria.ui.viewer.Viewer
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The real [Viewer] with Android's confirm dialogs faked, "Allow" unless a test says "Deny".
 * Android refuses to trash photos that do not exist, so the test adds three small ones to MediaStore.
 * Runs on an emulator like `BehaviorTest`, never on the phone.
 */
class ViewerTest {

    @get:Rule val rule = createComposeRule()

    private val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver

    private val tiles = (1..3).map { n ->
        val values = ContentValues().apply {
            // a new name each run: the emulator's disk keeps MediaStore rows across runs, and a reused name failed the insert
            put(MediaStore.MediaColumns.DISPLAY_NAME, "viewertest$n-${System.nanoTime()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ViewerTest")
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        resolver.openOutputStream(uri)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        Tile(ContentUris.parseId(uri), uri, 0L, null)
    }

    private val pkg = InstrumentationRegistry.getInstrumentation().targetContext.packageName

    @Before fun allowReading() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(pkg, android.Manifest.permission.READ_MEDIA_IMAGES)
    }

    @After fun removeTestPhotos() {
        tiles.forEach { owner(it, pkg); resolver.delete(it.uri, null, null) }
    }

    /** Null makes it another app's file: we can read it, but Android must ask before a change. */
    private fun owner(tile: Tile, name: String?) {
        val value = if (name == null) "owner_package_name:n:" else "owner_package_name:s:$name"
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("content update --uri ${tile.uri} --bind $value")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(out).use { it.readBytes() }
    }

    private var asked = 0 // how often the viewer asked Android
    private var answer = Activity.RESULT_OK
    private var onAllow: () -> Unit = {} // what Android would grant

    private val fakeAndroid = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                asked++
                if (answer == Activity.RESULT_OK) onAllow()
                dispatchResult(requestCode, answer, Intent())
            }
        }
    }

    private fun trash(start: Tile) {
        rule.setContent {
            MemoriaTheme { CompositionLocalProvider(LocalActivityResultRegistryOwner provides fakeAndroid) {
                Viewer(start.id, tiles, onBack = {})
            } }
        }
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.waitForIdle()
    }

    @Test fun trash_lastPhoto_showsThePreviousOne() {
        trash(tiles[2])
        assertEquals(tiles[1].id, viewerTile)
    }

    @Test fun trash_secondToLastPhoto_showsTheLastOne() {
        trash(tiles[1])
        assertEquals(tiles[2].id, viewerTile)
    }

    // showInAlbum is false when the viewer was opened from an album
    private fun show(trashed: Boolean = false, showInAlbum: Boolean = true) {
        rule.setContent {
            MemoriaTheme { CompositionLocalProvider(LocalActivityResultRegistryOwner provides fakeAndroid) {
                Viewer(tiles[0].id, tiles, onBack = {}, trashed = trashed, showInAlbum = showInAlbum)
            } }
        }
    }

    private fun click(label: String) {
        rule.onNodeWithContentDescription(label).performClick()
        rule.waitForIdle()
    }

    private fun column(uri: Uri, name: String) = resolver.query(uri, arrayOf(name), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }

    /** A photo in a second folder, so Move to album has somewhere to go. */
    private fun otherFolder(): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "viewertestto-${System.nanoTime()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ViewerTestTo")
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        resolver.openOutputStream(uri)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return uri
    }

    private fun moveToOtherFolder() {
        click("More")
        rule.onNodeWithText("Move to album").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("ViewerTestTo").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("ViewerTestTo").performClick()
        rule.waitForIdle()
    }

    // PhotosRepository.edits tells the screen under the viewer to reload
    @Test fun trash_denied_keepsThePhoto() {
        val edits = PhotosRepository.edits.value
        answer = Activity.RESULT_CANCELED
        show()
        click("Delete")

        assertEquals(1, asked)
        assertEquals(tiles[0].id, viewerTile)
        assertEquals(edits, PhotosRepository.edits.value)
    }

    @Test fun trashed_restoreAndDeleteForGood_leaveTheViewer() {
        val edits = PhotosRepository.edits.value
        show(trashed = true)

        click("Restore")
        assertEquals(tiles[1].id, viewerTile)
        click("Delete")
        assertEquals(tiles[2].id, viewerTile)

        assertEquals(2, asked)
        assertEquals(edits + 2, PhotosRepository.edits.value)
    }

    @Test fun favorite_ownPhoto_savesWithoutAsking() {
        val edits = PhotosRepository.edits.value
        show()
        click("Add to favorites")

        rule.onNodeWithContentDescription("Remove from favorites").assertIsDisplayed()
        assertEquals("1", column(tiles[0].uri, MediaStore.MediaColumns.IS_FAVORITE))
        assertEquals(0, asked)
        assertEquals(edits + 1, PhotosRepository.edits.value)
    }

    @Test fun favorite_othersPhoto_fillsTheHeartOnlyOnAllow() {
        val edits = PhotosRepository.edits.value
        owner(tiles[0], null)
        show()

        answer = Activity.RESULT_CANCELED
        click("Add to favorites")
        rule.onNodeWithContentDescription("Add to favorites").assertIsDisplayed()
        assertEquals(edits, PhotosRepository.edits.value)

        answer = Activity.RESULT_OK
        click("Add to favorites")
        rule.onNodeWithContentDescription("Remove from favorites").assertIsDisplayed()
        assertEquals(2, asked)
        assertEquals(edits + 1, PhotosRepository.edits.value)
    }

    @Test fun move_ownPhotoFromPhotos_staysInTheViewer() {
        val edits = PhotosRepository.edits.value
        val other = otherFolder()
        try {
            show()
            moveToOtherFolder()

            assertEquals("Pictures/ViewerTestTo/", column(tiles[0].uri, MediaStore.MediaColumns.RELATIVE_PATH))
            assertEquals(tiles[0].id, viewerTile)
            assertEquals(0, asked)
            assertEquals(edits + 1, PhotosRepository.edits.value)
        } finally {
            resolver.delete(other, null, null)
        }
    }

    @Test fun move_othersPhotoFromAlbum_leavesOnlyOnAllow() {
        val edits = PhotosRepository.edits.value
        val other = otherFolder()
        try {
            owner(tiles[0], null)
            onAllow = { owner(tiles[0], pkg) }
            show(showInAlbum = false)

            answer = Activity.RESULT_CANCELED
            moveToOtherFolder()
            assertEquals("Pictures/ViewerTest/", column(tiles[0].uri, MediaStore.MediaColumns.RELATIVE_PATH))
            assertEquals(tiles[0].id, viewerTile)
            assertEquals(edits, PhotosRepository.edits.value)

            answer = Activity.RESULT_OK
            moveToOtherFolder()
            assertEquals("Pictures/ViewerTestTo/", column(tiles[0].uri, MediaStore.MediaColumns.RELATIVE_PATH))
            assertEquals(tiles[1].id, viewerTile)
            assertEquals(2, asked)
            assertEquals(edits + 1, PhotosRepository.edits.value)
        } finally {
            resolver.delete(other, null, null)
        }
    }

    // The model outlives the viewer: a second opening must not show what the first one left
    @Test fun reopen_startsWithAFreshList() {
        var open by mutableStateOf(true)
        rule.setContent {
            MemoriaTheme { CompositionLocalProvider(LocalActivityResultRegistryOwner provides fakeAndroid) {
                if (open) Viewer(tiles[0].id, tiles, onBack = {})
            } }
        }
        click("Delete")
        assertEquals(tiles[1].id, viewerTile)

        rule.runOnUiThread { open = false }
        rule.waitForIdle()
        rule.runOnUiThread { open = true }
        rule.waitForIdle()

        assertEquals(tiles[0].id, viewerTile)
    }

    private fun mediaSwitch(on: Boolean) {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val pkg = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        android.os.ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand("appops set $pkg MANAGE_MEDIA ${if (on) "allow" else "default"}")).use { it.readBytes() }
    }

    // Media management on: the trash icon asks ours first (mockup "Delete, with Media management on"); Cancel keeps the photo
    @Test fun mediaOn_delete_asksOurs() {
        rule.setContent { MemoriaTheme { Viewer(tiles[0].id, tiles, onBack = {}) } }
        try {
            mediaSwitch(on = true)
            rule.onNodeWithContentDescription("Delete").performClick()
            rule.onNodeWithText("Move 1 photo to trash?").assertIsDisplayed()
            rule.onNodeWithText("Trash keeps it 30 days.").assertIsDisplayed()
            rule.onNodeWithText("Cancel").performClick()
            rule.onNodeWithText("Move 1 photo to trash?").assertDoesNotExist()
            assertEquals(tiles[0].id, viewerTile)
        } finally {
            mediaSwitch(on = false)
        }
    }

    // The trash viewer: Delete for good and Restore ask ours (mockup "Delete for good", "Restore")
    @Test fun mediaOn_trashed_deleteForGoodAndRestore_askOurs() {
        rule.setContent { MemoriaTheme { Viewer(tiles[0].id, tiles, onBack = {}, trashed = true) } }
        try {
            mediaSwitch(on = true)
            rule.onNodeWithContentDescription("Delete").performClick()
            rule.onNodeWithText("Delete 1 photo for good?").assertIsDisplayed()
            rule.onNodeWithText("Cancel").performClick()
            rule.onNodeWithContentDescription("Restore").performClick()
            rule.onNodeWithText("Restore 1 photo?").assertIsDisplayed()
            rule.onNodeWithText("Cancel").performClick()
            rule.onNodeWithText("Restore 1 photo?").assertDoesNotExist()
            assertEquals(tiles[0].id, viewerTile)
        } finally {
            mediaSwitch(on = false)
        }
    }

    // Move to album: a tap on an album asks ours, naming where it leaves and where it goes (mockup "Move to album, with Media management on")
    @Test fun mediaOn_move_asksOurs() {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "viewertestto-${System.nanoTime()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ViewerTestTo")
        }
        val other = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        resolver.openOutputStream(other)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        rule.setContent { MemoriaTheme { Viewer(tiles[0].id, tiles, onBack = {}) } }
        try {
            mediaSwitch(on = true)
            rule.onNodeWithContentDescription("More").performClick()
            rule.onNodeWithText("Move to album").performClick()
            rule.waitUntil(5_000) { rule.onAllNodesWithText("ViewerTestTo").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("ViewerTestTo").performClick()
            rule.onNodeWithText("Move 1 photo to ViewerTestTo?").assertIsDisplayed()
            rule.onNodeWithText("It leaves ViewerTest.").assertIsDisplayed()
            rule.onNodeWithText("Cancel").performClick()
            rule.onNodeWithText("Move 1 photo to ViewerTestTo?").assertDoesNotExist()
            assertEquals(tiles[0].id, viewerTile)
        } finally {
            mediaSwitch(on = false)
            resolver.delete(other, null, null)
        }
    }

    // Move out in the vault viewer asks first, like the folder's select bar (mockup "Move out, every time")
    @Test fun vault_moveOut_asksFirst() {
        val locked = VaultItem(1, "a.mp4", "video/mp4", 0, 0, 1, 8, 8, 1_000, "Pictures/").tile
        vaultKeys = VaultKeys(VaultKeys.random())
        try {
            rule.setContent { MemoriaTheme { Viewer(locked.id, listOf(locked), onBack = {}, vault = true) } }
            rule.onNodeWithContentDescription("Move out").performClick()
            rule.onNodeWithText("Move 1 video out?").assertIsDisplayed()
            rule.onNodeWithText("Cancel").performClick()
            rule.onNodeWithText("Move 1 video out?").assertDoesNotExist()
        } finally {
            vaultKeys = null
        }
    }

    // Share in the locked viewer: a plain copy goes to Android's share sheet, type, name and bytes kept (mockup "Locked folder, viewer")
    @Test fun vault_share_handsTheFileToTheSheet() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        VaultStore.dir(context).run { deleteRecursively(); mkdirs() }
        vaultKeys = VaultKeys(VaultKeys.random())
        val name = "viewertest-${System.nanoTime()}.jpg"
        val bytes = ByteArray(100_000) { (it * 13).toByte() }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ViewerTest")
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        resolver.openOutputStream(uri)!!.use { it.write(bytes) }
        // Android's share sheet is caught, not opened
        var sheet: android.content.Intent? = null
        val monitor = object : android.app.Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: android.content.Intent): android.app.Instrumentation.ActivityResult? {
                if (intent.action != android.content.Intent.ACTION_CHOOSER) return null
                sheet = intent
                return android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            kotlinx.coroutines.runBlocking { VaultStore.lock(context, listOf(Tile(ContentUris.parseId(uri), uri, 0L, null))) }
            resolver.delete(uri, null, null)
            val locked = kotlinx.coroutines.runBlocking { VaultStore.items(context) }.single().tile
            rule.setContent { MemoriaTheme { Viewer(locked.id, listOf(locked), onBack = {}, vault = true) } }
            rule.onNodeWithContentDescription("Share").performClick()
            rule.waitUntil(5_000) { sheet != null }

            val send = sheet!!.getParcelableExtra(android.content.Intent.EXTRA_INTENT, android.content.Intent::class.java)!!
            assertEquals(android.content.Intent.ACTION_SEND, send.action)
            assertEquals("image/jpeg", send.type)
            assertTrue(send.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            val stream = send.getParcelableExtra(android.content.Intent.EXTRA_STREAM, Uri::class.java)!!
            assertEquals(name, resolver.query(stream, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) })
            assertTrue(bytes.contentEquals(resolver.openInputStream(stream)!!.use { it.readBytes() }))
        } finally {
            instrumentation.removeMonitor(monitor)
            VaultStore.dir(context).deleteRecursively()
            VaultStore.shareDir(context).deleteRecursively()
            vaultKeys = null
        }
    }

    // The folder locks when the app goes to the background: a locked photo must not stay on screen after
    @Test fun vault_locks_closesTheViewer() {
        val locked = VaultItem(1, "a.jpg", "image/jpeg", 0, 0, 1, 8, 8, null, "Pictures/").tile
        var closed = false
        vaultKeys = VaultKeys(VaultKeys.random())
        try {
            rule.setContent { MemoriaTheme { Viewer(locked.id, listOf(locked), onBack = { closed = true }, vault = true) } }
            rule.waitForIdle()
            assertFalse(closed)
            vaultKeys = null
            rule.waitForIdle()
            assertTrue(closed)
        } finally {
            vaultKeys = null
        }
    }

    /** A real clip from the test APK (the one `VideoFileTest` uses), copied out, so the viewer's player has a file it can prepare. */
    private fun videoTile(): Tile {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.cacheDir, "viewer_swipe.mp4")
        instrumentation.context.assets.open("videos/video_land.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
        return Tile(9_001, Uri.fromFile(file), 0L, 60_000L)
    }

    /** How many pages hold the player's view. */
    private fun textures() = rule.onAllNodesWithTag("videoTexture").fetchSemanticsNodes().size

    /**
     * Swiping from a video to the next photo and back: the page that leaves must give up the texture and the
     * video page must get it back once it is in view. Two textures at once played the wrong clip (2026-11-12).
     */
    @Test fun swipe_videoToPhotoAndBack_movesTheTexture() {
        viewerTile = null
        val video = videoTile()
        rule.setContent { MemoriaTheme { Viewer(video.id, listOf(video, tiles[0], tiles[1]), onBack = {}) } }
        rule.waitUntil(20_000) { viewerTile == video.id }
        rule.waitUntil(10_000) { textures() == 1 }

        rule.onRoot().performTouchInput { swipeLeft() }
        rule.waitUntil(20_000) { viewerTile == tiles[0].id }
        rule.waitForIdle()
        rule.waitUntil(10_000) { textures() == 0 }

        rule.onRoot().performTouchInput { swipeRight() }
        rule.waitUntil(20_000) { viewerTile == video.id }
        rule.waitUntil(10_000) { textures() == 1 }
    }

    /**
     * Dragged past the middle and back before letting go: the page in view changes twice, the player keeps the
     * same video, and the page must show it again, not a still with the sound running on (2026-11-13).
     */
    @Test fun swipe_pastTheMiddleAndBack_keepsThePicture() {
        viewerTile = null
        val video = videoTile()
        rule.setContent { MemoriaTheme { Viewer(video.id, listOf(video, tiles[0]), onBack = {}) } }
        rule.waitUntil(20_000) { textures() == 1 }

        rule.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.7f, 0f), delayMillis = 150)
            moveBy(Offset(width * 0.7f, 0f), delayMillis = 150)
            up()
        }
        rule.waitForIdle()
        assertEquals(video.id, viewerTile)
        rule.waitUntil(10_000) { textures() == 1 }
    }

    /**
     * A short, fast pull down closes the viewer: a flick decides by speed, not only distance (mockup "Motion").
     * The pull stays under the 120 dp threshold, so only its speed can close it.
     */
    @Test fun swipe_shortFastPullDown_closes() {
        var back = 0
        rule.setContent { MemoriaTheme { Viewer(tiles[0].id, tiles, onBack = { back++ }) } }
        rule.waitForIdle()
        val pull = with(rule.density) { 60.dp.toPx() }
        rule.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.3f))
            // two moves: one sample is not enough for the velocity tracker
            moveBy(Offset(0f, pull / 2), delayMillis = 20)
            moveBy(Offset(0f, pull / 2), delayMillis = 20)
            up()
        }
        rule.waitUntil(10_000) { back == 1 }
    }

    /** Playing, the controls fade 2 s after the last touch (mockup "Video, playing"); the 5 s clip still plays then. */
    @Test fun video_controlsFadeWhilePlaying() {
        val video = videoTile()
        rule.setContent { MemoriaTheme { Viewer(video.id, listOf(video), onBack = {}) } }
        rule.onNodeWithContentDescription("Share").assertIsDisplayed()
        // 7 s on the Mac's emulator, 13 s on CI's slower one
        rule.waitUntil(20_000) { runCatching { rule.onNodeWithContentDescription("Share").assertIsNotDisplayed() }.isSuccess }
    }
}
