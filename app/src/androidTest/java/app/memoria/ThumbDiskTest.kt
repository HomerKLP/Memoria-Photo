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
