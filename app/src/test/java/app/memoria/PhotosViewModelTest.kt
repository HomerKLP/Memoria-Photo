package app.memoria

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Header
import app.memoria.data.PhotoClusterRow
import app.memoria.data.PhotosRepository
import app.memoria.data.Tile
import app.memoria.data.TimelineItem
import app.memoria.data.clusterStamp
import app.memoria.ui.photos.ClusterViewModel
import app.memoria.ui.photos.FavoritesViewModel
import app.memoria.ui.photos.PhotosViewModel
import app.memoria.ui.photos.PickViewModel
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** The Photos timeline's owner and what its ViewModel makes of it. */
@RunWith(AndroidJUnit4::class)
class PhotosViewModelTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val store = ViewModelStore()
    private val photos = listOf(Header("m", "October 2026", true), Header("d", "Today", false), tile(3), tile(2), tile(1))

    private fun tile(id: Long) = Tile(id, Uri.EMPTY, id, null)
    private fun ids(items: List<TimelineItem>?) = items?.filterIsInstance<Tile>()?.map { it.id }
    private fun model() = PhotosViewModel(app).also { store.put("photos", it) }
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun until(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!check()) {
            assertTrue("timed out", System.currentTimeMillis() < end)
            idle()
            Thread.sleep(5)
        }
    }

    @Before fun empty() {
        PhotosRepository.timeline.value = null
        PhotosRepository.clusters.value = null
        PhotosRepository.favorites.value = null
        app.getSharedPreferences("view", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After fun clear() { store.clear(); empty() }

    @Test fun aLoadFromBeforeADelete_doesNotBringThePhotoBack() = runBlocking {
        PhotosRepository.load { photos }
        val read = CompletableDeferred<List<TimelineItem>>()
        val old = async(start = CoroutineStart.UNDISPATCHED) { PhotosRepository.load { read.await() } }
        PhotosRepository.forget(setOf(2))
        read.complete(photos)
        old.await()
        assertEquals(listOf(3L, 1L), ids(PhotosRepository.timeline.value))

        PhotosRepository.load { photos.dropLast(1) } // a load asked after the delete writes
        assertEquals(listOf(3L, 2L), ids(PhotosRepository.timeline.value))
    }

    @Test fun aChangeBeforeTheFirstLoadEnds_stillLetsItShow() = runBlocking {
        val read = CompletableDeferred<List<TimelineItem>>()
        val first = async(start = CoroutineStart.UNDISPATCHED) { PhotosRepository.load { read.await() } }
        PhotosRepository.setFavorite(setOf(2), true)
        read.complete(photos)
        first.await()
        assertEquals(listOf(3L, 2L, 1L), ids(PhotosRepository.timeline.value))
    }

    @Test fun setFavorite_changesOnlyTheHeart() = runBlocking {
        PhotosRepository.load { photos }
        PhotosRepository.setFavorite(setOf(2), true)
        assertEquals(tile(2).copy(favorite = true), PhotosRepository.timeline.value!!.first { it is Tile && it.id == 2L })
        assertEquals(tile(3), PhotosRepository.timeline.value!!.first { it is Tile && it.id == 3L })
    }

    @Test fun theGridWaitsForTheClusters_unlessGroupingIsOff() {
        val model = model()
        PhotosRepository.timeline.value = photos
        idle()
        assertTrue(model.state.value.waiting)

        PhotosRepository.clusters.value = listOf(1L, 2L).map { PhotoClusterRow(it, 2L, clusterStamp()) }
        idle()
        assertFalse(model.state.value.waiting)
        assertEquals(listOf(3L, 2L), ids(model.state.value.grouped))

        model.changeGroupSimilar(false)
        idle()
        assertNull(model.state.value.grouped)
        assertEquals(listOf(3L, 2L, 1L), ids(model.state.value.items))
    }

    @Test fun theViewMenusPicks_areThereNextTime() {
        val first = model()
        first.changeGroupSimilar(false)
        first.changeImmersive(true)
        val next = PhotosViewModel(app)
        store.put("next", next)
        assertFalse(next.state.value.groupSimilar)
        assertTrue(next.immersive)
    }

    @Test fun favorites_openOnTheLastCopy_andDropADeletedPhoto() {
        PhotosRepository.favorites.value = photos
        val model = FavoritesViewModel(app)
        store.put("favorites", model)
        assertEquals(listOf(3L, 2L, 1L), model.favorites.value!!.all.map { it.id })
        PhotosRepository.forget(setOf(2))
        idle()
        assertEquals(listOf(3L, 1L), model.favorites.value!!.all.map { it.id })
    }

    @Test fun similarPhotos_openOnTheTimelinesCopy_andCloseWhenOneIsLeft() {
        PhotosRepository.timeline.value = photos
        PhotosRepository.clusters.value = listOf(1L, 2L).map { PhotoClusterRow(it, 2L, clusterStamp()) }
        val model = ClusterViewModel(app, 2)
        store.put("cluster", model)
        assertEquals(2L, model.cluster!!.best.id)
        assertEquals(listOf(1L), model.cluster!!.others.map { it.id })
        assertFalse(model.gone)

        model.load() // neither the DB nor MediaStore has them
        until { model.gone }
        assertEquals(2L, model.cluster!!.best.id) // still drawn while the page slides out
    }

    @Test fun selectMode_endsOnYes_andStaysOnNo() {
        val model = PickViewModel(app)
        store.put("pick", model)
        model.select(setOf(1, 2))
        model.selection.start(tile(1))
        val edits = PhotosRepository.edits.value
        model.answered(false)
        idle()
        assertEquals(setOf(1L, 2L), model.ids)
        assertTrue(model.selection.active)

        model.answered(true)
        idle()
        assertNull(model.ids)
        assertFalse(model.selection.active)
        assertEquals(edits + 2, PhotosRepository.edits.value) // our own photos changed before the question, even on No
    }

    @Test fun aBurstOfNewPhotos_countsOnce() {
        val model = model()
        idle()
        repeat(5) {
            app.contentResolver.notifyChange(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null)
            idle(100)
        }
        assertEquals(0, model.mediaChanges.value)
        idle(300)
        assertEquals(1, model.mediaChanges.value)
    }
}
