package app.memoria

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Tile
import app.memoria.data.VaultItem
import app.memoria.data.VaultKeys
import app.memoria.data.VaultStore
import app.memoria.data.vaultKeys
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.photos.viewerTile
import app.memoria.ui.viewer.Viewer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Delete and Move out in the real [Viewer] on locked made-up files. The v2 rule resumes coroutines on the main thread,
 * as the app does; the older one in `ViewerTest` does not, and the player refuses other threads.
 */
class VaultViewerTest {

    @get:Rule val rule = createComposeRule()

    private val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver

    /** Locks a made-up video of [mb] MB (the viewer streams it, so a big one costs no heap); the original goes, as after Android's confirm. */
    private fun lockMadeUp(mb: Int = 1): VaultItem {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (vaultKeys == null) {
            VaultStore.dir(context).run { deleteRecursively(); mkdirs() }
            vaultKeys = VaultKeys(VaultKeys.random())
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "viewertest-${System.nanoTime()}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/ViewerTest")
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
        val block = ByteArray(1_000_000) { it.toByte() }
        resolver.openOutputStream(uri)!!.use { out -> repeat(mb) { out.write(block) } }
        val item = runBlocking { VaultStore.lock(context, listOf(Tile(ContentUris.parseId(uri), uri, 0L, 1_000))) }.items.single()
        resolver.delete(uri, null, null)
        // The fresh file's scan is still running; a row it adds back would block Move out's write of the same path
        val until = System.currentTimeMillis() + 3_000
        var cleanSince = 0L
        while (System.currentTimeMillis() < until && (cleanSince == 0L || System.currentTimeMillis() - cleanSince < 200)) {
            if (galleryRows(item.name).isNotEmpty()) {
                dropGalleryRows(item.name)
                cleanSince = 0L
            } else if (cleanSince == 0L) cleanSince = System.currentTimeMillis()
            Thread.sleep(50)
        }
        assertTrue("a MediaStore row for ${item.name} is left", galleryRows(item.name).isEmpty())
        return item
    }

    /** Every row of the video with this name, pending and trashed ones too. */
    private fun galleryRows(name: String) = resolver.query(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
        nameBundle(name).apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }, null,
    )!!.use { c -> List(c.count) { c.moveToNext(); ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0)) } }

    private fun dropGalleryRows(name: String) {
        val trashed = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
        for (uri in galleryRows(name)) resolver.delete(uri, trashed)
    }

    private fun nameBundle(name: String) = Bundle().apply {
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.DISPLAY_NAME} = ?")
        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(name))
        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
    }

    @After fun removeLockedFiles() {
        VaultStore.dir(InstrumentationRegistry.getInstrumentation().targetContext).deleteRecursively()
        vaultKeys = null
        resolver.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf("Movies/ViewerTest/"))
    }

    private fun lockedIds() = runBlocking { VaultStore.items(InstrumentationRegistry.getInstrumentation().targetContext) }.map { it.id }.toSet()

    /** A video in the gallery by name, a half-written one too. */
    private fun inGallery(name: String): Uri? = resolver.query(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
        Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.DISPLAY_NAME} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(name))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }, null,
    )!!.use { if (it.moveToFirst()) ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, it.getLong(0)) else null }

    private fun size(uri: Uri) = resolver.openFileDescriptor(uri, "r")!!.use { it.statSize }

    // Delete in the locked viewer is the app's own work: the next item shows, and after the last one the viewer closes
    @Test fun vault_delete_removesTheItem_thenCloses() {
        viewerTile = null
        val first = lockMadeUp()
        val second = lockMadeUp()
        var closed = false
        rule.setContent { MemoriaTheme { Viewer(first.id, listOf(first.tile, second.tile), onBack = { closed = true }, vault = true) } }
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitUntil(10_000) { viewerTile == second.id }
        assertEquals(setOf(second.id), lockedIds())
        assertFalse(closed)

        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitUntil(10_000) { closed }
        assertEquals(emptySet<Long>(), lockedIds())
        assertNull(inGallery(first.name))
    }

    @Test fun vault_moveOut_putsTheFileBack_andCloses() {
        val item = lockMadeUp()
        var closed = false
        rule.setContent { MemoriaTheme { Viewer(item.id, listOf(item.tile), onBack = { closed = true }, vault = true) } }
        rule.onNodeWithContentDescription("Move out").performClick()
        rule.onNodeWithText("Move out").performClick()
        rule.waitUntil(10_000) { closed }
        assertEquals(emptySet<Long>(), lockedIds())
        assertTrue(ByteArray(1_000_000) { it.toByte() }.contentEquals(resolver.openInputStream(inGallery(item.name)!!)!!.use { it.readBytes() }))
    }

    /** Confirms Move out and stops the test clock once the copy runs: its total shows only when the keys are taken. */
    private fun startMoveOut() {
        rule.onNodeWithContentDescription("Move out").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false // the running bar would keep the test waiting until the copy ends
        rule.onNodeWithText("Move out").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.waitUntil(5_000) { rule.onAllNodesWithText("of 100.0 MB", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    // The folder locking mid-way closes the viewer, and the move still finishes
    @Test fun vault_moveOut_finishesAfterTheViewerCloses() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = lockMadeUp(mb = 100)
        var shown by mutableStateOf(true)
        rule.setContent { MemoriaTheme { if (shown) Viewer(item.id, listOf(item.tile), onBack = { shown = false }, vault = true) } }
        startMoveOut()
        val keys = vaultKeys
        vaultKeys = null // the folder locks
        rule.mainClock.advanceTimeBy(500)
        assertFalse(shown)
        vaultKeys = keys
        assertEquals("still copying as the viewer closed", setOf(item.id), lockedIds())
        runBlocking { VaultStore.sweep(context) } // waits for the move to end
        assertEquals(emptySet<Long>(), lockedIds())
        assertEquals(100_000_000L, size(inGallery(item.name)!!))
    }

    @Test fun vault_moveOut_cancel_keepsTheItemLocked() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = lockMadeUp(mb = 100)
        var closed = false
        rule.setContent { MemoriaTheme { Viewer(item.id, listOf(item.tile), onBack = { closed = true }, vault = true) } }
        startMoveOut()
        rule.onNodeWithText("Cancel").performClick()
        runBlocking { VaultStore.sweep(context) } // waits for the move to stop
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(setOf(item.id), lockedIds())
        assertNull(inGallery(item.name))
        assertFalse(closed)
    }
}
