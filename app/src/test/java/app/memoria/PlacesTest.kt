package app.memoria

import android.net.Uri
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.Tile
import app.memoria.data.Place
import app.memoria.data.dates
import app.memoria.data.latestTrip
import app.memoria.data.places
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/** A town's cover (the photo the tagger finds nicest, else the newest) and the latest trip. Robolectric: [Tile] needs a real Uri. */
@RunWith(AndroidJUnit4::class)
class PlacesTest {

    private fun tile(id: Long, date: Long) = Tile(id, Uri.parse("content://media/external/images/media/$id"), date, null)
    private fun row(id: Long, town: Int = 7) = PhotoRow(id, "p$id", PhotoKind.camera, townId = town, town = "Town")

    private val rows = listOf(row(1), row(2), row(3))

    @Test fun scoredPhotoWins_overANewerUnscoredOne() {
        val tiles = listOf(tile(1, 100), tile(2, 300), tile(3, 200))
        assertEquals(1L, places(rows, tiles, mapOf(1L to 0.2f, 3L to 0.1f)).single().cover?.id)
    }

    @Test fun highestScoreWins_evenWhenItIsOldest() {
        val tiles = listOf(tile(1, 300), tile(2, 200), tile(3, 100))
        assertEquals(3L, places(rows, tiles, mapOf(1L to 0.05f, 2L to 0.1f, 3L to 0.4f)).single().cover?.id)
    }

    @Test fun noScores_coverIsTheNewest() {
        val tiles = listOf(tile(1, 100), tile(2, 300), tile(3, 200))
        assertEquals(2L, places(rows, tiles).single().cover?.id)
    }

    // one photo for each day given, newest first
    private fun town(id: Int, vararg days: LocalDate) =
        Place(id, "T$id", days.sortedDescending().mapIndexed { i, d -> tile(id * 1000L + i, d.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()) })
    private fun trip(vararg places: Place) = latestTrip(places.toList(), ZoneOffset.UTC)
    private fun run(from: LocalDate, count: Int, step: Long = 0) = Array(count) { from.plusDays(it * step) }

    private val home = town(1, *run(LocalDate.of(2026, 1, 1), 30, step = 10))

    @Test fun trip_isTheNewestOne_neverHome() {
        val old = town(2, *run(LocalDate.of(2025, 3, 1), 50))
        val new = town(3, *run(LocalDate.of(2026, 5, 1), 10))
        assertEquals(3, trip(home, old, new)?.place?.id)
        assertEquals(null, trip(home))
        assertEquals(null, trip())
    }

    @Test fun trip_nineNewerPhotosAreNoTrip() {
        val stop = town(2, *run(LocalDate.of(2026, 6, 1), 9))
        assertEquals(3, trip(home, stop, town(3, *run(LocalDate.of(2026, 5, 1), 10)))?.place?.id)
        // in the same town: the older visit is the trip
        val both = town(2, *run(LocalDate.of(2026, 6, 1), 9), *run(LocalDate.of(2026, 5, 1), 12))
        assertEquals(12, trip(home, both)?.tiles?.size)
    }

    @Test fun trip_endsAtAGapOverThreeDays() {
        assertEquals(10, trip(home, town(2, *run(LocalDate.of(2026, 5, 1), 10, step = 3)))?.tiles?.size)
        assertEquals(null, trip(home, town(2, *run(LocalDate.of(2026, 5, 1), 10, step = 4))))
    }

    @Test fun tripDates_nameTheYearOnlyWhenNeeded() {
        fun dates(from: LocalDate, to: LocalDate) =
            trip(home, town(2, *run(from, 9), to))!!.dates(ZoneOffset.UTC, today = LocalDate.of(2026, 12, 27))
        assertEquals("14 to 16 November", dates(LocalDate.of(2026, 11, 14), LocalDate.of(2026, 11, 16)))
        assertEquals("14 November", dates(LocalDate.of(2026, 11, 14), LocalDate.of(2026, 11, 14)))
        assertEquals("30 October to 2 November", dates(LocalDate.of(2026, 10, 30), LocalDate.of(2026, 11, 2)))
        assertEquals("14 to 16 November 2023", dates(LocalDate.of(2023, 11, 14), LocalDate.of(2023, 11, 16)))
        assertEquals("30 December 2025 to 2 January 2026", dates(LocalDate.of(2025, 12, 30), LocalDate.of(2026, 1, 2)))
    }
}
