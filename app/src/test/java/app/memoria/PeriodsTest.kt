package app.memoria

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.data.Header
import app.memoria.data.Tile
import app.memoria.data.TimelineItem
import app.memoria.data.isScreenshotPath
import app.memoria.ui.library.covers
import app.memoria.ui.photos.ZoomLevel
import app.memoria.ui.photos.coverPool
import app.memoria.ui.photos.coverPoolIds
import app.memoria.ui.photos.monthItemIndex
import app.memoria.ui.photos.monthKeyAt
import app.memoria.ui.photos.monthStops
import app.memoria.ui.photos.periods
import app.memoria.ui.photos.pickCovers
import app.memoria.ui.photos.pinchShown
import app.memoria.ui.photos.pinchTarget
import app.memoria.ui.photos.yearHeadingIndex
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The month and year tiles of the zoomed-out Photos: which 3 photos stand for a group, and how the timeline groups. */
@RunWith(AndroidJUnit4::class)
class PeriodsTest {

    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun tile(id: Long, date: Long = 0L, favorite: Boolean = false, real: Boolean = true, video: Boolean = false) = Tile(id, Uri.EMPTY, date, if (video) 1000L else null, favorite, real = real)
    private fun ids(tiles: List<Tile>) = tiles.map { it.id }
    // photo id to its tags: nice score first, then any subject tags
    private fun scores(vararg photos: Pair<Long, Map<String, Float>>) = mapOf(*photos)

    @Test fun covers_favoritesFirst_thenNicest_thenNewest() {
        val tiles = listOf(tile(1, date = 10), tile(2, date = 20), tile(3, date = 30, favorite = true), tile(4, date = 40), tile(5, date = 50))
        val nice = scores(1L to mapOf("nice" to 0.9f), 2L to mapOf("nice" to 0.5f), 4L to mapOf("nice" to 0.7f))
        // 3 is a favorite; 1 and 4 and 2 are scored, nicest first; 5 has no score and is not needed
        assertEquals(listOf(3L, 1L, 4L), ids(pickCovers(tiles, nice)))
    }

    @Test fun covers_noScores_areTheNewest() {
        val tiles = listOf(tile(1, date = 10), tile(2, date = 30), tile(3, date = 20), tile(4, date = 40))
        assertEquals(listOf(4L, 2L, 3L), ids(pickCovers(tiles, emptyMap())))
    }

    @Test fun covers_differentSubjects_beforeTheSameOneAgain() {
        val tiles = (1L..5L).map { tile(it, date = it) }
        val s = scores(
            1L to mapOf("nice" to 0.9f, "mountains" to 0.2f),
            2L to mapOf("nice" to 0.8f, "mountains" to 0.2f), // the same subject as 1: waits
            3L to mapOf("nice" to 0.7f, "selfie" to 0.3f),
            4L to mapOf("nice" to 0.6f), // no subject tag: its own subject
            5L to mapOf("nice" to 0.5f),
        )
        assertEquals(listOf(1L, 3L, 4L), ids(pickCovers(tiles, s)))
    }

    @Test fun covers_aMonthOfOneSubject_fillsInRankOrder() {
        val tiles = (1L..4L).map { tile(it, date = it) }
        val s = tiles.associate { it.id to mapOf("nice" to 1f - it.id / 10f, "mountains" to 0.2f) }
        assertEquals(listOf(1L, 2L, 3L), ids(pickCovers(tiles, s)))
    }

    @Test fun covers_documentsAndMemes_comeLast() {
        val tiles = (1L..4L).map { tile(it, date = it) }
        val s = scores(
            1L to mapOf("nice" to 0.95f, "document" to 0.3f),
            2L to mapOf("nice" to 0.5f, "meme" to 0.3f),
            3L to mapOf("nice" to 0.4f),
            4L to mapOf("nice" to 0.3f, "food" to 0.2f),
        )
        assertEquals(listOf(3L, 4L, 1L), ids(pickCovers(tiles, s))) // nothing else left: the best document fills the third
        assertEquals(listOf(1L), ids(pickCovers(listOf(tiles[0]), s))) // a month of one document still has a cover
    }

    @Test fun covers_notRealPhotos_comeLast_butStillCoverAMonthOfThem() {
        val tiles = listOf(tile(1, date = 40, real = false), tile(2, date = 30), tile(3, date = 20), tile(4, date = 10, real = false))
        assertEquals(listOf(2L, 3L, 1L), ids(pickCovers(tiles, emptyMap())))
        assertEquals(listOf(4L), ids(pickCovers(listOf(tiles[3]), emptyMap())))
    }

    @Test fun screenshotPath_isAnyScreenshotsFolder() {
        assertEquals(listOf(true, true, true, false, false), listOf("DCIM/Screenshots/", "Pictures/Screenshots/", "Pictures/screenshots/Telegram/", "DCIM/Camera/", null).map(::isScreenshotPath))
    }

    @Test fun covers_videos_followThePhotos_evenAFavoriteOne() {
        val tiles = listOf(tile(1, date = 40, video = true, favorite = true), tile(2, date = 30), tile(3, date = 20, real = false), tile(4, date = 10))
        // real photos 2 and 4, then the real video 1, before the screenshot 3
        assertEquals(listOf(2L, 4L, 1L), ids(pickCovers(tiles, emptyMap())))
    }

    @Test fun covers_aLowerTierNeverBeatsARealPhotoOfTheSameSubject() {
        val tiles = listOf(tile(1), tile(2), tile(3), tile(4, real = false), tile(5, video = true))
        val s = scores(
            1L to mapOf("nice" to 0.9f, "mountains" to 0.2f),
            2L to mapOf("nice" to 0.8f, "mountains" to 0.2f),
            3L to mapOf("nice" to 0.7f, "mountains" to 0.2f),
            4L to mapOf("nice" to 0.95f, "selfie" to 0.3f), // a different subject, but a screenshot
        )
        assertEquals(listOf(1L, 2L, 3L), ids(pickCovers(tiles, s)))
    }

    // a unit vector at this angle in 2 dimensions: two of them are twins when the angles are within ~26 degrees (cosine 0.9)
    private fun vec(degrees: Double) = floatArrayOf(Math.cos(Math.toRadians(degrees)).toFloat(), Math.sin(Math.toRadians(degrees)).toFloat())

    @Test fun covers_twins_areSkipped_inTheFillToo() {
        val tiles = (1L..4L).map { tile(it, date = it) }
        val s = tiles.associate { it.id to mapOf("nice" to 1f - it.id / 10f) } // one subject: the variety rule lets only photo 1 in, the fill does the rest
        val v = mapOf(1L to vec(0.0), 2L to vec(10.0), 3L to vec(60.0), 4L to vec(120.0)) // 2 is a twin of 1
        assertEquals(listOf(1L, 3L, 4L), ids(pickCovers(tiles, s, v)))
    }

    @Test fun covers_aMonthOfTwins_hasOneCover() {
        val tiles = (1L..3L).map { tile(it, date = it) }
        val v = mapOf(1L to vec(0.0), 2L to vec(5.0), 3L to vec(8.0))
        assertEquals(1, pickCovers(tiles, emptyMap(), v).size)
    }

    @Test fun covers_aPhotoWithNoVector_isNeverATwin() {
        val tiles = (1L..3L).map { tile(it, date = it) }
        assertEquals(3, pickCovers(tiles, emptyMap(), mapOf(1L to vec(0.0))).size)
    }

    @Test fun covers_aPhotoWithNoSubject_waitsForTheOnesWithOne_butTheBestAndAFavoriteDoNot() {
        val s = scores(1L to mapOf("nice" to 0.9f), 2L to mapOf("nice" to 0.8f), 3L to mapOf("nice" to 0.7f, "city" to 0.1f), 4L to mapOf("nice" to 0.6f, "portrait" to 0.1f))
        val tiles = (1L..4L).map { tile(it) }
        assertEquals(listOf(1L, 3L, 4L), ids(pickCovers(tiles, s))) // 1 is the best, so it stays first
        val s2 = s + (1L to mapOf("nice" to 0.9f, "food" to 0.1f))
        assertEquals(listOf(1L, 2L, 3L), ids(pickCovers(tiles.map { if (it.id <= 2) it.copy(favorite = true) else it }, s2)))
        assertEquals(listOf(1L, 3L, 2L), ids(pickCovers(tiles.take(3), s2))) // no third subject: the photo without one fills
    }

    @Test fun coverPool_isTheBest24_andPoolIdsCoverEveryMonthAndYear() {
        val tiles = (1L..30L).map { tile(it, date = it) }
        assertEquals((30L downTo 7L).toList(), ids(coverPool(tiles, emptyMap()))) // no scores: the newest 24
        val items: List<TimelineItem> = listOf(Header("m1", "x", true)) + tiles.map { it.copy(date = day(2026, 10, 1) + it.id) }
        assertEquals(24, coverPoolIds(items, emptyMap()).size) // one month, one year: the same 24
    }

    @Test fun covers_aMonthWithTwoPhotos_hasTwo() {
        assertEquals(listOf(2L, 1L), ids(pickCovers(listOf(tile(1, date = 10), tile(2, date = 20)), emptyMap())))
    }

    private val items: List<TimelineItem> = listOf(
        Header("m2026-10", "October 2026", true), Header("d1", "Sat, 11 Oct", false), tile(1, day(2026, 10, 11)), tile(2, day(2026, 10, 5)),
        Header("m2026-02", "February 2026", true), Header("d2", "Tue, 3 Feb", false), tile(3, day(2026, 2, 3)),
        Header("m2025-12", "December 2025", true), Header("d3", "Mon, 1 Dec", false), tile(4, day(2025, 12, 1)),
    )

    @Test fun months_oneTilePerMonth_newestFirst() {
        val months = periods(items, emptyMap(), years = false)
        assertEquals(listOf("m2026-10", "m2026-02", "m2025-12"), months.map { it.key })
        assertEquals(listOf(2026, 2026, 2025), months.map { it.year })
        assertEquals(listOf(2, 1, 1), months.map { it.count })
        assertEquals(listOf(listOf(1L, 2L), listOf(3L), listOf(4L)), months.map { ids(it.covers) })
    }

    @Test fun years_oneTilePerYear_coversFromAllItsMonths() {
        val years = periods(items, scores(3L to mapOf("nice" to 0.9f)), years = true)
        assertEquals(listOf("2026", "2025"), years.map { it.name })
        assertEquals(listOf(3, 1), years.map { it.count })
        assertEquals(listOf(3L, 1L, 2L), ids(years[0].covers))
    }

    @Test fun yearHeading_countsTheWordmarkAndEveryNewerHeadingAndMonth() {
        val months = periods(items, emptyMap(), years = false)
        assertEquals(1, yearHeadingIndex(months, 2026)) // wordmark, then the 2026 heading
        assertEquals(1 + 2 + 1, yearHeadingIndex(months, 2025)) // wordmark, 2026 heading and its 2 months, then 2025
    }

    @Test fun monthKeyAt_isTheMonthAtOrAboveTheItem() {
        assertEquals("m2026-10", monthKeyAt(items, 3))
        assertEquals("m2026-02", monthKeyAt(items, 4))
        assertEquals("m2025-12", monthKeyAt(items, 8))
        assertEquals("m2026-10", monthKeyAt(items, -1)) // above the first month: the wordmark is on top
    }

    @Test fun monthItemIndex_countsHeadingsAndMonthsAbove() {
        val months = periods(items, emptyMap(), years = false)
        assertEquals(2, monthItemIndex(months, "m2026-10")) // wordmark, 2026 heading, then the month
        assertEquals(3, monthItemIndex(months, "m2026-02"))
        assertEquals(5, monthItemIndex(months, "m2025-12")) // two 2026 months and both headings above it
    }

    @Test fun monthStops_startAtTheYearHeadingForAYearsFirstMonth() {
        val months = periods(items, emptyMap(), years = false)
        // wordmark 0, 2026 heading 1, October 2, February 3, 2025 heading 4, December 5
        assertEquals(listOf(1 to "October 2026", 3 to "February 2026", 4 to "December 2025"), monthStops(months))
    }

    @Test fun pinch_endsOnTheNextLevelOnlyPastTheThreshold() {
        assertEquals(ZoomLevel.Months, pinchTarget(ZoomLevel.Days, 0.7f, 0f))
        assertEquals(ZoomLevel.Days, pinchTarget(ZoomLevel.Days, 0.9f, 0f))
        assertEquals(ZoomLevel.Months, pinchTarget(ZoomLevel.Days, 0.9f, -2f)) // a quick pinch counts further on
        assertEquals(ZoomLevel.Days, pinchTarget(ZoomLevel.Months, 1.3f, 0f))
        assertEquals(ZoomLevel.Years, pinchTarget(ZoomLevel.Years, 0.4f, 0f)) // no level past the years
        assertEquals(ZoomLevel.Days, pinchTarget(ZoomLevel.Days, 2f, 0f)) // none past the days
    }

    @Test fun pinch_rubberBandsPastTheLastLevel() {
        assertEquals(0.6f, pinchShown(ZoomLevel.Months, 0.6f), 0.001f)
        assertEquals(0.92f, pinchShown(ZoomLevel.Years, 0.6f), 0.001f) // a fifth of the finger's way
        assertEquals(1.1f, pinchShown(ZoomLevel.Days, 1.5f), 0.001f)
    }
}
