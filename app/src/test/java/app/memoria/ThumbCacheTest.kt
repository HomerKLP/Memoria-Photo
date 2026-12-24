package app.memoria

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.data.Tile
import app.memoria.data.coverPx
import app.memoria.data.dropThumbs
import app.memoria.data.makeTile
import app.memoria.data.readThumb
import app.memoria.data.thumbFile
import app.memoria.data.thumbKey
import app.memoria.data.thumbs
import app.memoria.data.trimThumbs
import app.memoria.data.warmThumbs
import app.memoria.data.writeThumb
import app.memoria.ui.albums.Album
import app.memoria.ui.categories.Category
import app.memoria.ui.library.LibraryData
import app.memoria.ui.library.covers
import app.memoria.ui.places.Place
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The grid tile's own picture and its disk cache. The tile through `Thumb` is in androidTest (`ThumbDiskTest`): Robolectric never hands the load back to the composition. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real WebP and JPEG codecs
class ThumbCacheTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val px = context.resources.displayMetrics.widthPixels / 3
    private val source = File(context.cacheDir, "source.jpg")

    @After fun clean() {
        thumbs.evictAll()
        context.cacheDir.deleteRecursively()
    }

    private fun photo(color: Int) = source.outputStream().use {
        Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.JPEG, 90, it)
    }

    private fun tile(modified: Long) = Tile(7, Uri.fromFile(source), 0L, null, modified = modified)

    private fun center(b: Bitmap) = b.getPixel(b.width / 2, b.height / 2)

    @Test fun editedFile_getsANewKeyAndFile() {
        assertNotEquals(tile(100).thumbKey, tile(101).thumbKey)
        assertNotEquals(thumbFile(context, tile(100), px), thumbFile(context, tile(101), px))
        assertNotEquals(thumbFile(context, tile(100), px), thumbFile(context, tile(100), px + 1))
    }

    @Test fun makeTile_halvesThenSmoothsToTheTileSize() {
        photo(Color.RED)
        val made = makeTile(context, tile(100), px)!!
        assertEquals("short side is the tile size, shape kept", px to px * 4 / 3, made.width to made.height)
        assertTrue(Color.red(center(made)) > 200 && Color.blue(center(made)) < 60)
    }

    @Test fun makeTile_atCoverSize_isBiggerThanTheTilePicture() {
        photo(Color.RED)
        val cover = coverPx(context)
        assertTrue("a cover cell needs more pixels than a grid tile", cover > px)
        val made = makeTile(context, tile(100), cover)!!
        assertEquals("short side is the cover size, shape kept", cover to cover * 4 / 3, made.width to made.height)
        assertNotEquals("its own file, next to the tile one", thumbFile(context, tile(100), px), thumbFile(context, tile(100), cover))
    }

    @Test fun dropThumbs_alsoDropsTheBigPictureInMemory() {
        val t = tile(100)
        thumbs.put("${t.thumbKey}-big", Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        dropThumbs(context, listOf(t.id))
        assertNull(thumbs.get("${t.thumbKey}-big"))
    }

    @Test fun readThumb_countsAsAUse_andSkipsAMissingOrBrokenFile() {
        val file = thumbFile(context, tile(100), px)
        assertNull(readThumb(file))
        file.parentFile!!.mkdirs()
        file.writeText("not a picture")
        assertNull(readThumb(file))

        writeThumb(context, file, Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        file.setLastModified(1_000)
        assertTrue(readThumb(file) != null)
        assertTrue(file.lastModified() > 1_000_000)
    }

    @Test fun dropThumbs_removesEveryTileOfThosePhotos_andNoOtherPhoto() {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val gone = listOf(Tile(8001, Uri.EMPTY, 0L, null, modified = 100) to 360, Tile(8001, Uri.EMPTY, 0L, null, modified = 101) to 120)
        val stays = Tile(80010, Uri.EMPTY, 0L, null, modified = 100) // "80010-" must not match id 8001
        (gone + (stays to 360)).forEach { (t, px) -> writeThumb(context, thumbFile(context, t, px), bitmap); thumbs.put(t.thumbKey, bitmap) }

        dropThumbs(context, listOf(8001))

        assertEquals(listOf(false, false, true), (gone + (stays to 360)).map { (t, px) -> thumbFile(context, t, px).exists() })
        assertEquals(listOf(false, false, true), (gone.map { it.first } + stays).map { thumbs.get(it.thumbKey) != null })
    }

    private fun tiles(n: Int) = (1..n).map { Tile(it.toLong(), Uri.fromFile(source), 0L, null, modified = 100) }

    @Test fun warm_makesTheMissingTiles_andSkipsTheSavedOnes() = runBlocking {
        photo(Color.RED)
        assertEquals(3, warmThumbs(context, tiles(3), px))
        assertTrue(tiles(3).all { thumbFile(context, it, px).length() > 0 })

        assertEquals("a second run has nothing left", 0, warmThumbs(context, tiles(3), px))
        assertEquals("only the new one", 1, warmThumbs(context, tiles(4), px))
    }

    // The guard: at the budget the run ends, so the trim never deletes tiles the run just made, and nothing is made twice
    @Test fun warm_stopsAtTheBudget_andLockedTilesAreSkipped() = runBlocking {
        photo(Color.RED)
        val locked = Tile(-1, Uri.fromFile(source), 0L, null, vault = true)
        assertEquals(1, warmThumbs(context, listOf(locked) + tiles(5), px, budget = 1))
        assertEquals(listOf(true, false, false, false, false), tiles(5).map { thumbFile(context, it, px).exists() })
        assertFalse(thumbFile(context, locked, px).exists())

        assertEquals("a folder at the budget makes nothing", 0, warmThumbs(context, tiles(5), px, budget = 1))
    }

    @Test fun covers_areTheFirstTilesOfEachRow() {
        val t = (1L..6L).map { Tile(it, Uri.EMPTY, 0L, null) }
        val data = LibraryData(
            faces = emptyList(), unsure = emptyList(), albums = listOf(Album(1, "a", listOf(t[0], t[1])), Album(2, "b", emptyList())),
            favorites = 0, videos = 0, trash = 0,
            places = listOf(Place(1, "p", listOf(t[2]), cover = t[3]), Place(2, "q", listOf(t[2]))),
            categories = listOf(Category("c", "c", emptyList(), cover = t[4], tiles = listOf(t[4], t[5]))),
        )
        assertEquals(listOf(t[0], t[3], t[4]), data.covers())
    }

    // A load that was decoding the photo while it was locked ends after dropThumbs: its write must not stay
    @Test fun write_afterTheLock_isDeleted_andOtherPhotosAreKept() {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val locked = Tile(8002, Uri.EMPTY, 0L, null, modified = 100)
        val other = Tile(8003, Uri.EMPTY, 0L, null, modified = 100)
        dropThumbs(context, listOf(8002))

        writeThumb(context, thumbFile(context, locked, px), bitmap)
        writeThumb(context, thumbFile(context, other, px), bitmap)

        assertFalse(thumbFile(context, locked, px).exists())
        assertTrue(thumbFile(context, other, px).exists())
    }

    @Test fun trim_dropsTheLongestUnusedFirst_andOldVersions() {
        val dir = File(context.cacheDir, "thumbs-v1").apply { mkdirs() }
        val old = File(context.cacheDir, "thumbs-v0").apply { mkdirs() }.also { File(it, "a.webp").writeText("x") }
        // five files of 1000 bytes, "0" the oldest
        val files = (0..4).map { i -> File(dir, "$i.webp").apply { writeBytes(ByteArray(1000)); setLastModified(1_000_000L + i * 1000) } }

        trimThumbs(context, limit = 4000) // over: 5000 > 4000, so down to 3600, i.e. 2 files go

        assertEquals(listOf(false, false, true, true, true), files.map { it.exists() })
        assertFalse(old.exists())
        trimThumbs(context, limit = 4000) // under the limit: nothing more goes
        assertEquals(3, dir.listFiles()!!.size)
    }
}
