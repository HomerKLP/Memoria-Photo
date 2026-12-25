package app.memoria

import android.content.ContentUris
import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Tile
import app.memoria.data.VaultKeys
import app.memoria.data.VaultStore
import app.memoria.data.cornerString
import app.memoria.data.photosByIds
import app.memoria.data.thumbKey
import app.memoria.data.thumbs
import app.memoria.data.uprightCorners
import app.memoria.data.vaultKeys
import app.memoria.data.viewerPhoto
import app.memoria.ml.loadPhoto
import app.memoria.ui.common.Thumb
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.IOException
import kotlin.math.min
import kotlinx.coroutines.runBlocking

/**
 * `assets/media.tsv`: one row per test photo and video, with what the app must do with it. Columns:
 * file, expect (upright, opens, plays, plays or card, card), shape (width:height on screen), orientation
 * (a photo's 1-8, junk 0 / 9, or -), codec and sound (videos), about and source (for people only).
 * `MediaTableTest` checks every file has a row.
 */
fun mediaTable(): List<Map<String, String>> {
    val lines = InstrumentationRegistry.getInstrumentation().context.assets.open("media.tsv").bufferedReader().readLines().filter { it.isNotBlank() }
    val head = lines.first().split('\t')
    return lines.drop(1).map { head.zip(it.split('\t')).toMap() }
}

/**
 * Bugs that depend on the photo file: every photo row of
 * `media.tsv` is put in MediaStore and shown through the app's real paths, the grid tile, the viewer
 * decode and the index decode. A made file ("upright") is a picture with red, green, blue and yellow
 * corners (top-left, top-right, bottom-left, bottom-right), so the corner colours tell how it was turned;
 * a real file ("opens") must come out in its shape. Made by `bench/fixtures.py`. A new row is a new case.
 * Runs on an emulator like `BehaviorTest`, never on the phone.
 */
@RunWith(Parameterized::class)
class PhotoFileTest(private val name: String, private val row: Map<String, String>) {

    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun files(): List<Array<Any>> = mediaTable().filter { it["file"]!!.startsWith("fixtures/") }.map { arrayOf(it["file"]!!, it) }
    }

    @get:Rule val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private var added: Tile? = null

    // From the EXIF spec, not from what Android returns: what the viewer must show for each orientation
    // (corners as top-left top-right bottom-left bottom-right) of a picture stored as R G / B Y.
    // junk tags (0, 9), no tag, and PNG / WebP show as stored
    private val expected = uprightCorners[row["orientation"]!!.toIntOrNull()] ?: "RGBY"
    private val shape: Float? = row["shape"]!!.split(':').takeIf { it.size == 2 }?.let { it[0].toFloat() / it[1].toFloat() }

    @After fun removeTestPhoto() {
        added?.let { resolver.delete(it.uri, null, null) }
    }

    /** The fixture as the app sees any photo: a MediaStore row, with the tile built by the app's own query. */
    private fun tile(): Tile {
        val bytes = try {
            InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { it.readBytes() }
        } catch (e: IOException) {
            fail("$name is missing from the test assets: run `uv run bench/fixtures.py`")
            throw e
        }
        val ext = name.substringAfterLast('.')
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "photofile_" + name.substringAfterLast('/'))
            put(MediaStore.MediaColumns.MIME_TYPE, mapOf("jpg" to "image/jpeg", "dng" to "image/x-adobe-dng")[ext] ?: "image/$ext")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PhotoFileTest")
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        resolver.openOutputStream(uri)!!.use { it.write(bytes) }
        // MediaStore reads the size and orientation a moment after the file is written
        val until = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < until &&
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.WIDTH), null, null, null)?.use { it.moveToFirst() && it.getInt(0) > 0 } != true) Thread.sleep(100)
        return photosByIds(context, listOf(ContentUris.parseId(uri))).single().also { added = it }
    }

    /** The picture's colour at the middle of each quarter: top-left, top-right, bottom-left, bottom-right. */
    private fun pixels(bitmap: Bitmap): List<Int> {
        val b = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
        return listOf(1 to 1, 3 to 1, 1 to 3, 3 to 3).map { (x, y) -> b.getPixel(b.width * x / 4, b.height * y / 4) }
    }

    private fun assertUpright(where: String, bitmap: Bitmap) {
        if (row["expect"] == "upright") assertEquals("$where of $name (${bitmap.width}x${bitmap.height}, pixels ${pixels(bitmap).joinToString(" ") { "%06x".format(it and 0xffffff) }})", expected, cornerString(bitmap))
        else assertEquals("$where of $name (${bitmap.width}x${bitmap.height}), width / height", shape!!, bitmap.width.toFloat() / bitmap.height, shape * 0.05f)
    }

    /** The picture the grid tile draws: `Thumb` keeps it in the `thumbs` cache once it is loaded. */
    private fun gridBitmap(tile: Tile): Bitmap {
        thumbs.remove(tile.thumbKey)
        rule.setContent { Thumb(tile, Modifier.size(120.dp)) }
        runCatching { rule.waitUntil(10_000) { thumbs.get(tile.thumbKey) != null } }.onFailure { fail("the grid tile of $name never loaded") }
        return thumbs.get(tile.thumbKey)!!
    }

    @Test fun grid_showsThePhotoTurned() = assertUpright("grid tile", gridBitmap(tile()))

    @Test fun viewer_showsThePhotoTurned() = assertUpright("viewer", viewerPhoto(context, tile()))

    // A locked photo decodes from the vault's bytes, not from MediaStore, and must come out turned the same
    @Test fun lockedViewer_showsThePhotoTurned() {
        VaultStore.dir(context).run { deleteRecursively(); mkdirs() } // the key's first save makes it in the app
        vaultKeys = VaultKeys(VaultKeys.random())
        try {
            val item = runBlocking { VaultStore.lock(context, listOf(tile())) }.items.single()
            assertUpright("locked viewer", viewerPhoto(context, item.tile))
        } finally {
            VaultStore.dir(context).deleteRecursively()
            vaultKeys = null
        }
    }

    @Test fun index_seesThePhotoTurned() {
        val t = tile()
        assertUpright("index 640 px decode", loadPhoto(resolver, t.uri, 640))
        assertUpright("index full decode", loadPhoto(resolver, t.uri))
    }

    // The tile is 1/3 of the screen minus the 1 dp gaps; a picture stretched more than 1.2x looks soft.
    // The phone's soft HEIC thumbs do not show on the API 37 emulator (bugs.md), so HEIC passes here.
    @Test fun grid_isSharp() {
        val bitmap = gridBitmap(tile())
        val tilePx = (context.resources.displayMetrics.let { it.widthPixels - 2 * it.density } / 3).toInt()
        assertTrue("grid tile of $name is ${bitmap.width}x${bitmap.height}, a $tilePx px tile needs at least ${tilePx / 1.2f} on the short side", min(bitmap.width, bitmap.height) >= tilePx / 1.2f)
    }
}
