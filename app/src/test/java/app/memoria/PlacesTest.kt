package app.memoria

import android.net.Uri
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.Tile
import app.memoria.data.Place
import app.memoria.data.dates
import app.memoria.data.FaceVec
import app.memoria.data.Person
import app.memoria.data.homeOf
import app.memoria.data.latestVisit
import app.memoria.data.peopleIn
import app.memoria.data.placeNote
import app.memoria.data.places
import app.memoria.ui.places.withNames
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/** A town's cover (the photo the tagger finds nicest, else the newest) and the latest place. Robolectric: [Tile] needs a real Uri. */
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
    private fun latest(vararg places: Place) = latestVisit(places.toList(), homeOf(places.toList(), ZoneOffset.UTC), ZoneOffset.UTC)
    private fun run(from: LocalDate, count: Int, step: Long = 0) = Array(count) { from.plusDays(it * step) }

    private val home = town(1, *run(LocalDate.of(2026, 1, 1), 30, step = 10))

    @Test fun latest_isTheNewestOne_neverHome() {
        val old = town(2, *run(LocalDate.of(2025, 3, 1), 50))
        val new = town(3, *run(LocalDate.of(2026, 5, 1), 10))
        assertEquals(3, latest(home, old, new)?.place?.id)
        assertEquals(null, latest(home))
        assertEquals(null, latest())
    }

    @Test fun latest_skipsAVisitOfNinePhotos() {
        val stop = town(2, *run(LocalDate.of(2026, 6, 1), 9))
        assertEquals(3, latest(home, stop, town(3, *run(LocalDate.of(2026, 5, 1), 10)))?.place?.id)
        // in the same town: the older visit counts
        val both = town(2, *run(LocalDate.of(2026, 6, 1), 9), *run(LocalDate.of(2026, 5, 1), 12))
        assertEquals(12, latest(home, both)?.tiles?.size)
    }

    @Test fun latest_endsAtAGapOverThreeDays() {
        assertEquals(10, latest(home, town(2, *run(LocalDate.of(2026, 5, 1), 10, step = 3)))?.tiles?.size)
        assertEquals(null, latest(home, town(2, *run(LocalDate.of(2026, 5, 1), 10, step = 4))))
    }

    @Test fun latestDates_nameTheYearOnlyWhenNeeded() {
        fun dates(from: LocalDate, to: LocalDate) =
            latest(home, town(2, *run(from, 9), to))!!.dates(ZoneOffset.UTC, today = LocalDate.of(2026, 12, 27))
        assertEquals("14 to 16 November", dates(LocalDate.of(2026, 11, 14), LocalDate.of(2026, 11, 16)))
        assertEquals("14 November", dates(LocalDate.of(2026, 11, 14), LocalDate.of(2026, 11, 14)))
        assertEquals("30 October to 2 November", dates(LocalDate.of(2026, 10, 30), LocalDate.of(2026, 11, 2)))
        assertEquals("14 to 16 November 2023", dates(LocalDate.of(2023, 11, 14), LocalDate.of(2023, 11, 16)))
        assertEquals("30 December 2025 to 2 January 2026", dates(LocalDate.of(2025, 12, 30), LocalDate.of(2026, 1, 2)))
    }

    @Test fun placeNote_firstAndLastYear() {
        fun note(vararg days: LocalDate) = placeNote(town(2, *days), ZoneOffset.UTC)
        assertEquals("12 photos · 2026", note(*run(LocalDate.of(2026, 5, 1), 12)))
        assertEquals("14 photos · 2020 to 2026", note(*run(LocalDate.of(2026, 5, 1), 12), *run(LocalDate.of(2020, 5, 1), 2)))
        assertEquals("1 photo", placeNote(Place(2, "T2", listOf(tile(1, 0))), ZoneOffset.UTC)) // no date
    }

    @Test fun peopleIn_namedPeopleWithThreePhotosThere() {
        val place = town(1, *run(LocalDate.of(2026, 5, 1), 10)) // photos 1000 to 1009
        fun person(id: Long, name: String?, photos: LongRange, hidden: Boolean = false, pet: Boolean = false) = photos.map {
            FaceVec(id * 100 + it, it, FloatArray(4), FloatArray(0), 0.9f, PhotoKind.camera, id, pet = pet)
        }.let { Person(it, it.first(), id, name, hidden) }
        val people = listOf(
            person(1, "Dana", 1000L..1002L), person(2, "Arman", 1000L..1005L), person(3, null, 1000L..1009L), person(4, "Bota", 1000L..1001L),
            person(5, "Ivan", 1000L..1009L, hidden = true), person(6, "Rex", 1000L..1009L, pet = true), person(7, "Mia", 1L..9L),
            person(8, "Me", 1000L..1009L),
        )
        assertEquals(listOf("Arman", "Dana"), peopleIn(place, people).map { it.name })
    }

    @Test fun withNames_joinsUpToThree() {
        assertEquals("With Dana", withNames(listOf("Dana")))
        assertEquals("With Dana and Arman", withNames(listOf("Dana", "Arman")))
        assertEquals("With Dana, Arman and Mia", withNames(listOf("Dana", "Arman", "Mia")))
        assertEquals("With Dana, Arman and 2 more", withNames(listOf("Dana", "Arman", "Mia", "Bota")))
    }
}
