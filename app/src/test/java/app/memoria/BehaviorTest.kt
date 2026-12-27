package app.memoria

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onFirst
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.swipe
import app.memoria.data.Album
import app.memoria.data.Category
import app.memoria.data.FaceVec
import app.memoria.data.Header
import app.memoria.data.LibraryData
import app.memoria.data.MergeRow
import app.memoria.data.MoveTarget
import app.memoria.data.PeopleData
import app.memoria.data.Person
import app.memoria.data.PhotoClusterRow
import app.memoria.data.PhotoKind
import app.memoria.data.Place
import app.memoria.data.Tile
import app.memoria.data.Visit
import app.memoria.data.TimelineItem
import app.memoria.data.Trashed
import app.memoria.data.VaultItem
import app.memoria.data.VaultKeys
import app.memoria.data.VaultStore
import app.memoria.data.Videos
import app.memoria.data.clusterStamp
import app.memoria.data.groupClusters
import app.memoria.data.peopleAndPets
import app.memoria.data.vaultKeys
import app.memoria.ml.Models
import app.memoria.ui.albums.AlbumContent
import app.memoria.ui.albums.AlbumsContent
import app.memoria.ui.albums.MoveToAlbumContent
import app.memoria.ui.albums.NewAlbumContent
import app.memoria.ui.albums.VideosContent
import app.memoria.ui.categories.CategoriesContent
import app.memoria.ui.common.Filter
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.common.MenuItem
import app.memoria.ui.common.MonthSliderBox
import app.memoria.ui.common.ThemeMode
import app.memoria.ui.common.Thumb
import app.memoria.ui.library.CoverTile
import app.memoria.ui.library.LibraryContent
import app.memoria.ui.library.LibraryUiState
import app.memoria.ui.library.PeopleRow
import app.memoria.ui.people.ChangeCoverContent
import app.memoria.ui.people.HelpRecognizeContent
import app.memoria.ui.people.MergeContent
import app.memoria.ui.people.NamePersonContent
import app.memoria.ui.people.PeopleContent
import app.memoria.ui.people.PersonDetail
import app.memoria.ui.people.UnmergeContent
import app.memoria.ui.people.WhoIsThisContent
import app.memoria.ui.people.WhoIsThisSheet
import app.memoria.ui.photos.ClusterContent
import app.memoria.data.ClusterView
import app.memoria.ui.photos.Favorites
import app.memoria.ui.photos.FavoritesContent
import app.memoria.ui.photos.PhotoSelection
import app.memoria.ui.photos.PhotosContent
import app.memoria.ui.photos.Pick
import app.memoria.ui.photos.TrashContent
import app.memoria.ui.photos.ZoomLevel
import app.memoria.ui.photos.backToSettled
import app.memoria.ui.photos.pagerFingerDown
import app.memoria.ui.photos.viewerTile
import app.memoria.ui.places.PlaceContent
import app.memoria.ui.places.PlacesContent
import app.memoria.ui.search.Hit
import app.memoria.ui.search.HitKind
import app.memoria.ui.search.SearchContent
import app.memoria.ui.search.SearchData
import app.memoria.ui.settings.DevToolsContent
import app.memoria.ui.settings.LicensesContent
import app.memoria.ui.settings.SettingsContent
import app.memoria.ui.settings.SkipContent
import app.memoria.ui.vault.LockedContent
import app.memoria.ui.vault.LockedScreen
import app.memoria.ui.vault.NoScreenLockDialog
import app.memoria.ui.vault.rememberVaultLock
import app.memoria.ui.viewer.PlayerBar
import app.memoria.ui.viewer.ViewerChrome
import app.memoria.ui.viewer.ViewerPage
import app.memoria.ui.viewer.onScreen
import kotlinx.coroutines.launch
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.pinch
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.ui.vault.VaultLockViewModel

/**
 * Behavior, not layout: a tap runs the right callback, a field updates, a button turns on. The
 * screens are split into stateless `XxxContent(data, callbacks)`, so each test drives one with fakes
 * and asserts what the callbacks did. Bounds stay `LayoutJumpTest`'s job.
 *
 * Runs on the JVM with Robolectric (`make behavior`); cases that need a real device are in `BehaviorDeviceTest`.
 */
@RunWith(AndroidJUnit4::class)
class BehaviorTest {

    @get:Rule val rule = createComposeRule()

    // --- fakes ---------------------------------------------------------------------------------

    private fun face(id: Long, quality: Float = 0.9f) =
        FaceVec(id, id, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), quality, PhotoKind.camera, null)

    private fun hasTestTagStartingWith(prefix: String) = SemanticsMatcher("tag starts with $prefix") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true }

    private fun tile(id: Long) = Tile(id, Uri.parse("content://media/external/images/media/$id"), 0L, null)
    private fun videoTile(id: Long) = Tile(id, Uri.parse("content://media/external/video/media/$id"), 0L, 42_000L)

    private fun person(id: Long, name: String? = null) =
        face(id).let { Person((1L..8L).map { i -> face(id * 100 + i) }, it, id, name) }

    private val timeline: List<TimelineItem> = listOf(
        Header("m1", "October 2026", true),
        Header("d1", "Sat, 11 Oct", false),
    ) + (1L..9L).map { tile(it) }

    private val trashed = (1L..9L).map { Trashed(tile(it), it.toInt()) }

    // --- Photos --------------------------------------------------------------------------------

    @Test fun photos_tapTile_opensIt() {
        var opened: Tile? = null
        var openedList: List<Tile>? = null
        rule.setContent {
            MemoriaTheme { Surface {
                PhotosContent(timeline, selection = PhotoSelection(), onOpen = { list, t -> openedList = list; opened = t })
            } }
        }

        rule.onNodeWithTag("tile-3").performClick()
        assertEquals(3L, opened?.id)
        assertEquals(9, openedList?.size)
    }

    @Test fun photos_viewerSwipedOntoAGroupedPhoto_followsItsGroupTile() {
        // 1, 2 and 3 are one group far down the grid, shown as 2; the viewer swipes from 90 onto the hidden 1
        val items = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (90L downTo 1L).map { tile(it) }
        val grouped = groupClusters(items, (1L..3L).map { PhotoClusterRow(it, 2L, clusterStamp()) })
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, grouped = grouped) } } }
        viewerTile = 90L
        rule.waitForIdle()
        viewerTile = 1L
        rule.waitForIdle()
        rule.onNodeWithTag("tile-2").assertIsDisplayed()
        assertTrue(onScreen(1L)) // the viewer shrinks the photo back into the group tile
        viewerTile = null
    }

    @Test fun photos_aGroupTileOfAMotionPhoto_showsOnlyTheCount() {
        // the count and the motion icon share the top right corner
        val items = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false), tile(3), tile(2).copy(motion = true), tile(1))
        val grouped = groupClusters(items, (1L..3L).map { PhotoClusterRow(it, 2L, clusterStamp()) })
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, grouped = grouped) } } }
        rule.onNodeWithText("3", useUnmergedTree = true).assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Motion photo", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun photos_months_tile_takesNoTapOfItsOwn() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, zoom = ZoomLevel.Months) } } }

        rule.onNodeWithTag("period-m1").assertHasNoClickAction()
    }

    @Test fun photos_months_tapPhoto_opensTheDaysAtThatPhoto() {
        var zoom by mutableStateOf(ZoomLevel.Months)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, zoom = zoom, onZoom = { zoom = it }) } } }

        val cover = rule.onAllNodes(hasTestTagStartingWith("cover-"), useUnmergedTree = true).onLast() // the smallest cell, not the first row's
        val id = cover.fetchSemanticsNode().config[SemanticsProperties.TestTag].removePrefix("cover-")
        cover.performClick()
        rule.waitForIdle()
        assertEquals(ZoomLevel.Days, zoom)
        rule.onNodeWithTag("tile-$id").assertIsDisplayed()
    }

    @Test fun photos_years_tapAPhoto_opensTheYearsMonthsLikeTheTile() {
        var zoom by mutableStateOf(ZoomLevel.Years)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, zoom = zoom, onZoom = { zoom = it }) } } }

        rule.onAllNodes(hasTestTagStartingWith("cover-"), useUnmergedTree = true).onFirst().performClick()
        rule.waitForIdle()
        assertEquals(ZoomLevel.Months, zoom)
    }

    // a tile a month (or a year) for 6 steps, newest first: more than a screen of month tiles, and enough stops for the slider
    private fun monthsOf(yearsApart: Boolean): List<TimelineItem> = (6 downTo 1).flatMap { m ->
        val date = java.time.LocalDate.of(if (yearsApart) 2020 + m else 2026, if (yearsApart) 1 else m, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        listOf(Header("m$m", "month $m", true), Header("d$m", "day $m", false), tile(m * 10L).copy(date = date))
    }

    @Test fun photos_months_scrolling_showsTheMonthSlider() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(monthsOf(false), zoom = ZoomLevel.Months) } } }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("monthRail").assertDoesNotExist()
        rule.onNodeWithTag("monthsGrid").performScrollToIndex(5)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertExists()
    }

    @Test fun photos_years_scrolling_hasNoMonthSlider() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(monthsOf(true), zoom = ZoomLevel.Years) } } }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("yearsGrid").performScrollToIndex(5)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertDoesNotExist()
    }

    @Test fun photos_years_tapYear_zoomsToMonths() {
        var zoom: ZoomLevel? = null
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, zoom = ZoomLevel.Years, onZoom = { zoom = it }) } } }

        rule.onNodeWithTag("period-y1970").performClick()
        assertEquals(ZoomLevel.Months, zoom)
    }

    @Test fun photos_viewButton_pickMonths_zoomsAndKeepsTheMenuOpen() {
        var zoom by mutableStateOf(ZoomLevel.Days)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), zoom = zoom, onZoom = { zoom = it }) } } }

        rule.onNodeWithText("Zoom").assertDoesNotExist()
        rule.onNodeWithContentDescription("View options").performClick()
        rule.onNodeWithText("Zoom").assertIsDisplayed()
        rule.onNodeWithText("Days").assertIsSelected()
        rule.onNodeWithText("Months").performClick()
        rule.waitForIdle()
        assertEquals(ZoomLevel.Months, zoom)
        rule.onNodeWithText("Zoom").assertIsDisplayed()
        // a tap anywhere else closes it
        rule.onRoot().performTouchInput { click(Offset(10f, height - 10f)) }
        rule.waitForIdle()
        rule.onNodeWithText("Zoom").assertDoesNotExist()
    }

    @Test fun photos_viewMenu_pickCurrentLevel_changesNothing() {
        val zooms = mutableListOf<ZoomLevel>()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), zoom = ZoomLevel.Months, onZoom = { zooms += it }) } } }

        rule.onNodeWithContentDescription("View options").performClick()
        rule.onNodeWithText("Months").assertIsSelected()
        rule.onNodeWithText("Months").performClick()
        rule.waitForIdle()
        assertTrue(zooms.isEmpty())
        rule.onNodeWithText("Zoom").assertIsDisplayed()
    }

    /** Days to Years skips a level, and the button is still there for the next pick. The scroll itself is a `LayoutJumpTest` case: Robolectric does not apply the grid's scroll request. */
    @Test fun photos_viewMenu_everyLevel_keepsTheButton() {
        var zoom by mutableStateOf(ZoomLevel.Days)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(monthsOf(false), selection = PhotoSelection(), zoom = zoom, onZoom = { zoom = it }) } } }

        rule.onNodeWithContentDescription("View options").performClick()
        for ((label, level) in listOf("Years" to ZoomLevel.Years, "Months" to ZoomLevel.Months, "Days" to ZoomLevel.Days)) {
            rule.onNodeWithText(label).performClick()
            rule.waitForIdle()
            assertEquals(level, zoom)
            rule.onNodeWithContentDescription("View options").assertIsDisplayed()
        }
    }

    @Test fun photos_viewMenu_highlight_sitsUnderTheCurrentLevel() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), zoom = ZoomLevel.Months) } } }

        rule.onNodeWithContentDescription("View options").performClick()
        rule.waitForIdle()
        assertEquals(
            rule.onNodeWithText("Months").getUnclippedBoundsInRoot().left.value,
            rule.onNodeWithTag("zoomHighlight", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value, 0.5f,
        )
    }

    @Test fun photos_viewMenu_tabPagerMoves_closesItForGood() {
        var away by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), away = away) } } }

        rule.onNodeWithContentDescription("View options").performClick()
        rule.onNodeWithText("Zoom").assertIsDisplayed()
        rule.runOnIdle { away = true }
        rule.waitForIdle()
        rule.onNodeWithText("Zoom").assertDoesNotExist()
        rule.runOnIdle { away = false }
        rule.waitForIdle()
        rule.onNodeWithText("Zoom").assertDoesNotExist()
    }

    @Test fun photos_withoutSelection_hasNoViewButton() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline) } } }

        rule.onNodeWithContentDescription("View options").assertDoesNotExist()
    }

    @Test fun photos_viewMenu_selectMode_closesItForGood() {
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = selection) } } }

        rule.onNodeWithContentDescription("View options").performClick()
        rule.onNodeWithText("Zoom").assertIsDisplayed()
        rule.runOnIdle { selection.start(tile(1)) }
        rule.waitForIdle()
        rule.onNodeWithText("Zoom").assertDoesNotExist()
        rule.runOnIdle { selection.clear() }
        rule.waitForIdle()
        rule.onNodeWithText("Zoom").assertDoesNotExist()
    }

    // fingers closing from 200 px apart to 80, or opening from 80 to 200, around the middle of the node
    private fun TouchInjectionScope.pinchIn() = pinch(Offset(centerX - 100, centerY), Offset(centerX - 40, centerY), Offset(centerX + 100, centerY), Offset(centerX + 40, centerY))
    private fun TouchInjectionScope.pinchOut() = pinch(Offset(centerX - 40, centerY), Offset(centerX - 100, centerY), Offset(centerX + 40, centerY), Offset(centerX + 100, centerY))

    @Test fun photos_pinchIn_zoomsOutOneLevel() {
        val zooms = mutableListOf<ZoomLevel>()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), onZoom = { zooms += it }) } } }

        rule.onNodeWithTag("photosGrid").performTouchInput { pinchIn() }
        assertEquals(listOf(ZoomLevel.Months), zooms)
    }

    @Test fun photos_pinchOut_zoomsInOneLevel() {
        val zooms = mutableListOf<ZoomLevel>()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), zoom = ZoomLevel.Years, onZoom = { zooms += it }) } } }

        rule.onNodeWithTag("yearsGrid").performTouchInput { pinchOut() }
        assertEquals(listOf(ZoomLevel.Months), zooms)
    }

    @Test fun photos_pinchPastTheLastLevel_staysPut() {
        val zooms = mutableListOf<ZoomLevel>()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), zoom = ZoomLevel.Years, onZoom = { zooms += it }) } } }

        rule.onNodeWithTag("yearsGrid").performTouchInput { pinchIn() }
        assertTrue(zooms.isEmpty())
    }

    @Test fun photos_selecting_pinchDoesNotZoom() {
        val zooms = mutableListOf<ZoomLevel>()
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = selection, onZoom = { zooms += it }) } } }

        rule.runOnIdle { selection.start(tile(1)) }
        rule.onNodeWithTag("photosGrid").performTouchInput { pinchIn() }
        assertTrue(zooms.isEmpty())
    }

    /** Two fingers closing while both drift left would slide the tab pager to Library if it saw them. */
    @Test fun photos_pinch_neverMovesTheTabPager() {
        lateinit var pager: PagerState
        rule.setContent {
            MemoriaTheme { Surface {
                pager = rememberPagerState { 2 }
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    if (page == 0) PhotosContent(timeline, selection = PhotoSelection()) else Box(Modifier.fillMaxSize())
                }
            } }
        }

        // both fingers close in while drifting left, and stay down: the page must not follow them
        rule.onNodeWithTag("photosGrid").performTouchInput {
            down(0, Offset(width * 0.6f, centerY))
            down(1, Offset(width * 0.9f, centerY))
            for (step in 1..10) {
                moveTo(0, Offset(width * (0.6f - 0.05f * step), centerY))
                moveTo(1, Offset(width * (0.9f - 0.06f * step), centerY))
            }
        }
        rule.waitForIdle()
        assertEquals(0f, pager.currentPageOffsetFraction, 0.001f)
        rule.onNodeWithTag("photosGrid").performTouchInput { up(0); up(1) }
        rule.waitForIdle()
        assertEquals(0, pager.currentPage)
    }

    /** The first finger slid the page past halfway before the second landed: the pinch must not leave Photos on Library. */
    @Test fun photos_pinch_firstFingerSlidPagerPastHalf_secondFingerBringsItBack() {
        lateinit var pager: PagerState
        rule.setContent {
            MemoriaTheme { Surface {
                pager = rememberPagerState { 2 }
                val scope = rememberCoroutineScope()
                val atTouch = remember { intArrayOf(0) }
                HorizontalPager(pager, Modifier.fillMaxSize().pagerFingerDown(pager, atTouch)) { page ->
                    if (page == 0) PhotosContent(timeline, selection = PhotoSelection(), onPinchStart = { scope.launch { pager.backToSettled(atTouch[0]) } }) else Box(Modifier.fillMaxSize())
                }
            } }
        }
        val grid = rule.onNodeWithTag("photosGrid")

        grid.performTouchInput {
            down(0, Offset(width * 0.9f, centerY))
            for (step in 1..6) moveTo(0, Offset(width * (0.9f - 0.1f * step), centerY)) // 60% of the width, alone
        }
        rule.runOnIdle { assertEquals("the pager follows one finger", 1, pager.currentPage) }
        grid.performTouchInput { down(1, Offset(width * 0.95f, centerY)) }
        rule.waitForIdle()
        assertEquals(0, pager.currentPage)
        assertEquals(0f, pager.currentPageOffsetFraction, 0.001f)
    }

    /** A swipe from Library to Photos is still settling when the pinch lands: the pager must end on Photos, not go back. */
    @Test fun photos_pinch_duringSwipeFromLibrary_staysOnPhotos() {
        lateinit var pager: PagerState
        rule.setContent {
            MemoriaTheme { Surface {
                pager = rememberPagerState(initialPage = 1) { 2 }
                val scope = rememberCoroutineScope()
                val atTouch = remember { intArrayOf(0) }
                HorizontalPager(pager, Modifier.fillMaxSize().pagerFingerDown(pager, atTouch)) { page ->
                    if (page == 0) PhotosContent(timeline, selection = PhotoSelection(), onPinchStart = { scope.launch { pager.backToSettled(atTouch[0]) } }, canPinch = { atTouch[0] == 0 }) else Box(Modifier.fillMaxSize())
                }
            } }
        }

        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput {
            down(0, Offset(width * 0.2f, centerY))
            for (step in 1..3) moveTo(0, Offset(width * (0.2f + 0.1f * step), centerY)) // a quick flick: 30% of the width, the fling does the rest
            up(0)
        }
        rule.mainClock.advanceTimeByFrame()
        rule.runOnIdle { assertEquals("the swipe is still settling on Library", 1, pager.settledPage) }

        rule.onNodeWithTag("photosGrid").performTouchInput {
            down(0, Offset(centerX - 40, centerY)); down(1, Offset(centerX + 40, centerY))
            for (step in 1..5) { moveTo(0, Offset(centerX - 40 - 12f * step, centerY)); moveTo(1, Offset(centerX + 40 + 12f * step, centerY)) }
            up(0); up(1)
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(0, pager.currentPage)
        assertEquals(0f, pager.currentPageOffsetFraction, 0.001f)
    }

    /** A swipe from Photos to Library is still settling when a pinch lands on the part of Photos left in view: the grid must not zoom. */
    @Test fun photos_pinch_duringSwipeToLibrary_doesNotZoomTheGrid() {
        lateinit var pager: PagerState
        val zooms = mutableListOf<ZoomLevel>()
        rule.setContent {
            MemoriaTheme { Surface {
                pager = rememberPagerState { 2 }
                val scope = rememberCoroutineScope()
                val atTouch = remember { intArrayOf(0) }
                HorizontalPager(pager, Modifier.fillMaxSize().pagerFingerDown(pager, atTouch)) { page ->
                    if (page == 0) PhotosContent(
                        timeline, selection = PhotoSelection(), onZoom = { zooms += it },
                        onPinchStart = { scope.launch { pager.backToSettled(atTouch[0]) } }, canPinch = { atTouch[0] == 0 },
                    ) else Box(Modifier.fillMaxSize())
                }
            } }
        }

        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput {
            down(0, Offset(width * 0.8f, centerY))
            for (step in 1..3) moveTo(0, Offset(width * (0.8f - 0.1f * step), centerY)) // a quick flick: 30% of the width, the fling does the rest
            up(0)
        }
        rule.mainClock.advanceTimeByFrame()
        rule.runOnIdle {
            assertEquals("the swipe has not settled yet", 0, pager.settledPage)
            assertEquals("the swipe heads for Library", 1, pager.targetPage)
        }

        rule.onRoot().performTouchInput { // Photos has slid 30% left, so its left 70% of the screen is still in view
            // quick, or the swipe settles on Library mid-pinch and Photos leaves the screen
            down(0, Offset(width * 0.1f, centerY)); down(1, Offset(width * 0.3f, centerY))
            moveTo(0, Offset(width * 0.19f, centerY), 1); moveTo(1, Offset(width * 0.21f, centerY), 1)
            up(0); up(1)
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertTrue("the pinch must leave the grid alone: $zooms", zooms.isEmpty())
    }

    /** Spread the fingers, then slide both down: the grid stays where the spread left it, it does not slide up. */
    @Test fun photos_pinch_centroidMoves_gridDoesNotShift() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), zoom = ZoomLevel.Months) } } }
        val top = { rule.onNodeWithTag("period-m1").fetchSemanticsNode().boundsInRoot.top }

        rule.onNodeWithTag("monthsGrid").performTouchInput {
            down(0, Offset(centerX - 40, 600f))
            down(1, Offset(centerX + 40, 600f))
            for (step in 1..5) { moveTo(0, Offset(centerX - 40 - 12f * step, 600f)); moveTo(1, Offset(centerX + 40 + 12f * step, 600f)) }
        }
        val spread = top()
        rule.onNodeWithTag("monthsGrid").performTouchInput {
            for (step in 1..5) { moveTo(0, Offset(centerX - 100, 600f + 40f * step)); moveTo(1, Offset(centerX + 100, 600f + 40f * step)) }
        }
        assertEquals(spread, top(), 1f)
        rule.onNodeWithTag("monthsGrid").performTouchInput { up(0); up(1) }
    }

    /** After one finger of a pinch lifts, the other one keeps its touch: it must not slide the tab pager. */
    @Test fun photos_pinch_oneFingerLifts_theOtherDoesNotSlideTheTabPager() {
        lateinit var pager: PagerState
        rule.setContent {
            MemoriaTheme { Surface {
                pager = rememberPagerState { 2 }
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    if (page == 0) PhotosContent(timeline, selection = PhotoSelection()) else Box(Modifier.fillMaxSize())
                }
            } }
        }
        val grid = rule.onNodeWithTag("photosGrid")

        grid.performTouchInput {
            down(0, Offset(centerX - 40, centerY)); down(1, Offset(centerX + 40, centerY))
            for (step in 1..5) { moveTo(0, Offset(centerX - 40 - 12f * step, centerY)); moveTo(1, Offset(centerX + 40 + 12f * step, centerY)) }
            up(0)
            for (step in 1..8) moveTo(1, Offset(width * (0.7f - 0.05f * step), centerY)) // the left-over finger slides left
        }
        rule.runOnIdle { assertEquals(0f, pager.currentPageOffsetFraction, 0.001f) }
        grid.performTouchInput { up(1) }
    }

    /** The same left-over finger, sliding down, must not scroll the grid it zoomed. */
    @Test fun photos_pinch_oneFingerLifts_theOtherDoesNotScrollTheGrid() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = PhotoSelection(), zoom = ZoomLevel.Months) } } }
        val top = { rule.onNodeWithTag("period-m1").fetchSemanticsNode().boundsInRoot.top }
        val before = top()

        rule.onNodeWithTag("monthsGrid").performTouchInput {
            down(0, Offset(centerX - 40, 600f)); down(1, Offset(centerX + 40, 600f))
            for (step in 1..5) { moveTo(0, Offset(centerX - 40 - 12f * step, 600f)); moveTo(1, Offset(centerX + 40 + 12f * step, 600f)) }
            up(0)
            for (step in 1..8) moveTo(1, Offset(centerX + 100, 600f + 60f * step)) // the left-over finger slides down
        }
        rule.waitForIdle()
        rule.onNodeWithTag("monthsGrid").performTouchInput { up(1) }
        rule.waitForIdle()
        assertEquals(before, top(), 1f)
    }

    @Test fun photos_longPress_startsSelection() {
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = selection) } } }

        rule.onNodeWithTag("tile-3").performTouchInput { longClick() }
        assertTrue(selection.active)
        assertEquals(setOf(3L), selection.ids)
    }

    // photos 3, 4 and 5 are one cluster: the grid shows tile 3 for all three
    private val everyPhoto: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..6L).map { tile(it) }
    private val withCluster: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) +
        listOf(tile(1), tile(2), tile(3).copy(stack = listOf(tile(3), tile(4), tile(5))), tile(6))

    @Test fun photos_clusterTile_tapOpensTheCluster_aPlainTileTheViewer() {
        var openedList: List<Tile>? = null
        var cluster: Tile? = null
        rule.setContent { MemoriaTheme { Surface { PhotosContent(everyPhoto, grouped = withCluster, selection = PhotoSelection(), onOpen = { l, _ -> openedList = l }, onOpenCluster = { cluster = it }) } } }

        rule.onNodeWithTag("tile-4").assertDoesNotExist() // a cluster's other photos are not in the grid
        rule.onNodeWithTag("tile-3").performClick()
        assertEquals(3L, cluster?.id)
        assertEquals(null, openedList)
        rule.onNodeWithTag("tile-2").performClick() // a plain photo: the viewer swipes through every photo
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), openedList?.map { it.id })
    }

    @Test fun photos_clusterTile_longPressPicksAllItsPhotos_andATapTogglesThemAll() {
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(everyPhoto, grouped = withCluster, selection = selection) } } }

        rule.onNodeWithTag("tile-3").performTouchInput { longClick() }
        assertEquals(setOf(3L, 4L, 5L), selection.ids)
        rule.onNodeWithTag("tile-1").performClick()
        assertEquals(setOf(1L, 3L, 4L, 5L), selection.ids)
        rule.onNodeWithTag("tile-3").performClick()
        assertEquals(setOf(1L), selection.ids)
        rule.onNodeWithTag("tile-3").performClick()
        assertEquals(setOf(1L, 3L, 4L, 5L), selection.ids)
    }

    @Test fun photos_groupSimilarSwitch_isInTheViewMenu_andCallsBack() {
        var on by mutableStateOf(true)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(everyPhoto, selection = PhotoSelection(), groupSimilar = on, onGroupSimilar = { on = it }) } } }

        rule.onNodeWithText("Group similar photos").assertDoesNotExist()
        rule.onNodeWithContentDescription("View options").performClick()
        rule.onNodeWithText("Group similar photos").performClick()
        rule.waitForIdle()
        assertEquals(false, on)
        rule.onNodeWithText("Zoom").assertIsDisplayed() // the menu stays open
    }

    @Test fun photos_layoutPick_isInTheViewMenu_andSwapsDayHeadingsForOpeners() {
        var immersive by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(everyPhoto, selection = PhotoSelection(), immersive = immersive, onImmersive = { immersive = it }) } } }

        rule.onNodeWithText("Sat, 11 Oct").assertExists()
        rule.onNodeWithContentDescription("View options").performClick()
        rule.onNodeWithText("Classic").assertIsSelected()
        rule.onNodeWithText("Immersive").performClick()
        rule.waitForIdle()
        assertEquals(true, immersive)
        rule.onNodeWithText("Sat, 11 Oct").assertDoesNotExist()
        rule.onNodeWithTag("monthOpener").assertExists()
        rule.onNodeWithText("Classic").performClick()
        rule.waitForIdle()
        assertEquals(false, immersive)
        rule.onNodeWithText("Zoom").assertIsDisplayed() // the menu stays open
    }

    @Test fun photos_immersiveOpenerTap_scrollsToItsPhoto_opensNothing() {
        // tile 5 is the only favorite, so it is the month's first cover; 60 tiles, so the grid can scroll that far
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true)) + (1L..60L).map { if (it == 5L) tile(it).copy(favorite = true) else tile(it) }
        var opened: Tile? = null
        lateinit var grid: LazyGridState
        rule.setContent {
            grid = rememberLazyGridState()
            MemoriaTheme { Surface { PhotosContent(items, grid = grid, immersive = true, onOpen = { _, t -> opened = t }, onOpenCluster = { opened = it }) } }
        }

        rule.onNodeWithTag("monthOpener").performClick()
        rule.waitForIdle()
        assertEquals(null, opened)
        // the photo's row lands mid-screen: its center within a quarter tile of the middle under the grid's top
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val photo = rule.onNodeWithTag("tile-5").getUnclippedBoundsInRoot()
        val gridTop = rule.onNodeWithTag("photosGrid").getUnclippedBoundsInRoot().top
        assertEquals(((root.bottom + gridTop) / 2).value, ((photo.top + photo.bottom) / 2).value, (photo.bottom - photo.top).value / 4)
    }

    @Test fun photos_tapInSelectMode_togglesTheTile() {
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = selection) } } }

        rule.runOnIdle { selection.start(tile(1)) }
        rule.onNodeWithTag("tile-2").performClick()
        assertEquals(setOf(1L, 2L), selection.ids)
        rule.onNodeWithTag("tile-2").performClick()
        assertEquals(setOf(1L), selection.ids)
    }

    /** The timeline can still be scrolled in select mode: a plain drag is the grid's, not the selection's. */
    @Test fun photos_selecting_plainDrag_scrollsTheGrid() {
        val grid = LazyGridState()
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(longTimeline, grid = grid, selection = selection) } } }

        rule.runOnIdle { selection.start(tile(1)) }
        rule.onNodeWithTag("photosGrid").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue("scrolled down while selecting", rule.runOnIdle { grid.firstVisibleItemIndex } > 0)
        assertEquals(setOf(1L), selection.ids) // the drag passed tiles and picked none
    }

    /** Drag-select is a long press then a drag: the gesture that starts on a tile keeps adding the tiles it passes. */
    @Test fun photos_selecting_longPressDrag_picksTheTilesItPasses() {
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(timeline, selection = selection) } } }

        rule.onNodeWithTag("tile-2").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, height.toFloat()), 100) // one tile down: the tile under the finger in the next row
            up()
        }
        assertEquals(setOf(2L, 5L), selection.ids)
    }

    private val longTimeline: List<TimelineItem> = listOf(
        Header("m1", "October 2026", true),
        Header("d1", "Sat, 11 Oct", false),
    ) + (1L..80L).map { tile(it) }

    @Test fun photos_scrollDown_hidesTheTopBar_scrollUpAwayFromTop_keepsItHidden() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(longTimeline, selection = PhotoSelection()) } } }

        rule.onNodeWithContentDescription("Search").assertIsDisplayed()
        rule.onNodeWithTag("photosGrid").performTouchInput { swipeUp() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Search").assertIsNotDisplayed()
        rule.onNodeWithTag("photosGrid").performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.5f) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Search").assertIsNotDisplayed()
    }

    @Test fun photos_dragBackUpToTheTop_bringsTheTopBarBack() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(longTimeline, selection = PhotoSelection()) } } }

        rule.onNodeWithTag("photosGrid").performTouchInput { swipeUp() }
        rule.waitForIdle()
        repeat(4) { rule.onNodeWithTag("photosGrid").performTouchInput { swipeDown() } }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Search").assertIsDisplayed()
    }

    @Test fun photos_backAtTheTop_showsTheTopBarAgain() {
        rule.setContent { MemoriaTheme { Surface { PhotosContent(longTimeline, selection = PhotoSelection()) } } }

        rule.onNodeWithTag("photosGrid").performTouchInput { swipeUp() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Search").assertIsNotDisplayed()
        rule.onNodeWithTag("photosGrid").performScrollToIndex(0)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Search").assertIsDisplayed()
    }

    /** Back on the tab (App keeps the grid and the saved state): no replay of an old tab tap, and the bar that scrolled away stays away. */
    @Test fun photos_comingBack_keepsScrollAndHiddenBar() {
        val grid = LazyGridState()
        var shown by mutableStateOf(true)
        rule.setContent {
            val tabs = rememberSaveableStateHolder()
            MemoriaTheme { Surface {
                if (shown) tabs.SaveableStateProvider("photos") { PhotosContent(longTimeline, grid = grid, selection = PhotoSelection(), scrollToTop = 1) }
            } }
        }

        rule.onNodeWithTag("photosGrid").performTouchInput { swipeUp() }
        rule.waitForIdle()
        val before = rule.runOnIdle { grid.firstVisibleItemIndex }
        assertTrue("scrolled down", before > 0)
        rule.runOnIdle { shown = false }
        rule.runOnIdle { shown = true }
        rule.waitForIdle()
        assertEquals(before, rule.runOnIdle { grid.firstVisibleItemIndex })
        rule.onNodeWithContentDescription("Search").assertIsNotDisplayed()
    }

    @Test fun photos_topBarHidden_tapOnSelectBar_doesNotReachTheTilesUnderIt() {
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(longTimeline, selection = selection) } } }

        rule.onNodeWithTag("photosGrid").performTouchInput { swipeUp() }
        rule.waitForIdle()
        rule.runOnIdle { selection.start(tile(1)) }
        rule.waitForIdle()
        rule.onNodeWithText("1 selected").performClick()
        assertEquals(setOf(1L), selection.ids)
    }

    // No access (mockup "Photos, no access yet"): the button asks again, or opens settings once Android stops asking
    @Test fun photos_noAccess_buttonFires() {
        var blocked by mutableStateOf(false)
        var asks = 0
        rule.setContent { MemoriaTheme { Surface { PhotosContent(null, granted = false, blocked = blocked, onAsk = { asks++ }) } } }

        rule.onNodeWithText("Allow access to your photos").assertIsDisplayed()
        rule.onNodeWithText("Allow access").performClick()
        rule.runOnIdle { blocked = true }
        rule.onNodeWithText("Open settings").performClick()
        assertEquals(2, asks)
    }

    @Test fun favorites_noAccess_buttonFires() {
        var asks = 0
        rule.setContent { MemoriaTheme { Surface { FavoritesContent(null, granted = false, blocked = true, onAsk = { asks++ }) } } }

        rule.onNodeWithText("Open settings").performClick()
        assertEquals(1, asks)
    }

    // --- Favorites -----------------------------------------------------------------------------

    @Test fun favorites_tapTile_opensIt() {
        var opened: Tile? = null
        var openedList: List<Tile>? = null
        val tiles = (1L..4L).map { tile(it) }
        rule.setContent {
            MemoriaTheme { Surface {
                FavoritesContent(Favorites(linkedMapOf("October 2026" to tiles), tiles), onOpen = { list, t -> openedList = list; opened = t })
            } }
        }

        rule.onNodeWithTag("tile-3").performClick()
        assertEquals(3L, opened?.id)
        assertEquals(4, openedList?.size)
    }

    // --- Trash ---------------------------------------------------------------------------------

    @Test fun trash_longPress_picksTheRow() {
        var toggled = -1L
        rule.setContent { MemoriaTheme { Surface { TrashContent(trashed, onToggle = { toggled = it }) } } }

        rule.onNodeWithText("3 days").performTouchInput { longClick() }
        assertEquals(3L, toggled)
    }

    @Test fun trash_selectAll_fires() {
        var all = false
        rule.setContent {
            MemoriaTheme { Surface {
                TrashContent(trashed, selected = setOf(2L), onSelectAll = { all = true })
            } }
        }

        rule.onNodeWithText("Select all").performClick()
        assertTrue(all)
    }

    @Test fun trash_empty_fires() {
        var emptied = false
        rule.setContent { MemoriaTheme { Surface { TrashContent(trashed, onEmpty = { emptied = true }) } } }

        rule.onNodeWithText("Empty trash").performClick()
        assertTrue(emptied)
    }

    @Test fun trash_tap_opensTheItem() {
        var opened: Trashed? = null
        rule.setContent { MemoriaTheme { Surface { TrashContent(trashed, onOpen = { opened = it }) } } }

        rule.onNodeWithText("3 days").performClick()
        assertEquals(3L, opened?.tile?.id)
    }

    @Test fun trash_tapWhileSelecting_onlySelects() {
        var opened: Trashed? = null
        var toggled = -1L
        rule.setContent {
            MemoriaTheme { Surface { TrashContent(trashed, selected = setOf(1L), onOpen = { opened = it }, onToggle = { toggled = it }) } }
        }

        rule.onNodeWithText("3 days").performClick()
        assertEquals(3L, toggled)
        assertNull(opened)
    }

    // --- Locked folder -------------------------------------------------------------------------

    private val vaultItems = listOf(
        VaultItem(1, "IMG_1.jpg", "image/jpeg", 1_700_000_000_000, 1_700_000_000_000, 3_000_000, 4000, 3000, null, "DCIM/Camera/"),
        VaultItem(2, "VID_1.mp4", "video/mp4", 1_700_000_100_000, 1_700_000_100_000, 9_000_000, 1920, 1080, 42_000, "DCIM/Camera/"),
        VaultItem(3, "IMG_3.jpg", "image/jpeg", 1_700_000_200_000, 1_700_000_200_000, 1_500_000, 1080, 1080, null, "Pictures/Memoria/"),
    )

    @Test fun locked_empty_showsTheHint() {
        rule.setContent { MemoriaTheme { Surface { LockedContent(emptyList()) } } }

        rule.onNodeWithText("Nothing locked yet").assertIsDisplayed()
    }

    @Test fun locked_longPress_selects() {
        var toggled = 0L
        rule.setContent { MemoriaTheme { Surface { LockedContent(vaultItems, onToggle = { toggled = it }) } } }

        rule.onNodeWithTag("vault-2").performTouchInput { longClick() }
        assertEquals(-2L, toggled)
    }

    @Test fun locked_tap_opensTheItem() {
        var opened: VaultItem? = null
        rule.setContent { MemoriaTheme { Surface { LockedContent(vaultItems, onOpen = { opened = it }) } } }

        rule.onNodeWithTag("vault-3").performClick()
        assertEquals(3L, opened?.n)
    }

    @Test fun locked_selectAll_fires() {
        var all = false
        rule.setContent { MemoriaTheme { Surface { LockedContent(vaultItems, selected = setOf(-1L), onSelectAll = { all = true }) } } }

        rule.onNodeWithText("Select all").performClick()
        assertTrue(all)
    }

    @Test fun locked_delete_asksBeforeItDeletes() {
        var deleted = false
        rule.setContent { MemoriaTheme { Surface { LockedContent(vaultItems, selected = setOf(-1L), onDelete = { deleted = true }) } } }

        rule.onNodeWithText("Delete").performClick()
        rule.onNodeWithText("Delete these photos?").assertIsDisplayed()
        assertFalse(deleted)
        rule.onAllNodesWithText("Delete").onLast().performClick()
        assertTrue(deleted)
    }

    // Moving out shows the files to the gallery and other apps again, so it asks first (mockup "Move out, every time")
    @Test fun locked_moveOut_asksFirst() {
        var moved = false
        rule.setContent { MemoriaTheme { Surface { LockedContent(vaultItems, selected = setOf(-1L), onMoveOut = { moved = true }) } } }

        rule.onNodeWithText("Move out").performClick()
        rule.onNodeWithText("Move 1 photo out?").assertIsDisplayed()
        assertFalse(moved)
        rule.onAllNodesWithText("Move out").onLast().performClick()
        assertTrue(moved)
    }

    // Share asks nothing: the share sheet is the next step (mockup "Locked folder, selecting")
    @Test fun locked_share_asksNothing() {
        var shared = false
        rule.setContent { MemoriaTheme { Surface { LockedContent(vaultItems, selected = setOf(-1L), onShare = { shared = true }) } } }

        rule.onNodeWithText("Share").performClick()
        assertTrue(shared)
    }

    // No screen lock: the phone's sheet cannot show, so the folder says why (mockup "Locked folder, no screen lock")
    @Test fun locked_noLock_opensSettings() {
        var settings = false
        rule.setContent { MemoriaTheme { Surface { LockedContent(emptyList(), ready = false, noLock = true, onOpenSettings = { settings = true }) } } }

        rule.onNodeWithText("Set a screen lock first").assertIsDisplayed()
        rule.onNodeWithText("Open settings").performClick()
        assertTrue(settings)
    }

    // Lock with no screen lock stops here instead of doing nothing (mockup "Lock, no screen lock")
    @Test fun lock_noScreenLock_offersSettings() {
        var settings = false
        var cancelled = false
        rule.setContent { MemoriaTheme { Surface { NoScreenLockDialog(onCancel = { cancelled = true }, onSettings = { settings = true }) } } }

        rule.onNodeWithText("Set a screen lock first").assertIsDisplayed()
        rule.onNodeWithText("Open settings").performClick()
        assertTrue(settings)
        assertFalse(cancelled)
    }

    // The key is gone: the folder says so and closes on Close, instead of closing on nothing (mockup "Locked folder, key lost")
    @Test fun locked_keyLost_saysWhyAndCloses() {
        var closed = false
        rule.setContent { MemoriaTheme { Surface { LockedContent(emptyList(), ready = false, keyLost = true, onBack = { closed = true }) } } }

        rule.onNodeWithText("The locked folder can't open").assertIsDisplayed()
        rule.onNodeWithText("Close").performClick()
        assertTrue(closed)
    }

    @Test fun locked_info_saysWhatClearingDataDoes() {
        rule.setContent { MemoriaTheme { Surface { LockedContent(vaultItems) } } }

        rule.onNodeWithContentDescription("About the locked folder").performClick()
        rule.onNodeWithText("Clearing Memoria's data or uninstalling it deletes them.").assertIsDisplayed()
    }

    // Every lock stops to say what locking means (mockup "Lock"), not only the first; Cancel locks nothing
    @Test fun lock_asksEveryTime() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("vault", 0).edit().putBoolean("introSeen", true).commit()
        val photo = Tile(1, Uri.parse("content://media/external/images/media/1"), 0L, null)
        rule.setContent {
            MemoriaTheme { Surface {
                val lock = rememberVaultLock()
                androidx.compose.material3.TextButton({ lock(listOf(photo)) }) { Text("Lock it") }
            } }
        }

        rule.onNodeWithText("Lock it").performClick()
        rule.onNodeWithText("Lock 1 photo?").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Lock 1 photo?").assertDoesNotExist()

        rule.onNodeWithText("Lock it").performClick()
        rule.onNodeWithText("Lock").performClick()
        rule.onNodeWithText("Lock 1 photo?").assertDoesNotExist()

        rule.onNodeWithText("Lock it").performClick()
        rule.onNodeWithText("Lock 1 photo?").assertIsDisplayed()
    }

    // Android ended the app while it asked: nothing left to finish, but the keys must not stay
    @Test fun lock_answeredWithNothingPending_dropsTheKeys() {
        vaultKeys = VaultKeys(VaultKeys.random())
        VaultLockViewModel(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as android.app.Application).answered(false)
        assertNull(vaultKeys)
    }

    // Back to an open folder after the app was away: blank until the list is read, never "Nothing locked yet" first
    @Test fun locked_comingBack_waitsForTheList() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        VaultStore.dir(context).run { deleteRecursively(); mkdirs() }
        val keys = VaultKeys(VaultKeys.random())
        val app = object : androidx.lifecycle.LifecycleOwner {
            override val lifecycle = androidx.lifecycle.LifecycleRegistry.createUnsafe(this)
        }
        app.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        vaultKeys = keys
        try {
            rule.setContent {
                MemoriaTheme { androidx.compose.runtime.CompositionLocalProvider(androidx.lifecycle.compose.LocalLifecycleOwner provides app) {
                    LockedScreen(onBack = {})
                } }
            }
            rule.waitUntil(5_000) { rule.onAllNodesWithText("Nothing locked yet").fetchSemanticsNodes().isNotEmpty() }
            rule.runOnIdle { app.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.CREATED }
            rule.onNodeWithText("Nothing locked yet").assertDoesNotExist()

            rule.mainClock.autoAdvance = false
            vaultKeys = keys // the phone's sheet said yes
            rule.runOnUiThread { app.lifecycle.currentState = androidx.lifecycle.Lifecycle.State.RESUMED }
            rule.mainClock.advanceTimeByFrame()
            rule.onNodeWithText("Nothing locked yet").assertDoesNotExist()
        } finally {
            rule.mainClock.autoAdvance = true
            VaultStore.dir(context).deleteRecursively()
            vaultKeys = null
        }
    }

    // --- Sheets --------------------------------------------------------------------------------

    @Test fun namePerson_typing_enablesSaveAndSaves() {
        var text by mutableStateOf("")
        var saved: String? = null
        val p = person(1)
        rule.setContent {
            MemoriaTheme { Surface { NamePersonContent(p, text, { text = it }, {}, { saved = it }) } }
        }

        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Dana")
        rule.onNodeWithText("Save").assertIsEnabled()
        rule.onNodeWithText("Save").performClick()
        assertEquals("Dana", saved)
    }

    @Test fun namePerson_clearingName_savesEmpty() {
        var text by mutableStateOf("Dana")
        var saved: String? = null
        rule.setContent {
            MemoriaTheme { Surface { NamePersonContent(person(1, "Dana"), text, { text = it }, {}, { saved = it }) } }
        }

        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNodeWithText("Save").assertIsEnabled()
        rule.onNodeWithText("Save").performClick()
        assertEquals("", saved)
    }

    @Test fun namePerson_name_stopsAt40() {
        var text by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { NamePersonContent(person(1), text, { text = it }, {}, {}) } } }

        rule.onNode(hasSetTextAction()).performTextInput("a".repeat(40))
        rule.onNode(hasSetTextAction()).performTextInput("b")
        assertEquals("a".repeat(40), text)
    }

    @Test fun whoIsThis_pickNamed_picksThatPerson() {
        var picked: Person? = null
        val people = listOf(person(1, "Dana"), person(2, "Arman"))
        rule.setContent {
            MemoriaTheme { Surface {
                WhoIsThisContent(face(9), null, people, "", {}, { picked = it }, null, {})
            } }
        }

        rule.onNodeWithText("Arman").performClick()
        assertEquals(2L, picked?.id)
    }

    @Test fun whoIsThis_newPerson_needsATypedName() {
        var text by mutableStateOf("")
        var created: String? = null
        rule.setContent {
            MemoriaTheme { Surface {
                WhoIsThisContent(face(9), null, listOf(person(1, "Dana")), text, { text = it }, {}, null, { created = it })
            } }
        }

        rule.onNodeWithText("New person").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Bota")
        rule.onNodeWithText("Nothing for \"Bota\"").assertIsDisplayed()
        rule.onNodeWithText("New person").assertIsEnabled().performClick()
        assertEquals("Bota", created)
    }

    /** With many people the row was under all of them, off the screen. */
    @Test fun whoIsThis_manyPeople_newPersonShowsWithoutAScroll() {
        rule.setContent {
            MemoriaTheme { Surface { WhoIsThisContent(face(9), null, (1L..30L).map { person(it, "Name $it") }, "Bota", {}, {}, null, {}) } }
        }
        rule.onNodeWithText("New person").assertIsDisplayed()
    }

    /** A fast scroll into the end threw the sheet past its top, and a swipe before it was back closed it. */
    @Test fun whoIsThis_fastScrollsAtTheEnd_keepTheSheetOpen() {
        var closed = false
        rule.setContent {
            MemoriaTheme { WhoIsThisSheet(face(9), null, (1L..14L).map { person(it, "Name $it") }, { closed = true }, {}, {}) {} }
        }
        repeat(4) { rule.onNode(hasScrollAction()).performTouchInput { swipeUp() }; rule.waitForIdle() }
        rule.onNodeWithText("Remove tag").assertIsDisplayed()

        rule.mainClock.autoAdvance = false
        repeat(6) {
            if (!closed) rule.onNode(hasScrollAction()).performTouchInput { swipe(center, center - Offset(0f, 300f), 32) }
            rule.mainClock.advanceTimeBy(32) // the sheet is still past its top
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertFalse(closed)
    }

    /** The opening spring ends a little past the top too: one swipe before it was still closed the sheet. */
    @Test fun whoIsThis_fastScrollWhileItOpens_keepsTheSheetOpen() {
        var open by mutableStateOf(false)
        val closed = mutableListOf<Long>()
        rule.setContent {
            MemoriaTheme { if (open) WhoIsThisSheet(face(9), null, (1L..14L).map { person(it, "Name $it") }, { open = false }, {}, {}) {} }
        }
        for (wait in 100L..900L step 50) {
            rule.mainClock.autoAdvance = false
            rule.runOnUiThread { open = true }
            rule.mainClock.advanceTimeUntil { rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(wait)
            rule.onNode(hasScrollAction()).performTouchInput { swipe(center, center - Offset(0f, 300f), 60) }
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
            if (!open) closed += wait
            rule.runOnIdle { open = false }
            rule.waitForIdle()
        }
        assertEquals(emptyList<Long>(), closed)
    }

    @Test fun whoIsThis_pet_listsPetsOnly_andMakesANewPet() {
        var text by mutableStateOf("")
        var created: String? = null
        val pet = { id: Long, name: String -> FaceVec(id, id, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), 0.9f, PhotoKind.camera, null, pet = true).let { Person(listOf(it), it, id, name) } }
        rule.setContent {
            MemoriaTheme { Surface {
                WhoIsThisContent(pet(9, "Murka").main, null, listOf(person(1, "Dana"), pet(2, "Barsik")), text, { text = it }, {}, null, { created = it })
            } }
        }

        rule.onNodeWithText("Barsik").assertIsDisplayed()
        rule.onNodeWithText("Dana").assertDoesNotExist()
        rule.onNode(hasSetTextAction()).performTextInput("Rex")
        rule.onNodeWithText("New pet").assertIsEnabled().performClick()
        assertEquals("Rex", created)
    }

    @Test fun whoIsThis_name_stopsAt40() {
        var text by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { WhoIsThisContent(face(9), null, emptyList(), text, { text = it }, {}, null, {}) } } }

        rule.onNode(hasSetTextAction()).performTextInput("a".repeat(40))
        rule.onNode(hasSetTextAction()).performTextInput("b")
        assertEquals("a".repeat(40), text)
    }

    @Test fun helpRecognize_buttonsFireForTheFaceShown() {
        val fired = mutableListOf<String>()
        rule.setContent {
            MemoriaTheme { Surface {
                HelpRecognizeContent(
                    face(9, quality = 0.3f) to person(1, "Dana"), at = 2, total = 5, skipped = 0, onBack = {}, onSkip = { fired += "skip" },
                    onNo = { f, p -> fired += "no ${f.id} ${p.id}" }, onYes = { f, p -> fired += "yes ${f.id} ${p.id}" },
                    onSomeoneElse = { fired += "else" }, onNotFace = { fired += "not a face ${it.id}" },
                )
            } }
        }

        rule.onNodeWithText("3 of 5").assertIsDisplayed()
        rule.onNodeWithText("Yes").performClick()
        rule.onNodeWithText("No").performClick()
        rule.onNodeWithText("Skip").performClick()
        rule.onNodeWithText("Someone else").performClick()
        rule.onNodeWithText("Not a face").performClick()
        assertEquals(listOf("yes 9 1", "no 9 1", "skip", "else", "not a face 9"), fired)
    }

    @Test fun helpRecognize_allDone_countsSkippedFaces() {
        rule.setContent { MemoriaTheme { Surface { HelpRecognizeContent(null, 5, 5, 2, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}) } } }

        rule.onNodeWithText("All done").assertIsDisplayed()
        rule.onNodeWithText("2 skipped faces come back next time").assertIsDisplayed()
        rule.onNodeWithText("Skip").assertDoesNotExist()
    }

    @Test fun merge_pickThenMerge_mergesThePick() {
        var picked by mutableStateOf<Person?>(null)
        var merged: Person? = null
        rule.setContent {
            MemoriaTheme { Surface {
                MergeContent(person(1, "Dana"), listOf(person(2, "Bota")), "", {}, picked, { picked = it }, {}, { merged = it })
            } }
        }

        rule.onNodeWithText("Merge").assertIsNotEnabled()
        rule.onNodeWithText("Bota").performClick()
        rule.onNodeWithText("Merge").assertIsEnabled()
        rule.onNodeWithText("Merge").performClick()
        assertEquals(2L, merged?.id)
    }

    @Test fun changeCover_pickThenSave_savesThePick() {
        var picked by mutableStateOf<Long?>(null)
        var saved: Long? = null
        rule.setContent {
            MemoriaTheme { Surface { ChangeCoverContent(person(1, "Dana"), picked, { picked = it }, {}, { saved = it }) } }
        }

        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithTag("pickCheck", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("coverFace-102").performClick()
        rule.onNodeWithTag("pickCheck", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Save").assertIsEnabled()
        rule.onNodeWithText("Save").performClick()
        assertEquals(102L, saved)
    }

    // --- Viewer --------------------------------------------------------------------------------

    // Like every other menu, a tap closes it: Lock's sheet or the album sheet must not sit over an open menu
    @Test fun viewer_more_firesItemAndCloses() {
        var fired: String? = null
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize()) {
                ViewerChrome(
                    true, "Sat, 11 Oct", "14:32", false, {}, {}, {}, {}, {},
                    menuItems = listOf(MenuItem(R.drawable.ic_edit, "Edit in…") { fired = "edit" }),
                )
            } } }
        }

        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Edit in…").performClick()
        assertEquals("edit", fired)
        rule.onNodeWithText("Edit in…").assertDoesNotExist()
    }

    /** A trashed file cannot be shared, favorited or moved: Details, Restore and Delete are its row. */
    @Test fun viewer_trashed_showsRestoreAndDeleteOnly() {
        var restored = 0
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize()) {
                ViewerChrome(true, "Sat, 11 Oct", "14:32", false, {}, {}, {}, {}, {}, trashed = true, onRestore = { restored++ })
            } } }
        }

        rule.onNodeWithContentDescription("Restore").performClick()
        assertEquals(1, restored)
        rule.onNodeWithContentDescription("Share").assertDoesNotExist()
        rule.onNodeWithContentDescription("Add to favorites").assertDoesNotExist()
        rule.onNodeWithContentDescription("More").assertDoesNotExist()
        rule.onNodeWithContentDescription("Delete").assertExists()
    }

    /** Hidden bars stay composed (no dropped frame when they show), so a tap where Back was must reach the photo. */
    @Test fun viewer_hiddenBars_letTapsThrough() {
        var visible by mutableStateOf(true)
        var backs = 0
        var photoTaps = 0
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().testTag("photo").clickable { photoTaps++ })
                ViewerChrome(visible, "Sat, 11 Oct", "14:32", false, { backs++ }, {}, {}, {}, {})
            } } }
        }

        val back = rule.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        rule.runOnIdle { visible = false }
        rule.onNodeWithTag("photo").performTouchInput {
            click(Offset(((back.left + back.right) / 2).toPx(), ((back.top + back.bottom) / 2).toPx()))
        }
        assertEquals(0, backs)
        assertEquals(1, photoTaps)
    }

    // --- Player --------------------------------------------------------------------------------

    @Test fun player_pauseTap_callsOnToggle() {
        var toggles = 0
        rule.setContent {
            MemoriaTheme { Surface { PlayerBar(playing = true, position = 84_000, length = 190_000, onToggle = { toggles++ }, onSeek = {}) } }
        }

        rule.onNodeWithContentDescription("Pause").performClick()
        assertEquals(1, toggles)
    }

    @Test fun player_timeReads_andTheBarSeeks() {
        var seek: Long? = null
        rule.setContent {
            MemoriaTheme { Surface { PlayerBar(playing = false, position = 84_000, length = 190_000, onToggle = {}, onSeek = { seek = it }) } }
        }

        rule.onNodeWithText("1:24", substring = true).assertIsDisplayed()
        rule.onNodeWithText("3:10", substring = true).assertIsDisplayed()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        assertTrue(seek != null && kotlin.math.abs(seek!! - 95_000L) < 2_000L)
    }

    /** Dragging the bar seeks while the finger moves, so the frame follows it; the player's scrubbing mode spans the drag. */
    @Test fun player_drag_seeksAsItMoves() {
        val seeks = mutableListOf<Long>()
        val scrubbing = mutableListOf<Boolean>()
        rule.setContent {
            MemoriaTheme { Surface {
                PlayerBar(playing = true, position = 0, length = 100_000, onToggle = {}, onSeek = { seeks += it }, onScrubbing = { scrubbing += it })
            } }
        }
        val bar = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        bar.performTouchInput { down(Offset(width * 0.2f, centerY)); moveTo(Offset(width * 0.6f, centerY)) }
        assertTrue("seeks before the lift: $seeks", seeks.isNotEmpty() && kotlin.math.abs(seeks.last() - 60_000L) < 3_000L)
        assertEquals(listOf(true), scrubbing)
        bar.performTouchInput { up() }
        assertEquals(listOf(true, false), scrubbing)
    }

    /** The video page's fingers: double tap the right half = +5 s, the left half = −5 s, hold = 2x (mockup "Player"). */
    private fun videoPage(onSkip: (Int) -> Unit = {}, onHold: (Boolean) -> Unit = {}) = rule.setContent {
        MemoriaTheme { Surface { Box(Modifier.fillMaxSize().testTag("page")) {
            ViewerPage(videoTile(1), onZoomed = {}, player = null, current = true, onSkip = onSkip, onHold = onHold)
        } } }
    }

    @Test fun videoPage_doubleTapRight_seeksForward() {
        var skipped = 0
        videoPage(onSkip = { skipped = it })
        rule.onNodeWithTag("page").performTouchInput { doubleClick(Offset(width * 0.8f, height / 2f)) }
        assertEquals(1, skipped)
    }

    @Test fun videoPage_doubleTapLeft_seeksBack() {
        var skipped = 0
        videoPage(onSkip = { skipped = it })
        rule.onNodeWithTag("page").performTouchInput { doubleClick(Offset(width * 0.2f, height / 2f)) }
        assertEquals(-1, skipped)
    }

    @Test fun videoPage_pinchOut_zoomsWhileHeld_andSpringsBackOnLift() {
        val zoomed = mutableListOf<Boolean>()
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize().testTag("page")) {
                ViewerPage(videoTile(1), onZoomed = { zoomed += it }, player = null, current = true)
            } } }
        }
        rule.onNodeWithTag("page").performTouchInput {
            down(0, center - Offset(20f, 0f)); down(1, center + Offset(20f, 0f))
            moveTo(0, center - Offset(150f, 0f)); moveTo(1, center + Offset(150f, 0f))
        }
        rule.waitForIdle()
        assertEquals(true, zoomed.last())
        rule.onNodeWithTag("page").performTouchInput { up(0); up(1) }
        rule.waitForIdle()
        assertEquals(false, zoomed.last())
    }

    @Test fun videoPage_hold_runs2xUntilRelease() {
        val held = mutableListOf<Boolean>()
        videoPage(onHold = { held += it })
        rule.onNodeWithTag("page").performTouchInput { down(center); advanceEventTime(800); up() }
        assertEquals(listOf(true, false), held)
    }

    /** A motion photo plays its clip while held, and stops on the lift (mockup "Viewer, motion photo"). A plain photo has no hold. */
    @Test fun motionPhoto_hold_playsUntilRelease() {
        val held = mutableListOf<Boolean>()
        var motion by mutableStateOf(true)
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize().testTag("page")) {
                ViewerPage(tile(1).copy(motion = motion), onZoomed = {}, player = null, onHold = { held += it })
            } } }
        }
        rule.onNodeWithTag("page").performTouchInput { down(center); advanceEventTime(800); up() }
        assertEquals(listOf(true, false), held)
        rule.runOnIdle { motion = false }
        rule.onNodeWithTag("page").performTouchInput { down(center); advanceEventTime(800); up() }
        assertEquals("a plain photo", listOf(true, false), held)
    }

    /** A swipe that takes the finger before the long press is a swipe, not a hold: the 2x pill flashed at the start of every drag. */
    @Test fun videoPage_swipe_isNoHold() {
        val held = mutableListOf<Boolean>()
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize().testTag("page").draggable(rememberDraggableState {}, Orientation.Vertical)) {
                ViewerPage(videoTile(1), onZoomed = {}, player = null, current = true, onHold = { held += it })
            } } }
        }
        rule.onNodeWithTag("page").performTouchInput { swipeDown() }
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(emptyList<Boolean>(), held)
    }

    /** The lift that ends a 2x hold must not also count as a tap: the bars slid open after every hold. */
    @Test fun videoPage_hold_doesNotToggleTheBars() {
        var taps = 0
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize().testTag("page")) {
                ViewerPage(videoTile(1), onZoomed = {}, onTap = { taps++ }, player = null, current = true)
            } } }
        }
        rule.onNodeWithTag("page").performTouchInput { down(center); advanceEventTime(800); up() }
        rule.mainClock.advanceTimeBy(1_000) // the tap detector waits out its double-tap window first
        assertEquals(0, taps)
    }

    // --- Album ---------------------------------------------------------------------------------

    private val album = Album(1, "Camera", (1L..6L).map { tile(it) })

    @Test fun album_longPress_picksThePhoto() {
        var picked: Set<Long>? = null
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album, onSelect = { picked = it }) } } }

        rule.onNodeWithTag("tile-3").performTouchInput { longClick() }
        assertEquals(setOf(3L), picked)
    }

    @Test fun album_moreSelect_startsWithNothingPicked() {
        var picked: Set<Long>? = null
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album, onSelect = { picked = it }) } } }

        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Select").performClick()
        assertEquals(emptySet<Long>(), picked)
    }

    @Test fun album_selecting_tapTogglesAndSelectAllPicksAll() {
        var picked by mutableStateOf<Set<Long>?>(setOf(1L))
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album, selected = picked, onSelect = { picked = it }) } } }

        rule.onNodeWithTag("tile-2").performClick()
        assertEquals(setOf(1L, 2L), picked)
        rule.onNodeWithTag("tile-2").performClick()
        assertEquals(setOf(1L), picked)
        rule.onNodeWithText("Select all").performClick()
        assertEquals((1L..6L).toSet(), picked)
        rule.onNodeWithContentDescription("Cancel").performClick()
        assertEquals(null, picked)
    }

    @Test fun album_selectBar_hasMove() {
        var moved = false
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album, selected = setOf(1L), onMove = { moved = true }) } } }

        rule.onNodeWithText("Move").performClick()
        assertTrue(moved)
    }

    @Test fun album_ignoreFaces_asksOnlyWhenTurningOn() {
        var ignored by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album, ignored = ignored, onIgnore = { ignored = it }) } } }

        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Don't index this album").performClick()
        rule.onNodeWithText("Don't index Camera?").assertIsDisplayed()
        assertEquals(false, ignored)
        rule.onNodeWithText("Don't index").performClick()
        assertEquals(true, ignored)

        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithContentDescription("On").assertIsDisplayed() // the check
        rule.onNodeWithText("Don't index this album").performClick()
        rule.onNodeWithText("Don't index Camera?").assertDoesNotExist()
        assertEquals(false, ignored)
    }

    // --- Filter (All / Photos / Videos, mockup "Filter") ------------------------------------------

    private val mixed = Album(1, "Camera", listOf(tile(1), videoTile(2), tile(3), videoTile(4)))

    /** Videos narrows the grid; the title keeps the album's totals, as the mockup asks. */
    @Test fun album_filterVideos_showsOnlyTheVideos() {
        var filter by mutableStateOf(Filter.All)
        rule.setContent { MemoriaTheme { Surface { AlbumContent(mixed, filter = filter, onFilter = { filter = it }) } } }

        rule.onNodeWithTag("tile-1").assertExists()
        rule.onNodeWithContentDescription("Filter").performClick()
        rule.onNodeWithText("Videos").performClick()
        assertEquals(Filter.Videos, filter)
        rule.onNodeWithTag("tile-2").assertExists()
        rule.onNodeWithTag("tile-1").assertDoesNotExist()
        rule.onNodeWithText("2 photos · 2 videos").assertIsDisplayed()
    }

    /** Nothing matches: the empty state takes the grid's place, the icon stays so the way back is there. */
    @Test fun album_filterNoMatch_showsTheEmptyState() {
        var filter by mutableStateOf(Filter.All)
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album, filter = filter, onFilter = { filter = it }) } } }

        rule.onNodeWithContentDescription("Filter").performClick()
        rule.onNodeWithText("Videos").performClick()
        rule.onNodeWithText("No videos here").assertIsDisplayed()
        rule.onNodeWithText("This album has only photos").assertIsDisplayed()
        rule.onNodeWithContentDescription("Filter").assertIsDisplayed() // the way back
        rule.onNodeWithTag("tile-1").assertDoesNotExist()
    }

    /** Place and Person use the same lines with their own noun. */
    @Test fun place_filterNoMatch_saysThisPlace() {
        var filter by mutableStateOf(Filter.All)
        rule.setContent {
            MemoriaTheme { Surface { PlaceContent(Place(1, "Riverton", listOf(tile(1), tile(2))), filter = filter, onFilter = { filter = it }) } }
        }

        rule.onNodeWithContentDescription("Filter").performClick()
        rule.onNodeWithText("Videos").performClick()
        rule.onNodeWithText("This place has only photos").assertIsDisplayed()
    }

    /** The name is on the scene first; once the scene is gone, the bar has it. */
    @Test fun place_scene_barTakesTheNameAfterAScroll() {
        rule.setContent { MemoriaTheme { Surface { PlaceContent(Place(2988507, "Paris", (1L..60L).map { tile(it) })) } } }
        rule.onNodeWithTag("placeScene").assertIsDisplayed()
        rule.onNode(hasText("Paris") and hasAnyAncestor(hasTestTag("placeBar"))).assertDoesNotExist()

        rule.onNodeWithTag("placeGrid").performScrollToIndex(40)
        rule.onNode(hasText("Paris") and hasAnyAncestor(hasTestTag("placeBar"))).assertIsDisplayed()
    }

    /** With a scene, nothing matching the filter replaces the photos only. */
    @Test fun place_scene_filterNoMatch_keepsTheScene() {
        rule.setContent { MemoriaTheme { Surface { PlaceContent(Place(2988507, "Paris", listOf(tile(1))), filter = Filter.Videos) } } }
        rule.onNodeWithTag("placeScene").assertIsDisplayed()
        rule.onNodeWithText("This place has only photos").assertExists()
    }

    /** A category page has no filter icon: Videos would always be empty, Photos is the whole list. */
    @Test fun category_hasNoFilterIcon() {
        rule.setContent {
            MemoriaTheme { Surface { PlaceContent(Place(1, "Pets", listOf(tile(1), tile(2))), filterable = false) } }
        }

        rule.onNodeWithContentDescription("Filter").assertDoesNotExist()
        rule.onNodeWithTag("tile-1").assertIsDisplayed()
    }

    /** The filter holds while selecting, so Select all picks only what it shows. */
    @Test fun album_filter_selectAllPicksWhatItShows() {
        var picked by mutableStateOf<Set<Long>?>(null)
        rule.setContent {
            MemoriaTheme { Surface { AlbumContent(mixed, selected = picked, onSelect = { picked = it }, filter = Filter.Videos) } }
        }

        rule.onNodeWithTag("tile-2").performTouchInput { longClick() }
        rule.onNodeWithText("Select all").performClick()
        assertEquals(setOf(2L, 4L), picked)
    }

    /** Person: the filter narrows the photo grid only; the title keeps the totals. */
    @Test fun person_filterVideos_narrowsTheGridOnly() {
        val p = Person((1L..6L).map { face(it) } + (11L..13L).map { videoFace(it) }, face(1), 1, "Dana")
        val photos = listOf(tile(1), videoTile(2), tile(3))
        var filter by mutableStateOf(Filter.All)
        rule.setContent {
            MemoriaTheme { Surface {
                PersonDetail(p, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = photos, filter = filter, onFilter = { filter = it })
            } }
        }

        rule.onNodeWithTag("tile-1").assertExists()
        rule.onNodeWithContentDescription("Filter").performClick()
        rule.onNodeWithText("Videos").performClick()
        assertEquals(Filter.Videos, filter)
        rule.onNodeWithText("6 photos · 3 videos").assertIsDisplayed() // the totals, not the filter
        rule.onNodeWithTag("tile-2").assertExists()
        rule.onNodeWithTag("tile-1").assertDoesNotExist()
    }

    @Test fun skip_checkAsksFirst_uncheckDoesNot() {
        val albums = listOf(Album(1, "Camera", listOf(tile(1))), Album(2, "WhatsApp", listOf(tile(2))))
        var skipped by mutableStateOf(setOf<Long>())
        rule.setContent { MemoriaTheme { Surface { SkipContent(albums, skipped, onSkip = { id, on -> skipped = if (on) skipped + id else skipped - id }) } } }

        rule.onNodeWithText("WhatsApp").assertIsOff().performClick()
        rule.onNodeWithText("Don't index WhatsApp?").assertIsDisplayed()
        assertEquals(emptySet<Long>(), skipped)
        rule.onNodeWithText("Don't index").performClick()
        assertEquals(setOf(2L), skipped)
        rule.onNodeWithText("WhatsApp").assertIsOn()

        rule.onNodeWithText("WhatsApp").performClick()
        rule.onNodeWithText("Don't index WhatsApp?").assertDoesNotExist()
        assertEquals(emptySet<Long>(), skipped)
    }

    // --- Select on Favorites, Videos, Place, Person ---------------------------------------------

    @Test fun favorites_selecting_unfavoritesThePicked() {
        val tiles = (1L..4L).map { tile(it) }
        var ids by mutableStateOf<Set<Long>?>(null)
        var unfavorited: List<Tile>? = null
        rule.setContent {
            MemoriaTheme { Surface {
                FavoritesContent(Favorites(linkedMapOf("October 2026" to tiles), tiles), pick = Pick(ids, set = { ids = it }, favorite = { unfavorited = it }))
            } }
        }

        rule.onNodeWithTag("tile-2").performTouchInput { longClick() }
        rule.onNodeWithTag("tile-3").performClick()
        rule.onNodeWithText("Unfavorite").performClick()
        assertEquals(listOf(2L, 3L), unfavorited?.map { it.id })
    }

    // --- Cluster -------------------------------------------------------------------------------

    private val cluster = ClusterView(tile(3), listOf(tile(1), tile(2), tile(4)))

    @Test fun cluster_showsTheBestPhotoFirst_andTapOpensItAmongTheClusterPhotos() {
        var opened: Tile? = null
        var list: List<Tile>? = null
        rule.setContent { MemoriaTheme { Surface { ClusterContent(cluster, onOpen = { l, t -> list = l; opened = t }) } } }

        rule.onNodeWithText("Similar photos").assertIsDisplayed()
        rule.onNodeWithText("4 photos", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Best").assertIsDisplayed()
        rule.onNodeWithTag("tile-2").performClick()
        assertEquals(2L, opened?.id)
        assertEquals(listOf(3L, 1L, 2L, 4L), list?.map { it.id }) // the best, then the others oldest first
    }

    @Test fun cluster_selecting_selectAllThenDeleteSendsAll() {
        var ids by mutableStateOf<Set<Long>?>(null)
        var deleted: List<Tile>? = null
        rule.setContent { MemoriaTheme { Surface { ClusterContent(cluster, pick = Pick(ids, set = { ids = it }, delete = { deleted = it })) } } }

        rule.onNodeWithTag("tile-3").performTouchInput { longClick() } // the best photo is a tile like the others
        rule.onNodeWithText("1 selected").assertIsDisplayed()
        rule.onNodeWithText("Select all").performClick()
        rule.onNodeWithText("4 selected").assertIsDisplayed()
        rule.onNodeWithTag("tile-1").performClick() // a tap toggles one off
        rule.onNodeWithText("3 selected").assertIsDisplayed()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf(3L, 2L, 4L), deleted?.map { it.id })
    }

    @Test fun videos_selecting_selectAllThenShareSendsAll() {
        val tiles = (1L..4L).map { tile(it) }
        var ids by mutableStateOf<Set<Long>?>(null)
        var shared: List<Tile>? = null
        rule.setContent {
            MemoriaTheme { Surface {
                VideosContent(Videos(linkedMapOf("October 2026" to tiles), tiles, 0L), pick = Pick(ids, set = { ids = it }, share = { shared = it }))
            } }
        }

        rule.onNodeWithTag("tile-1").performTouchInput { longClick() }
        rule.onNodeWithText("Select all").performClick()
        rule.onNodeWithText("Share").performClick()
        assertEquals((1L..4L).toList(), shared?.map { it.id })
    }

    @Test fun place_selecting_tapTogglesAndDeleteGetsThePicked() {
        val tiles = (1L..4L).map { tile(it) }
        var ids by mutableStateOf<Set<Long>?>(null)
        var deleted: List<Tile>? = null
        var opened = false
        rule.setContent {
            MemoriaTheme { Surface {
                PlaceContent(Place(1, "Riverton", tiles), onOpen = { _, _ -> opened = true }, pick = Pick(ids, set = { ids = it }, delete = { deleted = it }))
            } }
        }

        rule.onNodeWithTag("tile-1").performTouchInput { longClick() }
        rule.onNodeWithTag("tile-2").performClick()
        rule.onNodeWithTag("tile-1").performClick()
        assertEquals(setOf(2L), ids)
        assertEquals(false, opened)
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf(2L), deleted?.map { it.id })
        rule.onNodeWithContentDescription("Cancel").performClick()
        assertEquals(null, ids)
    }

    @Test fun person_selecting_favoriteGetsThePicked() {
        val photos = (101L..106L).map { tile(it) }
        var ids by mutableStateOf<Set<Long>?>(null)
        var faved: List<Tile>? = null
        rule.setContent {
            MemoriaTheme { Surface {
                PersonDetail(person(1, "Dana"), onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = photos, pick = Pick(ids, set = { ids = it }, favorite = { faved = it }))
            } }
        }

        rule.onNodeWithTag("tile-102").performTouchInput { longClick() }
        rule.onNodeWithTag("tile-104").performClick()
        rule.onNodeWithText("2 selected").assertIsDisplayed()
        rule.onNodeWithText("Favorite").performClick()
        assertEquals(listOf(102L, 104L), faved?.map { it.id })
    }

    // --- Move to album -------------------------------------------------------------------------

    @Test fun moveToAlbum_pick_handsTheFolderPath() {
        var path: String? = null
        val targets = listOf(MoveTarget("Screenshots", "Pictures/Screenshots/", null, 214))
        rule.setContent {
            MemoriaTheme { Surface {
                MoveToAlbumContent(tile(1), "Camera", targets, false, "", {}, {}, {}, { path = it.path }, {})
            } }
        }

        rule.onNodeWithText("Screenshots").performClick()
        assertEquals("Pictures/Screenshots/", path)
    }

    @Test fun moveToAlbum_newAlbum_needsAName() {
        var naming by mutableStateOf(false)
        var typed by mutableStateOf("")
        var path: String? = null
        rule.setContent {
            MemoriaTheme { Surface {
                MoveToAlbumContent(
                    tile(1), "Camera", emptyList(), naming, typed, { typed = it }, {}, { naming = true },
                    {}, { path = "Pictures/$it/" },
                )
            } }
        }

        rule.onNodeWithText("New album").performClick()
        rule.onNodeWithText("Move").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Holidays")
        rule.onNodeWithText("Move").assertIsEnabled().performClick()
        assertEquals("Pictures/Holidays/", path)
    }

    // --- New album -----------------------------------------------------------------------------

    @Test fun newAlbum_next_needsANameAndAUniqueOne() {
        var name by mutableStateOf("")
        var taken by mutableStateOf(false)
        var next = false
        rule.setContent { MemoriaTheme { Surface { NewAlbumContent(name, { name = it }, taken, {}, { next = true }) } } }

        rule.onNodeWithText("Next").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Holidays")
        rule.onNodeWithText("Next").assertIsEnabled()
        rule.runOnIdle { taken = true } // an album with that name exists
        rule.onNodeWithText("Next").assertIsNotEnabled()
        rule.runOnIdle { taken = false }
        rule.onNodeWithText("Next").performClick()
        assertTrue(next)
    }

    @Test fun newAlbum_next_staysOffForNamesAndroidCallsInvalid() {
        var name by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { NewAlbumContent(name, { name = it }, false, {}, {}) } } }

        for (bad in listOf("     ", ".", ". ", "..", ".    ")) {
            rule.runOnIdle { name = bad }
            rule.onNodeWithText("Next").assertIsNotEnabled()
        }
        rule.runOnIdle { name = ".a" }
        rule.onNodeWithText("Next").assertIsEnabled()
    }

    @Test fun moveToAlbum_newAlbum_staysOffForNamesAndroidCallsInvalid() {
        var typed by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { MoveToAlbumContent(tile(1), "Camera", emptyList(), true, typed, { typed = it }, {}, {}, {}, {}) } } }

        for (bad in listOf("     ", ".", ". ", "..", ".    ")) {
            rule.runOnIdle { typed = bad }
            rule.onNodeWithText("Move").assertIsNotEnabled()
        }
        rule.runOnIdle { typed = ".a" }
        rule.onNodeWithText("Move").assertIsEnabled()
    }

    @Test fun newAlbum_name_dropsSlashes() {
        var name by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { NewAlbumContent(name, { name = it }, false, {}, {}) } } }

        rule.onNode(hasSetTextAction()).performTextInput("a/b")
        assertEquals("ab", name)
    }

    @Test fun newAlbum_name_stopsAt40() {
        var name by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { NewAlbumContent(name, { name = it }, false, {}, {}) } } }

        rule.onNode(hasSetTextAction()).performTextInput("a".repeat(40))
        rule.onNode(hasSetTextAction()).performTextInput("b")
        assertEquals("a".repeat(40), name)
    }

    // --- Settings ------------------------------------------------------------------------------

    @Test fun settings_rows_fireTheirCallbacks() {
        var cool: Boolean? = null
        var rescan = false
        var hidden = false
        var skip = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(
                    coolWhenHot = false, allowed = false, hidden = 2, version = "0.1",
                    onCool = { cool = it }, onRescan = { rescan = true }, onHidden = { hidden = true }, onSkip = { skip = true },
                )
            } }
        }

        rule.onNodeWithText("Scan mode").assertIsDisplayed().performClick()
        assertEquals(true, cool)
        rule.onNodeWithText("Find faces again").performScrollTo().performClick()
        assertTrue(rescan)
        rule.onNodeWithText("Hidden people & pets").performScrollTo().performClick()
        assertTrue(hidden)
        rule.onNodeWithText("Folders to skip").performScrollTo().performClick()
        assertTrue(skip)
    }

    // Gallery > Media management (mockup "Settings, Media management on"): says the switch, opens Android's page in both states
    // Settings > Theme: three buttons in the top bar, the pick is selected, a tap picks another
    @Test fun settings_themeSwitch_picks() {
        var theme by mutableStateOf(ThemeMode.System)
        rule.setContent {
            MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", theme = theme, onTheme = { theme = it }) } }
        }

        rule.onNodeWithContentDescription("System").assertIsSelected()
        rule.onNodeWithContentDescription("Dark").performClick()
        assertEquals(ThemeMode.Dark, theme)
        rule.onNodeWithContentDescription("Dark").assertIsSelected()
        rule.onNodeWithContentDescription("System").assertIsNotSelected()
    }

    @Test fun settings_mediaRow_saysTheSwitch_opensAndroidsPage() {
        var media by mutableStateOf(false)
        var opened = 0
        rule.setContent {
            MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", media = media, onMedia = { opened++ }) } }
        }

        rule.onNodeWithText("Off · Android asks before each change").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Media management").performClick()
        assertEquals(1, opened)
        rule.runOnIdle { media = true }
        rule.onNodeWithText("On · Memoria asks instead of Android").assertIsDisplayed()
        rule.onNodeWithText("Media management").performClick()
        assertEquals(2, opened)
    }

    // --- Search --------------------------------------------------------------------------------

    private val search = SearchData(
        people = listOf(person(1, "Dana")),
        hits = listOf(
            Hit(HitKind.person, "1", "Dana", "8 photos", face = face(1)),
            Hit(HitKind.album, "5", "Downloads", "33 items", cover = tile(5)),
            Hit(HitKind.album, "6", "Andy's phone", "4 items", cover = tile(6)),
            Hit(HitKind.month, "m2025-12", "December 2025", "48 items"),
        ),
        types = listOf(Hit(HitKind.videos, "videos", "Videos"), Hit(HitKind.favorites, "favorites", "Favorites"), Hit(HitKind.album, "7", "Screenshots")),
    )

    @Test fun search_typing_findsWordStartsAndOpensAHit() {
        var text by mutableStateOf("")
        var opened: Hit? = null
        rule.setContent { MemoriaTheme { Surface { SearchContent(search, text, onQuery = { text = it }, onOpen = { opened = it }) } } }

        rule.onNodeWithTag("searchField").performTextInput("d")
        rule.onNodeWithText("December 2025").assertIsDisplayed()
        rule.onNodeWithText("Andy's phone").assertDoesNotExist()
        rule.onNodeWithText("Downloads").performClick()
        assertEquals("5", opened?.key)
    }

    // categories are on Library: Search shows them only as typed hits
    @Test fun search_categoryWordHit_opensTheCategory() {
        val data = SearchData(emptyList(), listOf(Hit(HitKind.category, "pet", "Pets", "2 photos", cover = tile(8), words = listOf("dog"))), emptyList())
        var text by mutableStateOf("")
        var opened: Hit? = null
        rule.setContent { MemoriaTheme { Surface { SearchContent(data, text, onQuery = { text = it }, onOpen = { opened = it }) } } }

        rule.onNodeWithText("Pets").assertDoesNotExist()
        rule.onNodeWithTag("searchField").performTextInput("do")
        rule.onNodeWithText("dog · 2 photos").assertIsDisplayed()
        rule.onNodeWithText("Pets").performClick()
        assertEquals("pet", opened?.key)
    }

    @Test fun categories_tapOpensTheCategory() {
        var opened: String? = null
        rule.setContent { MemoriaTheme { Surface { CategoriesContent(listOf(Category("pet", "Pets", emptyList(), tile(1), listOf(tile(1)))), onOpenCategory = { opened = it }) } } }
        rule.onNodeWithText("Pets").performClick()
        assertEquals("pet", opened)
    }

    @Test fun albums_dragTile_savesTheNewOrder() {
        var order: List<Long>? = null
        val albums = (1L..3L).map { Album(it, "A$it", listOf(tile(it))) }
        rule.setContent { MemoriaTheme { Surface { AlbumsContent(albums, onReorder = { l -> order = l.map { it.id } }) } } }
        rule.onAllNodesWithTag("albumTile")[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(12) { moveBy(Offset(width * 0.1f, 0f)) }
            up()
        }
        rule.runOnIdle { assertEquals(listOf(2L, 1L, 3L), order) }
    }

    @Test fun places_dragTile_savesTheNewOrder() {
        var order: List<Int>? = null
        val places = (1..3).map { Place(it, "P$it", listOf(tile(it.toLong())), tile(it.toLong())) }
        rule.setContent { MemoriaTheme { Surface { PlacesContent(places, onReorder = { l -> order = l.map { it.id } }) } } }
        rule.onAllNodesWithTag("placeTile")[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(12) { moveBy(Offset(width * 0.1f, 0f)) }
            up()
        }
        rule.runOnIdle { assertEquals(listOf(2, 1, 3), order) }
    }

    @Test fun places_latestCard_opensItsTown() {
        var opened = 0
        val places = (1..3).map { Place(it, "P$it", listOf(tile(it.toLong())), tile(it.toLong())) }
        rule.setContent { MemoriaTheme { Surface { PlacesContent(places, onOpenPlace = { opened = it }, latest = Visit(places[1], places[1].tiles)) } } }
        rule.onNodeWithTag("latestCard").performClick()
        rule.runOnIdle { assertEquals(2, opened) }
    }

    @Test fun categories_dragTile_savesTheNewOrder() {
        var order: List<String>? = null
        val categories = listOf("a", "b", "c").mapIndexed { i, id -> Category(id, id, emptyList(), tile(i + 1L), listOf(tile(i + 1L))) }
        rule.setContent { MemoriaTheme { Surface { CategoriesContent(categories, onReorder = { l -> order = l.map { it.id } }) } } }
        rule.onAllNodesWithTag("categoryTile")[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(12) { moveBy(Offset(width * 0.1f, 0f)) }
            up()
        }
        rule.runOnIdle { assertEquals(listOf("b", "a", "c"), order) }
    }

    @Test fun albums_liftAndDropInPlace_opensNothingSavesNothing() {
        var order: List<Long>? = null
        var opened: Long? = null
        val albums = (1L..3L).map { Album(it, "A$it", listOf(tile(it))) }
        rule.setContent { MemoriaTheme { Surface { AlbumsContent(albums, onOpenAlbum = { opened = it }, onReorder = { l -> order = l.map { it.id } }) } } }
        rule.onAllNodesWithTag("albumTile")[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        rule.runOnIdle {
            assertEquals(null, opened)
            assertEquals(null, order)
        }
    }

    @Test fun search_opensWithTheFieldFocused() {
        rule.setContent { MemoriaTheme { Surface { SearchContent(search, "") } } }
        rule.onNodeWithTag("searchField").assertIsFocused()
    }

    @Test fun search_backToAQuery_leavesTheFieldUnfocused() {
        rule.setContent { MemoriaTheme { Surface { SearchContent(search, "da") } } }
        rule.onNodeWithTag("searchField").assertIsNotFocused()
    }

    @Test fun search_tapOnTheIcon_focusesTheField() {
        rule.setContent { MemoriaTheme { Surface { SearchContent(search, "da") } } }

        // the search icon, 24 dp left of the field: still the box, not the field
        rule.onNodeWithTag("searchField").performTouchInput { click(Offset(-24.dp.toPx(), centerY)) }
        rule.onNodeWithTag("searchField").assertIsFocused()
    }

    @Test fun search_clear_emptiesTheField() {
        var text by mutableStateOf("da")
        rule.setContent { MemoriaTheme { Surface { SearchContent(search, text, onQuery = { text = it }) } } }

        rule.onNodeWithContentDescription("Clear").performClick()
        assertEquals("", text)
        rule.onNodeWithText("Types").assertIsDisplayed()
    }

    @Test fun search_noHits_saysSo() {
        rule.setContent { MemoriaTheme { Surface { SearchContent(search, "xyz") } } }
        rule.onNodeWithText("Nothing for \"xyz\"").assertIsDisplayed()
    }

    @Test fun search_peopleChipsAndRecent_fireTheirCallbacks() {
        var opened: Hit? = null
        var removed: Hit? = null
        var cleared = false
        rule.setContent {
            MemoriaTheme { Surface {
                SearchContent(search, "", recent = listOf(search.hits[3]), onOpen = { opened = it }, onRemoveRecent = { removed = it }, onClearRecent = { cleared = true })
            } }
        }

        rule.onNodeWithText("Dana").performClick()
        assertEquals(HitKind.person, opened?.kind)
        rule.onNodeWithText("Screenshots").performClick()
        assertEquals("7", opened?.key)
        rule.onNodeWithText("December 2025").performClick()
        assertEquals("m2025-12", opened?.key)
        rule.onNodeWithContentDescription("Remove").performClick()
        assertEquals("m2025-12", removed?.key)
        rule.onNodeWithText("Clear").performClick()
        assertTrue(cleared)
    }

    // --- People --------------------------------------------------------------------------------

    private val peopleData = PeopleData(
        summary = "3 people · 20 faces",
        people = listOf(person(1, "Dana"), person(2, "Arman"), person(3)),
        unsure = listOf(face(99)),
    )

    private fun hiddenPerson(id: Long, name: String) =
        Person((1L..8L).map { i -> face(id * 100 + i) }, face(id * 100 + 1), id, name, hidden = true)

    @Test fun people_list_taps_fire() {
        var opened: Long? = null
        var review = false
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleContent(peopleData, onOpenPerson = { opened = it }, onHelpRecognize = { review = true })
            } }
        }

        rule.onNodeWithText("Review").performClick()
        assertTrue(review)
        rule.onNodeWithText("Dana").performClick()
        assertEquals(1L, opened)
    }

    @Test fun people_list_unnamedTap_opensThePerson() {
        var opened: Long? = null
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, onOpenPerson = { opened = it }) } } }

        rule.onNodeWithTag("unnamedCard").performClick()
        assertEquals(3L, opened)
    }

    @Test fun people_dragNamed_savesTheNewOrder() {
        var order: List<Long>? = null
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, onReorder = { order = it }) } } }

        // Dana (first) is lifted and dragged over Arman, in small steps like a finger
        rule.onAllNodesWithTag("namedCard")[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(12) { moveBy(Offset(width * 0.1f, 0f)) }
            up()
        }
        rule.runOnIdle { assertEquals(listOf(2L, 1L), order) }
    }

    @Test fun people_liftAndDropInPlace_opensNobodySavesNothing() {
        var order: List<Long>? = null
        var opened: Long? = null
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, onOpenPerson = { opened = it }, onReorder = { order = it }) } } }

        rule.onAllNodesWithTag("namedCard")[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        rule.runOnIdle {
            assertEquals(null, opened)
            assertEquals(null, order)
        }
    }

    @Test fun people_list_back_fires() {
        var back = false
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, onBack = { back = true }) } } }

        rule.onNodeWithContentDescription("Back").performClick()
        assertTrue(back)
    }

    @Test fun person_menu_fires() {
        var named = false
        var merge = false
        var cover = false
        var hide = false
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleContent(
                    peopleData, openId = 1,
                    onName = { named = true }, onMerge = { merge = true }, onCover = { cover = true }, onHide = { hide = true },
                )
            } }
        }

        rule.onNodeWithText("Rename").assertDoesNotExist()
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Rename").performClick()
        assertTrue(named)
        rule.onNodeWithText("Rename").assertDoesNotExist() // a pick closes the menu
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Merge with").performClick()
        assertTrue(merge)
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Change cover").performClick()
        assertTrue(cover)
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Hide person").performClick()
        assertTrue(hide)
    }

    @Test fun people_select_mergeNeedsTwoOfOneKind() {
        var selected by mutableStateOf<List<Long>?>(null)
        var opened: Long? = null
        var merged: List<Person>? = null
        var hidden: List<Person>? = null
        val data = PeopleData("2 people · 1 pet", listOf(person(1, "Dana"), pet(2, "Murka"), person(3)), emptyList())
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleContent(data, onOpenPerson = { opened = it }, selected = selected, onSelect = { selected = it }, onMergeAll = { merged = it }, onHideAll = { hidden = it })
            } }
        }

        rule.onNodeWithContentDescription("Select").performClick()
        rule.onNodeWithText("Hide").assertIsNotEnabled()
        rule.onNodeWithText("Merge").assertIsNotEnabled()
        rule.onNodeWithText("Murka").performClick()
        rule.onNodeWithText("Dana").performClick()
        rule.onNodeWithText("2 selected").assertIsDisplayed()
        rule.onNodeWithText("Merge").assertIsNotEnabled() // a person and a pet never merge
        rule.onNodeWithText("Murka").performClick()
        rule.onNodeWithTag("unnamedCard").performClick()
        rule.onNodeWithText("Merge").performClick()
        assertEquals(listOf(1L, 3L), merged?.map { it.id }) // pick order: the first name stays
        rule.onNodeWithText("Hide").performClick()
        assertEquals(listOf(1L, 3L), hidden?.map { it.id })
        assertEquals(null, opened) // taps pick, they never open
    }

    @Test fun people_longPressUnnamed_startsSelectWithIt() {
        var selected by mutableStateOf<List<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, selected = selected, onSelect = { selected = it }) } } }

        rule.onNodeWithTag("unnamedCard").performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(listOf(3L), selected) }
        rule.onNodeWithContentDescription("Cancel").performClick()
        rule.runOnIdle { assertEquals(null, selected) }
    }

    @Test fun person_menu_unmergeOnlyWithMerges() {
        var merges by mutableStateOf(emptyList<MergeRow>())
        var unmerge: Person? = null
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, openId = 1, merges = merges, onUnmerge = { unmerge = it }) } } }

        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Merge with").assertIsDisplayed()
        rule.onNodeWithText("Unmerge").assertDoesNotExist()
        rule.onNodeWithText("Merge with").performClick() // closes the menu
        rule.runOnIdle { merges = listOf(MergeRow(102, 101)) }
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Unmerge").performClick()
        assertEquals(1L, unmerge?.id)
    }

    @Test fun unmerge_pickThenUnmerge_splitsThePicks() {
        var picked by mutableStateOf(emptySet<Long>())
        var split: List<Long>? = null
        val dana = person(1, "Dana")
        rule.setContent {
            MemoriaTheme { Surface { UnmergeContent(dana, dana.faces.take(2), picked, { picked = if (it in picked) picked - it else picked + it }, {}, { split = it }) } }
        }

        rule.onNodeWithText("Unmerge").assertIsNotEnabled()
        rule.onNodeWithTag("unmergeFace-102").performClick()
        rule.onNodeWithText("Unmerge").performClick()
        assertEquals(listOf(102L), split)
    }

    @Test fun unmerge_busy_lockedUntilDone() {
        val dana = person(1, "Dana")
        var picks = 0
        rule.setContent { MemoriaTheme { Surface { UnmergeContent(dana, dana.faces.take(2), setOf(101L), { picks++ }, {}, {}, busy = true) } } }

        rule.onNodeWithText("Unmerging…").assertIsNotEnabled()
        rule.onNodeWithTag("unmergeFace-102").performClick()
        assertEquals(0, picks)
    }

    @Test fun person_unnamed_menuAddsName() {
        var named = false
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, openId = 3, onName = { named = true }) } } }

        rule.onNodeWithContentDescription("More").performClick()
        rule.onAllNodesWithText("Add name").onLast().performClick() // the menu's, over the title's
        assertTrue(named)
    }

    @Test fun person_nameTap_renames() {
        var named = false
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, openId = 1, onName = { named = true }) } } }

        rule.onNodeWithText("Dana").performClick()
        assertTrue(named)
    }

    @Test fun person_unnamed_titleAddsName() {
        var named = false
        rule.setContent { MemoriaTheme { Surface { PeopleContent(peopleData, openId = 3, onName = { named = true }) } } }

        rule.onNodeWithText("Add name").performClick()
        assertTrue(named)
    }

    @Test fun person_hidden_menuShowsPerson() {
        var hide = false
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleContent(
                    PeopleData("1 person", listOf(hiddenPerson(4, "Sara")), emptyList()),
                    openId = 4, onHide = { hide = true },
                )
            } }
        }

        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Show person").performClick()
        assertTrue(hide)
    }

    @Test fun person_unsureCard_asksAboutThePerson() {
        val p = Person(listOf(face(1, 0.9f), face(2, 0.2f)), face(1), 1, "Dana")
        var review: Long? = null
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleContent(PeopleData("1 person", listOf(p), emptyList()), openId = 1, onHelpRecognize = { review = it })
            } }
        }

        rule.onNodeWithText("Review").performScrollTo().performClick()
        assertEquals(1L, review)
    }

    @Test fun person_photoTap_opensTheViewer() {
        val photos = (101L..106L).map { tile(it) }
        var opened: Tile? = null
        var openedList: List<Tile>? = null
        rule.setContent {
            MemoriaTheme { Surface {
                PersonDetail(
                    person(1, "Dana"), onBack = {}, onName = {},
                    onOpen = { list, t -> openedList = list; opened = t }, photos = photos,
                )
            } }
        }

        rule.onNodeWithTag("tile-103").performClick()
        assertEquals(103L, opened?.id)
        assertEquals(6, openedList?.size)
    }

    /** Person: the photos are grouped by month, and the month slider shows once the months scroll by. */
    @Test fun person_scrollingPhotos_showsTheMonthSlider() {
        val photos = (1L..60L).map { Tile(it, Uri.parse("content://media/external/images/media/$it"), 1_700_000_000_000L - it * 31L * 86_400_000L, null) }
        rule.setContent {
            MemoriaTheme { Surface {
                PersonDetail(person(1, "Dana"), onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = photos)
            } }
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("tile-1").fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("monthRail").assertDoesNotExist()
        rule.onNodeWithTag("personPhotos").performScrollToIndex(40)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertExists()
    }

    /** Videos: the month slider shows once the months scroll by. */
    @Test fun videos_scrollingMonths_showsTheMonthSlider() {
        val months = linkedMapOf<String, List<Tile>>()
        for ((m, name) in listOf("October 2026", "September 2026", "August 2026").withIndex()) {
            months[name] = (1L..20L).map { tile(m * 100L + it) }
        }
        val all = months.values.flatten()
        rule.setContent { MemoriaTheme { Surface { VideosContent(Videos(months, all, 0L)) } } }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("monthRail").assertDoesNotExist()
        rule.onNodeWithTag("videosGrid").performScrollToIndex(30)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertExists()
    }

    /** Favorites: the month slider shows once the months scroll by. */
    @Test fun favorites_scrollingMonths_showsTheMonthSlider() {
        val months = linkedMapOf<String, List<Tile>>()
        for ((m, name) in listOf("October 2026", "September 2026", "August 2026").withIndex()) {
            months[name] = (1L..20L).map { tile(m * 100L + it) }
        }
        val all = months.values.flatten()
        rule.setContent { MemoriaTheme { Surface { FavoritesContent(Favorites(months, all)) } } }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("monthRail").assertDoesNotExist()
        rule.onNodeWithTag("favoritesGrid").performScrollToIndex(30)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertExists()
    }

    @Test fun person_selectAll_picksEveryPhoto() {
        val photos = (101L..106L).map { tile(it) }
        var ids by mutableStateOf<Set<Long>?>(setOf(101L))
        rule.setContent {
            MemoriaTheme { Surface {
                PersonDetail(
                    person(1, "Dana"), onBack = {}, onName = {}, onOpen = { _, _ -> },
                    photos = photos, pick = Pick(ids, set = { ids = it }),
                )
            } }
        }

        rule.onNodeWithText("Select all").performClick()
        assertEquals((101L..106L).toSet(), ids)
    }

    // --- Title lines (videos) -----------------------------------------------------------------

    private fun videoFace(id: Long) = FaceVec(id, id, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), 0.9f, PhotoKind.video, null)

    /** Person: the title reads "N photos · M videos". */
    @Test fun personTitle_countsVideos() {
        val p = Person((1L..6L).map { face(it) } + (11L..13L).map { videoFace(it) }, face(1), 1, "Dana")
        rule.setContent {
            MemoriaTheme { Surface { PersonDetail(p, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = emptyList()) } }
        }
        rule.onNodeWithText("6 photos · 3 videos").assertIsDisplayed()
    }

    /** Without videos the videos part is hidden, as the mockup asks. */
    @Test fun personTitle_noVideos_hidesTheVideosPart() {
        rule.setContent {
            MemoriaTheme { Surface { PersonDetail(person(1, "Dana"), onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = emptyList()) } }
        }
        rule.onNodeWithText("8 photos").assertIsDisplayed()
    }

    /** Pet: the title counts photos and videos and has no faces part. */
    @Test fun petTitle_countsVideos_andNoFaces() {
        val box = floatArrayOf(0f, 0f, 50f, 50f)
        val pics = (1L..6L).map { FaceVec(it, it, box, FloatArray(384), 0.8f, PhotoKind.camera, 1, pet = true) } +
            (11L..13L).map { FaceVec(it, it, box, FloatArray(384), 0.8f, PhotoKind.video, 1, pet = true) }
        rule.setContent {
            MemoriaTheme { Surface { PersonDetail(Person(pics, pics.first(), 1, "Murka"), onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = emptyList()) } }
        }
        rule.onNodeWithText("6 photos · 3 videos").assertIsDisplayed()
    }

    @Test fun hiddenPeople_openAndBack_fire() {
        var opened: Long? = null
        var back = false
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleContent(
                    PeopleData("1 person", listOf(hiddenPerson(4, "Sara")), emptyList()),
                    hiddenOnly = true, onOpenPerson = { opened = it }, onBack = { back = true },
                )
            } }
        }

        rule.onNodeWithText("Hidden people & pets").assertIsDisplayed()
        rule.onNodeWithText("Sara").performClick()
        assertEquals(4L, opened)
        rule.onNodeWithContentDescription("Back").performClick()
        assertTrue(back)
    }

    @Test fun hiddenPeople_empty_showsHint() {
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleContent(PeopleData("0 people", emptyList(), emptyList()), hiddenOnly = true)
            } }
        }

        rule.onNodeWithText("Nothing hidden").assertIsDisplayed()
    }

    private fun pet(id: Long, name: String? = null) =
        (1L..8L).map { i -> FaceVec(id * 100 + i, i, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(384), 0.8f, PhotoKind.camera, id, pet = true) }
            .let { Person(it, it.first(), id, name) }

    /** A pet never has the Review row, even with blurry pictures (mockup `#pet`). */
    @Test fun pet_unsurePictures_noRow() {
        val box = floatArrayOf(0f, 0f, 50f, 50f)
        val pics = (1L..6L).map { FaceVec(it, it, box, FloatArray(384), if (it > 3) 0.1f else 0.8f, PhotoKind.camera, 1, pet = true) }
        rule.setContent {
            MemoriaTheme { Surface { PersonDetail(Person(pics, pics.first(), 1, "Murka"), onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = emptyList()) } }
        }
        rule.onNodeWithText("Review").assertDoesNotExist()
    }

    @Test fun pet_menuSaysHidePet_andFires() {
        var hide = false
        rule.setContent {
            MemoriaTheme { Surface { PersonDetail(pet(1, "Murka"), onBack = {}, onName = {}, onOpen = { _, _ -> }, onHide = { hide = true }, photos = emptyList()) } }
        }

        rule.onNodeWithText("8 photos").assertIsDisplayed() // photos only, no faces
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Hide person").assertDoesNotExist()
        rule.onNodeWithText("Hide pet").performClick()
        assertTrue(hide)
    }

    @Test fun people_withPets_titleAndSummary() {
        rule.setContent {
            MemoriaTheme { Surface { PeopleContent(PeopleData(peopleAndPets(listOf(person(1, "Dana"), pet(2, "Murka"))), listOf(person(1, "Dana"), pet(2, "Murka")), emptyList())) } }
        }

        rule.onNodeWithText("People & pets").assertIsDisplayed()
        rule.onAllNodesWithText("1 person · 1 pet").assertCountEquals(2) // the summary and the Named hint
        rule.onNodeWithText("Murka").assertIsDisplayed()
    }

    @Test fun merge_aPet_asksForTheSamePet() {
        rule.setContent { MemoriaTheme { Surface { MergeContent(pet(1, "Murka"), listOf(pet(2, "Barsik")), "", {}, null, {}, {}, {}) } } }

        rule.onNodeWithText("Merge with Murka").assertIsDisplayed()
        rule.onNodeWithText("Pick the same pet, most alike first").assertIsDisplayed()
        rule.onNodeWithText("Search pets").assertIsDisplayed()
    }

    // --- Library -------------------------------------------------------------------------------
    // The heads' arrows are tagged "seeAll", the rows' end arrows "rowEnd".

    private val library = LibraryUiState((1L..3L).map { person(it, "Person $it") }, listOf(face(99)), LibraryData(
        albums = listOf(Album(1, "Camera", (1L..6L).map { tile(it) })),
        favorites = 4, videos = 2, trash = 3,
        places = listOf(Place(1, "Riverton", (1L..3L).map { tile(it) }, tile(1))), // a place without a cover shows no name
        categories = listOf(Category("pet", "Pets", emptyList(), tile(1), (1L..2L).map { tile(it) })),
    ))

    @Test fun library_searchAndSettings_fire() {
        var search = false
        var settings = false
        rule.setContent {
            MemoriaTheme { Surface {
                LibraryContent(library, onOpenSearch = { search = true }, onOpenSettings = { settings = true })
            } }
        }

        rule.onNodeWithText("Search people, places, dates").performClick()
        assertTrue(search)
        rule.onNodeWithContentDescription("Settings").performClick()
        assertTrue(settings)
    }

    @Test fun library_modelsCard_settings_fires() {
        var settings = false
        rule.setContent {
            MemoriaTheme { Surface {
                LibraryContent(
                    library.copy(people = emptyList(), unsure = emptyList()),
                    models = Models.Status.Missing, onOpenSettings = { settings = true },
                )
            } }
        }

        rule.onNodeWithText("Models not downloaded").assertIsDisplayed()
        rule.onNodeWithTag("modelsCardAction").performClick()
        assertTrue(settings)
    }

    @Test fun library_seeAllHeads_fire() {
        var people = false
        var albums = false
        var places = false
        var categories = false
        rule.setContent {
            MemoriaTheme { Surface {
                LibraryContent(library, onOpenPeople = { people = true }, onOpenAlbums = { albums = true }, onOpenPlaces = { places = true }, onOpenCategories = { categories = true })
            } }
        }

        // four head arrows, top to bottom: People, Albums, Places, Categories
        rule.onAllNodesWithTag("seeAll")[0].performClick()
        assertTrue(people)
        rule.onAllNodesWithTag("seeAll")[1].performScrollTo().performClick()
        assertTrue(albums)
        rule.onAllNodesWithTag("seeAll")[2].performScrollTo().performClick()
        assertTrue(places)
        rule.onAllNodesWithTag("seeAll")[3].performScrollTo().performClick()
        assertTrue(categories)
    }

    @Test fun library_headTitles_fire() {
        var people = false
        var albums = false
        var places = false
        var categories = false
        rule.setContent {
            MemoriaTheme { Surface {
                LibraryContent(library, onOpenPeople = { people = true }, onOpenAlbums = { albums = true }, onOpenPlaces = { places = true }, onOpenCategories = { categories = true })
            } }
        }

        val gap = rule.onNodeWithText("Albums").fetchSemanticsNode().boundsInRoot
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        rule.onRoot().performTouchInput { click(Offset((gap.right + root.right) / 2f, gap.center.y)) }
        assertFalse(albums)

        rule.onNodeWithText("People & pets").performClick()
        assertTrue(people)
        rule.onNodeWithText("Albums").performScrollTo().performClick()
        assertTrue(albums)
        rule.onNodeWithText("Places").performScrollTo().performClick()
        assertTrue(places)
        rule.onNodeWithText("Categories").performScrollTo().performClick()
        assertTrue(categories)
    }

    /** Tab tap on the open Library scrolls it back to the top, like Photos. */
    @Test fun library_tabTapAgain_scrollsToTop() {
        var top by mutableStateOf(0)
        rule.setContent { MemoriaTheme { Surface { LibraryContent(library, scrollToTop = top) } } }

        rule.onNodeWithText("Trash").performScrollTo()
        rule.waitForIdle()
        rule.onNodeWithText("Library").assertIsNotDisplayed()
        rule.runOnIdle { top++ }
        rule.waitForIdle()
        rule.onNodeWithText("Library").assertIsDisplayed()
    }

    // Each row ends with a round arrow that opens the whole list, like its head (mockup "Library, rows at their end")
    @Test fun library_rowEnds_fire() {
        val opened = mutableListOf<String>()
        val tiles = (1L..4L).map { tile(it) }
        val data = library.copy(library = library.library.copy(
            places = (1..4).map { Place(it, "Town $it", tiles) },
            categories = (1..4).map { Category("c$it", "Category $it", emptyList(), tiles[0], tiles) },
        ))
        rule.setContent {
            MemoriaTheme { Surface {
                LibraryContent(data, onOpenAlbums = { opened += "albums" }, onOpenPlaces = { opened += "places" }, onOpenCategories = { opened += "categories" })
            } }
        }

        for (row in listOf("albumRow", "placeRow", "categoryRow")) {
            rule.onNodeWithTag(row).performScrollTo().performScrollToNode(hasTestTag("rowEnd"))
            rule.onNode(hasTestTag("rowEnd") and hasAnyAncestor(hasTestTag(row))).performClick()
        }
        assertEquals(listOf("albums", "places", "categories"), opened)
    }

    @Test fun library_personTile_opensThePerson() {
        var opened: Long? = null
        rule.setContent { MemoriaTheme { Surface { LibraryContent(library, onOpenPerson = { opened = it }) } } }

        rule.onNodeWithText("Person 1").performClick()
        assertEquals(1L, opened)
    }

    @Test fun library_peopleRowSeeAll_opensPeople() {
        var seeAll = false
        rule.setContent {
            MemoriaTheme { Surface {
                PeopleRow((1L..13L).map { person(it, "Person $it") }, {}, { seeAll = true })
            } }
        }

        rule.onNodeWithTag("peopleRow").performScrollToNode(hasTestTag("rowEnd"))
        rule.onNodeWithTag("rowEnd").performClick()
        assertTrue(seeAll)
    }

    @Test fun library_albumCover_opensTheAlbum() {
        var opened: Long? = null
        rule.setContent { MemoriaTheme { Surface { LibraryContent(library, onOpenAlbum = { opened = it }) } } }

        rule.onNodeWithText("Camera").performScrollTo().performClick()
        assertEquals(1L, opened)
    }

    @Test fun library_placeCover_opensThePlace() {
        var opened = 0
        rule.setContent { MemoriaTheme { Surface { LibraryContent(library, onOpenPlace = { opened = it }) } } }

        rule.onNodeWithText("Riverton").performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test fun library_categoryCover_opensTheCategory() {
        var opened: String? = null
        rule.setContent { MemoriaTheme { Surface { LibraryContent(library, onOpenCategory = { opened = it }) } } }

        rule.onNodeWithText("Pets").performScrollTo().performClick()
        assertEquals("pet", opened)
    }

    @Test fun library_reviewCard_fires() {
        var review = false
        rule.setContent { MemoriaTheme { Surface { LibraryContent(library, onHelpRecognize = { review = true }) } } }

        rule.onNodeWithText("Review").performScrollTo().performClick()
        assertTrue(review)
    }

    @Test fun library_shortcuts_fire() {
        var favorites = false
        var videos = false
        var trash = false
        rule.setContent {
            MemoriaTheme { Surface {
                LibraryContent(library, onOpenFavorites = { favorites = true }, onOpenVideos = { videos = true }, onOpenTrash = { trash = true })
            } }
        }

        rule.onNodeWithText("Favorites").performScrollTo().performClick()
        assertTrue(favorites)
        rule.onNodeWithText("Videos").performScrollTo().performClick()
        assertTrue(videos)
        rule.onNodeWithText("Trash").performScrollTo().performClick()
        assertTrue(trash)
    }

    @Test fun settings_star_fires() {
        var star = 0
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = true, allowed = true, hidden = 0, version = "0.1", onStar = { star++ }) } } }

        rule.onNodeWithText("Star on GitHub").performScrollTo().performClick()
        assertEquals(1, star)
    }

    @Test fun settings_devTools_fires() {
        var dev = false
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", onDev = { dev = true }) } } }

        rule.onNodeWithText("Dev tools").performScrollTo().performClick()
        assertTrue(dev)
    }

    @Test fun settings_modelsMissing_downloadFires() {
        var download = false
        rule.setContent {
            MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Missing, onDownload = { download = true }) } }
        }

        rule.onNodeWithText("Not downloaded · 425 MB").assertIsDisplayed()
        rule.onNodeWithText("Download").performClick()
        assertTrue(download)
    }

    @Test fun settings_newModelMissing_countsTheFilesHere() {
        var download = false
        rule.setContent {
            MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Missing, modelsDone = 176_748_304, onDownload = { download = true }) } }
        }

        rule.onNodeWithText("Not downloaded · 169 of", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Download").performClick()
        assertTrue(download)
    }

    @Test fun settings_modelsDownloading_cancelFires() {
        var cancel = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Downloading, modelsDone = 77_594_624, onCancelDownload = { cancel = true })
            } }
        }

        rule.onNodeWithText("Downloading · 74 of", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        assertTrue(cancel)
    }

    @Test fun settings_modelsStopped_retryDownloads() {
        var download = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Stopped, modelsDone = 77_594_624, onDownload = { download = true })
            } }
        }

        rule.onNodeWithText("Stopped · 74 of", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Retry").performClick()
        assertTrue(download)
    }

    @Test fun settings_modelsReady_hasNoDownloadButton() {
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Ready) } } }

        rule.onNodeWithText("Ready · ", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test fun settings_withoutOnDev_hasNoDeveloperSection() {
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1") } } }

        rule.onNodeWithText("Developer").assertDoesNotExist()
        rule.onNodeWithText("Dev tools").assertDoesNotExist()
    }

    @Test fun settings_aboutRow_opensLicenses() {
        var licenses = false
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", onLicenses = { licenses = true }) } } }

        rule.onNodeWithText("Memoria Photo 0.1").performScrollTo().performClick()
        assertTrue(licenses)
    }

    @Test fun settings_updateChecking_checkIsOff() {
        rule.setContent {
            MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0", update = Updates.State(Updates.Status.Checking)) } }
        }

        rule.onNodeWithText("Checking…").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Check").assertIsNotEnabled()
    }

    @Test fun settings_updateNew_updateFires_rowOpensPage() {
        var update = false
        var page = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(
                    coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0",
                    update = Updates.State(Updates.Status.New, "0.3.0", 102_760_448), onUpdate = { update = true }, onReleasePage = { page = true },
                )
            } }
        }

        rule.onNodeWithText("0.3.0 · 98 MB · What's new").performScrollTo().performClick()
        assertTrue(page)
        rule.onNodeWithText("Update").performClick()
        assertTrue(update)
    }

    @Test fun settings_updateDownloading_cancelFires() {
        var cancel = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(
                    coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0",
                    update = Updates.State(Updates.Status.Downloading, "0.3.0", 102_760_448, 42_991_616), onCancelUpdate = { cancel = true },
                )
            } }
        }

        rule.onNodeWithText("Downloading · 41 of 98 MB").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        assertTrue(cancel)
    }

    @Test fun settings_updateStopped_retryDownloads() {
        var update = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(
                    coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0",
                    update = Updates.State(Updates.Status.Stopped, "0.3.0", 102_760_448), onUpdate = { update = true },
                )
            } }
        }

        rule.onNodeWithText("Stopped · 98 MB").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Retry").performClick()
        assertTrue(update)
    }

    @Test fun settings_updateReady_installFires() {
        var install = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(
                    coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0",
                    update = Updates.State(Updates.Status.Ready, "0.3.0", 102_760_448, 102_760_448), onInstall = { install = true },
                )
            } }
        }

        rule.onNodeWithText("0.3.0 downloaded · What's new").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Install").performClick()
        assertTrue(install)
    }

    @Test fun settings_updateSwitch_turnsOff() {
        var auto: Boolean? = null
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0", update = Updates.State(Updates.Status.UpToDate), onAutoUpdate = { auto = it })
            } }
        }

        rule.onNodeWithText("Check for updates").performScrollTo().performClick()
        assertEquals(false, auto)
    }

    @Test fun settings_withoutUpdate_hasNoUpdateRows() {
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0") } } }

        rule.onNodeWithText("Updates").assertDoesNotExist()
        rule.onNodeWithText("Check for updates").assertDoesNotExist()
    }

    @Test fun licenses_onlyTheFullTextsRowFires() {
        var back = false
        var texts = 0
        rule.setContent { MemoriaTheme { Surface { LicensesContent(onBack = { back = true }, onFullTexts = { texts++ }) } } }

        rule.onNodeWithContentDescription("Back").performClick()
        assertTrue(back)
        rule.onNodeWithText("GeoNames").performClick()
        rule.onNodeWithText("LiteRT").performClick()
        assertEquals(0, texts)
        rule.onNodeWithText("Full license texts").performScrollTo().performClick()
        assertEquals(1, texts)
    }

    @Test fun devTools_rows_fireTheirCallbacks() {
        var cpu = false
        var gpu = false
        var folder = false
        var media = false
        var back = false
        rule.setContent {
            MemoriaTheme { Surface {
                DevToolsContent(
                    busy = false, numbers = null, log = "Index SUCCEEDED",
                    onBack = { back = true }, onRunCpu = { cpu = true }, onRunGpu = { gpu = true }, onIndexTest = { folder = true },
                    onCheckMedia = { media = true },
                )
            } }
        }

        rule.onNodeWithText("Run on CPU").performClick()
        assertTrue(cpu)
        rule.onNodeWithText("Run on GPU").performClick()
        assertTrue(gpu)
        rule.onNodeWithText("Index test folder").performClick()
        assertTrue(folder)
        rule.onNodeWithText("Check media files").performClick()
        assertTrue(media)
        rule.onNodeWithContentDescription("Back").performClick()
        assertTrue(back)
    }

    @Test fun devTools_deleteModels_asksFirst() {
        var deleted = 0
        rule.setContent { MemoriaTheme { Surface { DevToolsContent(busy = false, numbers = null, log = "", onDeleteModels = { deleted++ }) } } }

        rule.onNodeWithText("Delete models").performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(0, deleted)
        rule.onNodeWithText("Delete models").performClick()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(1, deleted)
    }

    @Test fun devTools_noModelsOrBusy_deleteDoesNothing() {
        var models by mutableStateOf(0L)
        var busy by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { DevToolsContent(busy = busy, numbers = null, log = "", models = models) } } }

        rule.onNodeWithText("No models on this phone").performClick()
        rule.onNodeWithText("Delete local models?").assertDoesNotExist()
        models = Models.TOTAL
        busy = true
        rule.onNodeWithText("Delete models").performClick()
        rule.onNodeWithText("Delete local models?").assertDoesNotExist()
    }

    @Test fun devTools_busy_runRowsDoNothing_indexStillWorks() {
        var cpu = false
        var gpu = false
        var folder = false
        var media = false
        rule.setContent {
            MemoriaTheme { Surface {
                DevToolsContent(
                    busy = true, numbers = null, log = "",
                    onRunCpu = { cpu = true }, onRunGpu = { gpu = true }, onIndexTest = { folder = true },
                    onCheckMedia = { media = true },
                )
            } }
        }

        rule.onNodeWithText("Run on CPU").performClick()
        rule.onNodeWithText("Run on GPU").performClick()
        rule.onNodeWithText("Check media files").performClick()
        assertFalse(cpu)
        assertFalse(gpu)
        assertFalse(media)
        rule.onNodeWithText("Index test folder").performClick()
        assertTrue(folder)
    }

    @Test fun settings_indexPause_fires() {
        var pause = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", indexing = true, indexed = 3, onPauseIndex = { pause = true })
            } }
        }

        rule.onNodeWithText("Pause").performClick()
        assertTrue(pause)
    }

    @Test fun settings_indexResume_fires() {
        var resume = false
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", paused = true, indexed = 3, onResumeIndex = { resume = true })
            } }
        }

        rule.onNodeWithText("Resume").performClick()
        assertTrue(resume)
    }

    // --- Month slider --------------------------------------------------------------------------

    /** Hidden at the top, fades in when the grid scrolls, and fades out 2 s after the scroll stops. */
    @Test fun monthSlider_showsOnScroll_hidesTwoSecondsAfterStop() {
        val months = (0 until 6).map { (it * 13) to "Month $it" } // a heading plus 12 tiles each
        rule.setContent {
            MemoriaTheme { Surface {
                val grid = rememberLazyGridState()
                MonthSliderBox(grid, months) {
                    LazyVerticalGrid(GridCells.Fixed(4), Modifier.testTag("grid"), state = grid) {
                        months.forEach { (_, m) ->
                            stickyHeader { Text(m) }
                            items(12) { Text("$m $it", Modifier.height(80.dp)) }
                        }
                    }
                }
            } }
        }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("monthRail").assertDoesNotExist()
        rule.onNodeWithTag("grid").performScrollToIndex(30)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertExists()
        rule.mainClock.advanceTimeBy(1000) // 1.5 s after the stop: still there
        rule.onNodeWithTag("monthRail").assertExists()
        rule.mainClock.advanceTimeBy(1200) // 2.7 s: the 2 s wait and the fade are over
        rule.onNodeWithTag("monthRail").assertDoesNotExist()
    }

    /** A header above the months (Person): resting inside it keeps the slider hidden; it shows once the months have started. */
    @Test fun monthSlider_headerAbove_hiddenUntilTheMonthsStart() {
        val months = (0 until 6).map { (3 + it * 13) to "Month $it" } // 3 header items, then a heading plus 12 tiles each
        rule.setContent {
            MemoriaTheme { Surface {
                val grid = rememberLazyGridState()
                MonthSliderBox(grid, months) {
                    LazyVerticalGrid(GridCells.Fixed(4), Modifier.testTag("grid"), state = grid) {
                        items(3, span = { GridItemSpan(maxLineSpan) }) { Text("header $it", Modifier.height(80.dp)) }
                        months.forEach { (_, m) ->
                            stickyHeader { Text(m) }
                            items(12) { Text("$m $it", Modifier.height(80.dp)) }
                        }
                    }
                }
            } }
        }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("grid").performScrollToIndex(2)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertDoesNotExist()
        rule.onNodeWithTag("grid").performScrollToIndex(20)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertExists()
    }

    /** At the end of the list the knob sits on the rail's bottom end, even when the last months are shorter than the screen. */
    @Test fun monthSlider_atTheEnd_knobReachesTheRailBottom() {
        val months = (0 until 6).map { (it * 13) to "Month $it" } // a heading plus 12 tiles each
        rule.setContent {
            MemoriaTheme { Surface {
                val grid = rememberLazyGridState()
                MonthSliderBox(grid, months) {
                    LazyVerticalGrid(GridCells.Fixed(4), Modifier.testTag("grid"), state = grid) {
                        months.forEach { (_, m) ->
                            stickyHeader { Text(m) }
                            items(12) { Text("$m $it", Modifier.height(80.dp)) }
                        }
                    }
                }
            } }
        }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("grid").performScrollToIndex(77)
        rule.mainClock.advanceTimeBy(500)
        val rail = rule.onNodeWithTag("monthRail").getUnclippedBoundsInRoot()
        val knob = rule.onNodeWithTag("monthKnob").getUnclippedBoundsInRoot()
        assertEquals(rail.bottom.value, (knob.top.value + knob.bottom.value) / 2, 1f)
    }

    /** One month has nothing to jump to: the slider never shows, however far the grid scrolls. */
    @Test fun monthSlider_oneMonth_neverShows() {
        val months = listOf(0 to "Month 0")
        rule.setContent {
            MemoriaTheme { Surface {
                val grid = rememberLazyGridState()
                MonthSliderBox(grid, months) {
                    LazyVerticalGrid(GridCells.Fixed(4), Modifier.testTag("grid"), state = grid) {
                        stickyHeader { Text("Month 0") }
                        items(40) { Text("Month 0 $it", Modifier.height(80.dp)) }
                    }
                }
            } }
        }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("grid").performScrollToIndex(30)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertDoesNotExist()
    }

    /** Two months are a short scroll: no slider either. */
    @Test fun monthSlider_twoMonths_neverShows() {
        val months = listOf(0 to "Month 0", 41 to "Month 1")
        rule.setContent {
            MemoriaTheme { Surface {
                val grid = rememberLazyGridState()
                MonthSliderBox(grid, months) {
                    LazyVerticalGrid(GridCells.Fixed(4), Modifier.testTag("grid"), state = grid) {
                        months.forEach { (_, m) ->
                            stickyHeader { Text(m) }
                            items(40) { Text("$m $it", Modifier.height(80.dp)) }
                        }
                    }
                }
            } }
        }
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("grid").performScrollToIndex(60)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("monthRail").assertDoesNotExist()
    }

    // --- Covers: no tag over the picture ---------------------------------------------------------

    @Test fun coverTile_motionPhoto_showsNoMotionIcon() {
        val motion = tile(1).copy(motion = true)
        rule.setContent { MemoriaTheme { Surface { CoverTile(motion, "Paris", "12") } } }

        rule.onAllNodesWithContentDescription("Motion photo").assertCountEquals(0)
    }

    @Test fun thumb_motionPhoto_showsMotionIcon() {
        val motion = tile(1).copy(motion = true)
        rule.setContent { MemoriaTheme { Surface { Thumb(motion, Modifier) } } }

        rule.onAllNodesWithContentDescription("Motion photo").assertCountEquals(1)
    }
}
