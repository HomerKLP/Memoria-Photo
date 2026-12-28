package app.memoria

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Db
import app.memoria.data.PhotoTagRow
import app.memoria.data.PhotosRepository
import app.memoria.data.Tag
import app.memoria.data.bigKey
import app.memoria.data.thumbKey
import app.memoria.data.thumbs
import app.memoria.data.Tile
import app.memoria.data.timeline
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.photos.PhotosScreen
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** The month cover of the Immersive layout, on the real screen and DB. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real drawing, so captureToImage reads pixels
class MonthCoverTest {
    @get:Rule val rule = createComposeRule()
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val release = CountDownLatch(1)

    /** MediaStore with two photos of one month: 2 is the newest. */
    class TwoPhotos : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, cols: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor = MatrixCursor(cols!!).apply {
            if (selection?.startsWith("_special_format") != true) for (id in 1L..2L) addRow(cols.map {
                when (it) {
                    FileColumns._ID -> id
                    FileColumns.MEDIA_TYPE -> FileColumns.MEDIA_TYPE_IMAGE
                    FileColumns.DATE_TAKEN -> 1_760_000_000_000 + id
                    FileColumns.DISPLAY_NAME -> "$id.jpg"
                    FileColumns.RELATIVE_PATH -> "DCIM/Camera/"
                    else -> 0
                }
            })
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    }

    @Before fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.ACCESS_MEDIA_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        app.getSharedPreferences("media", Context.MODE_PRIVATE).edit().putBoolean("asked", true).commit()
        app.getSharedPreferences("view", Context.MODE_PRIVATE).edit().putBoolean("immersive", true).commit()
        Robolectric.buildContentProvider(TwoPhotos::class.java).create(MediaStore.AUTHORITY)
    }

    @After fun clear() {
        release.countDown()
        thumbs.evictAll()
        PhotosRepository.timeline.value = null
        PhotosRepository.clusters.value = null
        PhotosRepository.covers.value = null
        app.getSharedPreferences("view", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking(Dispatchers.IO) { Db.get(app).clearAllTables() }
    }

    /** The cover's pixel above the dark fade. */
    private fun cover() = rule.onNodeWithTag("monthOpener").captureToImage().toPixelMap().let { it[it.width / 2, it.height / 6] }

    @Test fun beforeTheScoresLoad_noPhotoShows_thenTheBestOne() {
        runBlocking(Dispatchers.IO) {
            Tag.load(app)
            Db.get(app).index().insertTags(listOf(PhotoTagRow(1, Tag.stamp, "nice 0.9"), PhotoTagRow(2, Tag.stamp, "nice 0.1")))
        }
        val items = timeline(app)
        for (t in items.filterIsInstance<Tile>()) {
            val picture = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor((if (t.id == 1L) Color.Blue else Color.Red).toArgb()) }
            thumbs.put(t.thumbKey, picture)
            thumbs.put(t.bigKey, picture)
        }
        PhotosRepository.timeline.value = items
        PhotosRepository.clusters.value = emptyList()
        val busy = CountDownLatch(64) // Dispatchers.IO runs 64 at once: with all held, no score can load
        repeat(64) { CoroutineScope(Dispatchers.IO).launch { busy.countDown(); release.await() } }
        assertTrue(busy.await(10, TimeUnit.SECONDS))

        rule.setContent { MemoriaTheme { Surface { PhotosScreen(onOpen = { _, _ -> }) } } }
        val first = cover()
        release.countDown()
        rule.waitUntil(10_000) { cover() == Color.Blue }
        assertNotEquals("the newest photo showed before the scores loaded", Color.Red, first)
    }
}
