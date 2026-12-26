package app.memoria

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.data.ClusterWork
import app.memoria.data.Header
import app.memoria.data.PhotoClusterRow
import app.memoria.data.Tile
import app.memoria.data.TimelineItem
import app.memoria.data.clusterStamp
import app.memoria.data.clusterWork
import app.memoria.data.findClusters
import app.memoria.data.groupClusters
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Which photos of a day make a cluster, and which one is its best. */
@RunWith(AndroidJUnit4::class)
class ClustersTest {

    private fun tile(id: Long) = Tile(id, Uri.EMPTY, 0L, null)
    // newest first, like the timeline: ids 5, 4, 3, 2, 1
    private val day = listOf(5L, 4L, 3L, 2L, 1L).map(::tile)

    // a unit vector at [deg] degrees: the cosine of two photos is cos of the angle between them
    private fun at(deg: Double) = floatArrayOf(Math.cos(Math.toRadians(deg)).toFloat(), Math.sin(Math.toRadians(deg)).toFloat())

    @Test fun neighbors_thatAreAlike_makeOneCluster_oldestFirst() {
        val v = mapOf(1L to at(0.0), 2L to at(10.0), 3L to at(90.0), 4L to at(0.0), 5L to at(5.0))
        val found = findClusters(day, v, emptyMap())
        assertEquals(listOf(listOf(1L, 2L), listOf(4L, 5L)), found.map { it.ids }) // 3 is alone between them
    }

    @Test fun bestIsTheSharpestFace_elseTheOldest() {
        val v = (1L..5L).associateWith { at(0.0) }
        assertEquals(1L, findClusters(day, v, emptyMap()).single().best)
        assertEquals(3L, findClusters(day, v, mapOf(2L to 0.4f, 3L to 0.8f, 5L to 0.6f)).single().best)
        assertEquals(2L, findClusters(day, v, mapOf(2L to 0.8f, 3L to 0.8f)).single().best) // equal: the older
    }

    @Test fun aPhotoWithNoVector_endsTheRun() {
        val v = mapOf(1L to at(0.0), 2L to at(0.0), 4L to at(0.0), 5L to at(0.0)) // 3 is a video
        assertEquals(listOf(listOf(1L, 2L), listOf(4L, 5L)), findClusters(day, v, emptyMap()).map { it.ids })
    }

    @Test fun anUnreadablePhoto_hasAnEmptyVector_endsTheRun() {
        // the tagger could not read 3: IndexWorker saves an empty vector for it
        val v = mapOf(1L to at(0.0), 2L to at(0.0), 3L to FloatArray(0), 4L to at(0.0), 5L to at(0.0))
        assertEquals(listOf(listOf(1L, 2L), listOf(4L, 5L)), findClusters(day, v, emptyMap()).map { it.ids })
    }

    @Test fun aNewThreshold_changesTheClusters() {
        val v = mapOf(1L to at(0.0), 2L to at(30.0)) // cosine 0.87
        assertEquals(0, findClusters(day, v, emptyMap(), alike = 0.9f).size)
        assertEquals(1, findClusters(day, v, emptyMap(), alike = 0.85f).size)
    }

    private fun video(id: Long) = Tile(id, Uri.EMPTY, 0L, 1000L)
    private fun row(photo: Long, cluster: Long = photo, stamp: Int = 900) = PhotoClusterRow(photo, cluster, stamp)
    private val days = listOf(listOf(tile(6), tile(5)), listOf(tile(4), tile(3), video(2)), listOf(tile(1)))
    private val all = (1L..6L).toSet()
    private fun work(rows: List<PhotoClusterRow>, tagged: Set<Long> = all - 2, stamp: Int = 900) = clusterWork(days, rows, tagged, stamp)
    private fun ids(w: ClusterWork) = w.days.map { d -> d.map { it.id } }

    @Test fun work_nothingNew_isNothing() {
        val w = work((1L..6L).filter { it != 2L }.map { row(it) })
        assertEquals(emptyList<List<Long>>(), ids(w))
        assertEquals(emptyList<Long>(), w.gone)
    }

    @Test fun work_aNewPhoto_makesOnlyItsDayDirty() {
        assertEquals(listOf(listOf(4L, 3L, 2L)), ids(work(listOf(row(1), row(3), row(5), row(6))))) // 4 has no row; the video 2 is no reason
    }

    @Test fun work_aPhotoWithNoVector_isNoReason() {
        assertEquals(emptyList<List<Long>>(), ids(work(listOf(row(1), row(3), row(4), row(5)), tagged = setOf(1L, 3L, 4L, 5L)))) // 6 is not tagged yet
    }

    @Test fun work_aClusterThatLostAPhoto_makesItsDayDirty_andForgetsTheRow() {
        // 9 was alike to 3 and 4, and is gone from the phone
        val w = work(listOf(row(1), row(3, 4), row(4, 4), row(5), row(6), row(9, 4)))
        assertEquals(listOf(listOf(4L, 3L, 2L)), ids(w))
        assertEquals(listOf(9L), w.gone)
    }

    @Test fun work_aLostSingle_onlyForgetsItsRow() {
        val w = work(listOf(row(1), row(3), row(4), row(5), row(6), row(9)))
        assertEquals(emptyList<List<Long>>(), ids(w))
        assertEquals(listOf(9L), w.gone)
    }

    @Test fun work_aNewStamp_clustersEveryDayAgain() {
        assertEquals(3, work((1L..6L).filter { it != 2L }.map { row(it) }, stamp = 850).days.size)
    }

    private fun dated(id: Long) = Tile(id, Uri.EMPTY, id, null)
    private val grid: List<TimelineItem> = listOf(Header("m", "October 2026", true), Header("d", "Sat, 11 Oct", false)) + (5L downTo 1L).map(::dated)
    private fun shown(items: List<TimelineItem>) = items.filterIsInstance<Tile>().map { it.id }
    private fun cluster(vararg ids: Long, best: Long, stamp: Int = clusterStamp()) = ids.map { PhotoClusterRow(it, best, stamp) }

    @Test fun grouping_aClusterIsOneTile_theBestPhoto_whereItSits() {
        val out = groupClusters(grid, cluster(2, 3, 4, best = 3) + cluster(5, best = 5))
        assertEquals(listOf(5L, 3L, 1L), shown(out))
        assertEquals(listOf(2L, 3L, 4L), out.filterIsInstance<Tile>().first { it.id == 3L }.stack.map { it.id }) // oldest first
        assertEquals(2, out.count { it is Header }) // headers stay
    }

    @Test fun grouping_theBestIsGone_theOldestStandsInForIt() {
        val without3 = grid.filter { it !is Tile || it.id != 3L }
        val out = groupClusters(without3, cluster(2, 3, 4, best = 3))
        assertEquals(listOf(5L, 2L, 1L), shown(out))
        assertEquals(listOf(2L, 4L), out.filterIsInstance<Tile>().first { it.id == 2L }.stack.map { it.id })
    }

    @Test fun grouping_aClusterWithOnePhotoLeft_isAPlainPhoto() {
        val out = groupClusters(grid.filter { it !is Tile || it.id !in setOf(3L, 4L) }, cluster(2, 3, 4, best = 3))
        assertEquals(listOf(5L, 2L, 1L), shown(out))
        assertEquals(emptyList<Tile>(), out.filterIsInstance<Tile>().first { it.id == 2L }.stack)
    }

    @Test fun grouping_aPhotoThatMovedToAnotherDay_showsThereAlone() {
        // 4 was clustered with 2 and 3, then its date (or the phone's time zone) moved it to the next day
        val split = listOf(Header("m", "October 2026", true), Header("d2", "Sun, 12 Oct", false), dated(5), dated(4), Header("d", "Sat, 11 Oct", false)) + (3L downTo 1L).map(::dated)
        val out = groupClusters(split, cluster(2, 3, 4, best = 3))
        assertEquals(listOf(5L, 4L, 3L, 1L), shown(out))
        assertEquals(listOf(2L, 3L), out.filterIsInstance<Tile>().first { it.id == 3L }.stack.map { it.id })
    }

    @Test fun grouping_rowsOfAnOldStamp_areIgnored() {
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), shown(groupClusters(grid, cluster(2, 3, 4, best = 3, stamp = clusterStamp() + 1))))
    }
}
