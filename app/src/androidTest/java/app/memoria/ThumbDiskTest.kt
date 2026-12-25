package app.memoria

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.data.Tile
import app.memoria.data.photosByIds
import app.memoria.data.readThumb
import app.memoria.data.thumbFile
import app.memoria.data.thumbKey
import app.memoria.data.thumbs
import app.memoria.ui.common.Thumb
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The grid tile through `Thumb`: made from the file, saved as WebP, read back, new for an edited file. */
@RunWith(AndroidJUnit4::class)
class ThumbDiskTest {

    @get:Rule val rule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val px = context.resources.displayMetrics.widthPixels / 3
    private val source = File(context.cacheDir, "thumbdisk-source.jpg")

    @After fun clean() {
        source.delete()
        listOf(100L, 101L).forEach { thumbs.remove(tile(it).thumbKey); thumbFile(context, tile(it), px).delete() }
    }

    private fun photo(color: Int) = source.outputStream().use {
        Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.JPEG, 90, it)
    }

    private fun tile(modified: Long) = Tile(-77, Uri.fromFile(source), 0L, null, modified = modified)

    private fun center(b: Bitmap) = b.getPixel(b.width / 2, b.height / 2)

    // The worker as Android runs it: a MediaStore photo gets its saved tile without any screen showing it
    @Test fun worker_makesTheTilesOfTheLibrary() {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "thumbdisk-${System.nanoTime()}.jpg")
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ThumbDiskTest/")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        try {
            photo(Color.RED)
            resolver.openOutputStream(uri)!!.use { out -> source.inputStream().use { it.copyTo(out) } }
            // MediaStore reads the size and sets the modified time a moment after the file is written, and the tile's key holds that time
            val until0 = System.currentTimeMillis() + 3000
            while (System.currentTimeMillis() < until0 &&
                resolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.WIDTH), null, null, null)?.use { it.moveToFirst() && it.getInt(0) > 0 } != true) Thread.sleep(100)
            val tile = photosByIds(context, listOf(android.content.ContentUris.parseId(uri))).single()
            thumbFile(context, tile, px).delete()

            ThumbWorker.start(context)
            val work = androidx.work.WorkManager.getInstance(context)
            val until = System.currentTimeMillis() + 120_000
            while (System.currentTimeMillis() < until && work.getWorkInfosForUniqueWork("thumbs").get().none { it.state.isFinished }) Thread.sleep(500)

            assertTrue("the worker did not finish", work.getWorkInfosForUniqueWork("thumbs").get().any { it.state == androidx.work.WorkInfo.State.SUCCEEDED })
            assertTrue("no saved tile for the library photo", thumbFile(context, tile, px).length() > 0)
            thumbFile(context, tile, px).delete()
        } finally {
            resolver.delete(uri, null, null)
        }
    }

    @Test fun thumb_isMadeFromTheFile_savedAsWebP_andReadBack() {
        clean()
        photo(Color.RED)
        val shown = mutableStateOf(tile(100))
        rule.setContent { Thumb(shown.value, Modifier.size(120.dp)) }
        rule.waitUntil(10_000) { thumbs.get(tile(100).thumbKey) != null }

        val made = thumbs.get(tile(100).thumbKey)!!
        assertEquals("short side is the tile size", px, made.width)
        assertEquals("shape kept", px * 4 / 3.0, made.height.toDouble(), 1.0)
        assertTrue(Color.red(center(made)) > 200 && Color.blue(center(made)) < 60)
        val file = thumbFile(context, tile(100), px)
        assertTrue("saved", file.length() > 0)

        // an edit: same id, new modified time, other picture
        photo(Color.BLUE)
        shown.value = tile(101)
        rule.waitUntil(10_000) { thumbs.get(tile(101).thumbKey) != null }
        assertTrue(Color.blue(center(thumbs.get(tile(101).thumbKey)!!)) > 200)
        assertTrue("the old file stays for the trim", file.exists() && thumbFile(context, tile(101), px).exists())

        // the file is the picture: read it back with the source gone
        source.delete()
        val back = readThumb(file)!!
        assertEquals(made.width to made.height, back.width to back.height)
        assertTrue(Color.red(center(back)) > 200)
    }
}
