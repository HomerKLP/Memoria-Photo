package app.memoria

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onFirst
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import app.memoria.data.Album
import app.memoria.data.Category
import app.memoria.data.FaceVec
import app.memoria.data.Header
import app.memoria.data.LibraryData
import app.memoria.data.MediaCheckReport
import app.memoria.data.MediaCheckResult
import app.memoria.data.MediaCheckState
import app.memoria.data.MoveTarget
import app.memoria.data.PeopleData
import app.memoria.data.Person
import app.memoria.data.PhotoKind
import app.memoria.data.Place
import app.memoria.data.Tile
import app.memoria.data.Visit
import app.memoria.data.TimelineItem
import app.memoria.data.Trashed
import app.memoria.data.VaultItem
import app.memoria.data.Videos
import app.memoria.ml.Models
import app.memoria.ui.albums.AlbumContent
import app.memoria.ui.albums.AlbumsContent
import app.memoria.ui.albums.MoveToAlbumContent
import app.memoria.ui.albums.NewAlbumContent
import app.memoria.ui.albums.VideosContent
import app.memoria.ui.categories.CategoriesContent
import app.memoria.ui.common.ActionBar
import app.memoria.ui.common.BottomBar
import app.memoria.ui.common.Filter
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.common.MonthHeading
import app.memoria.ui.common.MonthSlider
import app.memoria.ui.common.SelectBar
import app.memoria.ui.common.Tabs
import app.memoria.ui.common.ThemeMode
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.monthHeadingHeight
import app.memoria.ui.library.LibraryContent
import app.memoria.ui.library.LibraryUiState
import app.memoria.ui.library.SectionHead
import app.memoria.ui.people.ChangeCoverContent
import app.memoria.ui.people.HelpRecognizeContent
import app.memoria.ui.people.MergeContent
import app.memoria.ui.people.NamePersonContent
import app.memoria.ui.people.PeopleContent
import app.memoria.ui.people.PersonDetail
import app.memoria.ui.people.UnmergeContent
import app.memoria.ui.people.WhoIsThisContent
import app.memoria.ui.photos.ClusterContent
import app.memoria.data.ClusterView
import app.memoria.ui.photos.Favorites
import app.memoria.ui.photos.FavoritesContent
import app.memoria.ui.photos.PhotoSelection
import app.memoria.ui.photos.PhotosContent
import app.memoria.ui.photos.Pick
import app.memoria.ui.photos.TrashContent
import app.memoria.ui.photos.ZoomLevel
import app.memoria.ui.places.PlaceContent
import app.memoria.ui.places.PlacesContent
import app.memoria.ui.search.Hit
import app.memoria.ui.search.HitKind
import app.memoria.ui.search.SearchContent
import app.memoria.ui.search.SearchData
import app.memoria.ui.settings.DevNumbers
import app.memoria.ui.settings.DevToolsContent
import app.memoria.ui.settings.LicensesContent
import app.memoria.ui.settings.SettingsContent
import app.memoria.ui.settings.SkipContent
import app.memoria.ui.vault.LockedContent
import app.memoria.ui.viewer.DetailsContent
import app.memoria.ui.viewer.PhotoInfo
import app.memoria.ui.viewer.PlayerBar
import app.memoria.ui.viewer.VideoBox
import app.memoria.ui.viewer.ViewerChrome
import kotlinx.coroutines.runBlocking
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The layout rule from AGENTS.md as a machine check: when something appears, hides, loads or
 * scrolls, nothing else on screen may move. Each test renders one state, notes an anchor's bounds,
 * switches state, and asserts the anchor did not move.
 *
 * This runs on a device or emulator (./gradlew :app:connectedStandardDebugAndroidTest). Use a 360 dp wide
 * image, the mockup's width.
 */
class LayoutJumpTest {

    @get:Rule val rule = createComposeRule()

    private fun SemanticsNodeInteraction.top(): Dp = getUnclippedBoundsInRoot().top
    private fun SemanticsNodeInteraction.width(): Dp = getUnclippedBoundsInRoot().let { it.right - it.left }
    private fun SemanticsNodeInteraction.height(): Dp = getUnclippedBoundsInRoot().let { it.bottom - it.top }
    private fun SemanticsNodeInteraction.bottom(): Dp = getUnclippedBoundsInRoot().bottom

    /** The tab screen's bottom bar as MainActivity builds it: four actions in the Select bar. */
    @androidx.compose.runtime.Composable
    private fun TestBottomBar(selecting: Boolean) = Box(Modifier.fillMaxSize()) {
        BottomBar(
            selecting,
            selectBar = { SelectBar(favorite = false, onShare = {}, onFavorite = {}, onDelete = {}, onLock = {}, modifier = Modifier.testTag("selectBar")) },
            tabs = { Tabs({ 0f }, {}, {}, Modifier.testTag("tabs")) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    private fun assertSame(name: String, before: Dp, after: Dp) =
        assertEquals("$name moved", before.value, after.value, 0.5f)

    // --- fakes ---------------------------------------------------------------------------------

    private fun face(id: Long, quality: Float = 0.9f) =
        FaceVec(id, id, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), quality, PhotoKind.camera, null)

    private fun tile(id: Long) = Tile(id, Uri.parse("content://media/external/images/media/$id"), 0L, null)
    private fun videoTile(id: Long) = Tile(id, Uri.parse("content://media/external/video/media/$id"), 0L, 42_000L)

    private fun videoFace(id: Long) = FaceVec(id, id, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), 0.9f, PhotoKind.video, null)

    /** [named] false: every person has no name, the case that used to shrink the row. [people] overrides the row (empty = the "No people yet" case). */
    private fun library(
        named: Boolean = true,
        people: List<Person>? = null,
        places: List<Place> = emptyList(),
        categories: List<Category> = emptyList(),
        unsure: List<FaceVec> = listOf(face(101, 0.3f), face(102, 0.3f)),
    ): LibraryUiState {
        val faces = (1L..4L).map { i ->
            val f = face(i)
            Person(listOf(f), f, i, if (named) "Person $i" else null)
        }
        return LibraryUiState(people ?: faces, unsure, LibraryData(
            albums = listOf("Camera", "Screenshots", "Telegram").mapIndexed { i, n -> Album(i.toLong(), n, listOf(tile(i.toLong()))) },
            favorites = 38,
            videos = 211,
            trash = 7,
            places = places,
            categories = categories,
        ))
    }

    private val trashed = (1L..9L).map { Trashed(tile(it), daysLeft = (it % 30).toInt()) }

    // --- tests ---------------------------------------------------------------------------------

    /** Library models card (mockup Library): missing, downloading and stopped keep the card, its button and Albums below in place. */
    @Test fun library_modelsCardStates_rowsStayPut() {
        var status by mutableStateOf(Models.Status.Missing)
        rule.setContent {
            MemoriaTheme { Surface {
                LibraryContent(library(people = emptyList(), unsure = emptyList()), models = status, modelsDone = 77_594_624)
            } }
        }

        val albumsBefore = rule.onNodeWithText("Albums").top()
        val cardBefore = rule.onNodeWithTag("modelsCard").height()
        val actionBefore = rule.onNodeWithTag("modelsCardAction").width()
        val barBefore = rule.onNodeWithTag("modelsCardBar").width()
        for (s in listOf(Models.Status.Downloading, Models.Status.Stopped, Models.Status.Missing)) {
            rule.runOnIdle { status = s }
            assertSame("Albums ($s)", albumsBefore, rule.onNodeWithText("Albums").top())
            assertSame("models card ($s)", cardBefore, rule.onNodeWithTag("modelsCard").height())
            assertSame("Settings button ($s)", actionBefore, rule.onNodeWithTag("modelsCardAction").width())
            assertSame("progress bar ($s)", barBefore, rule.onNodeWithTag("modelsCardBar").width())
        }
    }

    @Test fun library_loadingToLoaded_albumsHeaderStaysPut() {
        var data by mutableStateOf<LibraryUiState?>(null)
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val before = rule.onNodeWithText("Albums").top()
        rule.runOnIdle { data = library() }
        assertSame("Albums header", before, rule.onNodeWithText("Albums").top())
    }

    /** Scan row (mockup Settings): running, paused, cooling and done keep the row and the rows below in place. */
    @Test fun settings_faceSearchStates_rowsStayPut() {
        var state by mutableStateOf("running")
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(
                    coolWhenHot = false, allowed = false, hidden = 2, version = "0.1",
                    indexing = state != "done" && state != "paused", cooling = state == "cooling", paused = state == "paused", indexed = 412, total = 1706,
                )
            } }
        }

        val searchBefore = rule.onNodeWithText("Scan").top()
        val modeBefore = rule.onNodeWithText("Scan mode").top()
        val barBefore = rule.onNodeWithTag("indexBar").width()
        val actionBefore = rule.onNodeWithTag("indexAction").width()
        for (s in listOf("paused", "cooling", "done")) {
            rule.runOnIdle { state = s }
            assertSame("Scan ($s)", searchBefore, rule.onNodeWithText("Scan").top())
            assertSame("Scan mode ($s)", modeBefore, rule.onNodeWithText("Scan mode").top())
            if (s != "done") {
                assertSame("progress bar ($s)", barBefore, rule.onNodeWithTag("indexBar").width())
                assertSame("Pause/Resume ($s)", actionBefore, rule.onNodeWithTag("indexAction").width())
            }
        }
    }

    @Test fun settings_countLoadedAndAllowed_rowsBelowStayPut() {
        var hidden by mutableStateOf<Int?>(null)
        var allowed by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = allowed, hidden = hidden, version = "0.1") } } }

        val foldersBefore = rule.onNodeWithText("Folders to skip").top()
        val exportBefore = rule.onNodeWithText("Export face data").top()
        rule.runOnIdle { hidden = 2; allowed = true }
        assertSame("Folders to skip", foldersBefore, rule.onNodeWithText("Folders to skip").top())
        assertSame("Export face data", exportBefore, rule.onNodeWithText("Export face data").top())
    }

    // Settings > Theme: a pick slides the highlight in the top bar; the bar and the rows stay put
    @Test fun settings_themePick_barAndRowsStayPut() {
        var theme by mutableStateOf(ThemeMode.System)
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", theme = theme, onTheme = { theme = it }) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val modelsBefore = rule.onNodeWithText("Models").top()
        rule.onNodeWithContentDescription("Dark").performClick()
        rule.waitForIdle()
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("Models", modelsBefore, rule.onNodeWithText("Models").top())
    }

    // Media management turned on in Android's settings: the row's line changes, the rows below stay
    @Test fun settings_mediaOnOff_rowsBelowStayPut() {
        var media by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", media = media) } } }

        val hiddenBefore = rule.onNodeWithText("Hidden people & pets").top()
        rule.runOnIdle { media = true }
        rule.onNodeWithText("On · Memoria asks instead of Android").assertExists()
        assertSame("Hidden people & pets", hiddenBefore, rule.onNodeWithText("Hidden people & pets").top())
    }

    /** Models row (mockup "Models"): every state keeps the row, its button width, its bar and the rows below in place. */
    @Test fun settings_modelsStates_rowsStayPut() {
        var status by mutableStateOf(Models.Status.Missing)
        rule.setContent {
            MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = status, modelsDone = 77_594_624) } }
        }

        val modelsBefore = rule.onNodeWithText("Models").top()
        val searchBefore = rule.onNodeWithText("Scan").top()
        val exportBefore = rule.onNodeWithText("Export face data").top()
        val actionBefore = rule.onNodeWithTag("modelsAction").width()
        rule.runOnIdle { status = Models.Status.Downloading }
        val barBefore = rule.onNodeWithTag("modelsBar").width()
        for (s in listOf(Models.Status.Stopped, Models.Status.Ready, Models.Status.Missing)) {
            rule.runOnIdle { status = s }
            assertSame("Models ($s)", modelsBefore, rule.onNodeWithText("Models").top())
            assertSame("Scan ($s)", searchBefore, rule.onNodeWithText("Scan").top())
            assertSame("Export face data ($s)", exportBefore, rule.onNodeWithText("Export face data").top())
            if (s != Models.Status.Ready) assertSame("Download/Cancel/Retry ($s)", actionBefore, rule.onNodeWithTag("modelsAction").width())
            if (s == Models.Status.Stopped) assertSame("progress bar ($s)", barBefore, rule.onNodeWithTag("modelsBar").width())
        }
    }

    /** Updates row (mockup "Updates"): every state keeps the row, its button width and the switch below in place. */
    @Test fun settings_updateStates_rowsStayPut() {
        var status by mutableStateOf(Updates.Status.UpToDate)
        rule.setContent {
            MemoriaTheme { Surface {
                SettingsContent(
                    coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0",
                    update = Updates.State(status, "0.3.0", 102_760_448, 42_991_616, System.currentTimeMillis()),
                )
            } }
        }

        val updatesBefore = rule.onNodeWithText("Updates").top()
        val switchBefore = rule.onNodeWithText("Check for updates").top()
        val actionBefore = rule.onNodeWithTag("updateAction").width()
        for (s in Updates.Status.entries) {
            rule.runOnIdle { status = s }
            assertSame("Updates ($s)", updatesBefore, rule.onNodeWithText("Updates").top())
            assertSame("Check for updates ($s)", switchBefore, rule.onNodeWithText("Check for updates").top())
            assertSame("Check/Update/Cancel/Retry/Install ($s)", actionBefore, rule.onNodeWithTag("updateAction").width())
        }
    }

    @Test fun licenses_longestInfoLine_isOneLineLikeTheShortest() {
        rule.setContent { MemoriaTheme { Surface { LicensesContent() } } }

        val short = rule.onNodeWithText("GPL-3.0").height()
        val geo = rule.onNodeWithText("Town names, towns of 1,000+ only · CC BY 4.0").height()
        val reorder = rule.onNodeWithText("Drag to reorder lists · Apache 2.0").height()
        assertSame("GeoNames info line", short, geo)
        assertSame("Reorderable info line", short, reorder)
    }

    @Test fun devTools_numbersLoaded_logStaysPut() {
        var numbers by mutableStateOf<DevNumbers?>(null)
        rule.setContent { MemoriaTheme { Surface { DevToolsContent(busy = false, numbers = numbers, log = "Index SUCCEEDED") } } }

        val logBefore = rule.onNodeWithText("LOG").top()
        rule.runOnIdle { numbers = DevNumbers(1402, 180, 124, 2870, 685, 9, 33, 2, 1480, 226) }
        assertSame("Log head", logBefore, rule.onNodeWithText("LOG").top())
    }

    /** The log window has a fixed height: 50 new lines scroll inside it. */
    @Test fun devTools_logTail_windowKeepsItsHeight() {
        var log by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { DevToolsContent(busy = false, numbers = null, log = log) } } }

        val before = rule.onNodeWithTag("devLog").getUnclippedBoundsInRoot()
        rule.runOnIdle { log = (1..50).joinToString("\n") { "00:13:$it I line $it" } }
        assertEquals("log window", before, rule.onNodeWithTag("devLog").getUnclippedBoundsInRoot())
    }

    /** Delete models changes the row's second line only, so Index below it stays. */
    @Test fun devTools_modelsDeleted_rowsStayPut() {
        var models by mutableStateOf(Models.TOTAL)
        rule.setContent { MemoriaTheme { Surface { DevToolsContent(busy = false, numbers = null, log = "", models = models) } } }

        val folderBefore = rule.onNodeWithText("Index test folder").top()
        rule.runOnIdle { models = 0L }
        rule.onNodeWithText("No models on this phone").assertExists()
        assertSame("Index test folder", folderBefore, rule.onNodeWithText("Index test folder").top())
    }

    @Test fun devTools_busy_rowsStayPut() {
        var busy by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { DevToolsContent(busy = busy, numbers = null, log = "") } } }

        val folderBefore = rule.onNodeWithText("Index test folder").top()
        val cpuBefore = rule.onNodeWithText("Run on CPU").top()
        rule.runOnIdle { busy = true }
        assertSame("Index test folder", folderBefore, rule.onNodeWithText("Index test folder").top())
        assertSame("Run on CPU", cpuBefore, rule.onNodeWithText("Run on CPU").top())
    }

    /** The media block's three lines are always there, so Numbers and Log never move as it runs and ends. */
    @Test fun devTools_mediaCheck_linesKeepTheirPlace() {
        var media by mutableStateOf<MediaCheckState?>(null)
        rule.setContent { MemoriaTheme { Surface { DevToolsContent(busy = false, numbers = null, log = "", media = media) } } }

        val numbersBefore = rule.onNodeWithText("NUMBERS").top()
        rule.runOnIdle { media = MediaCheckState(23, 55) }
        assertSame("Numbers head while checking", numbersBefore, rule.onNodeWithText("NUMBERS").top())
        rule.runOnIdle { media = MediaCheckState(55, 55, MediaCheckReport(listOf(MediaCheckResult("a.mp4", "fail")), emptyList(), 61_000)) }
        assertSame("Numbers head after the result", numbersBefore, rule.onNodeWithText("NUMBERS").top())
    }

    @Test fun library_emptyToPeople_peopleRowStaysSameHeight() {
        var data by mutableStateOf(library(people = emptyList()))
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val before = rule.onNodeWithTag("peopleRow").height()
        rule.runOnIdle { data = library() }
        assertSame("People row height", before, rule.onNodeWithTag("peopleRow").height())
    }

    /** Every row loading to loaded (grey covers, tiles and circles to the real ones): nothing below the rows moves. */
    @Test fun library_loadingToLoaded_shortcutsStayPut() {
        var data by mutableStateOf<LibraryUiState?>(null)
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val before = rule.onNodeWithText("Favorites").top()
        rule.runOnIdle { data = library(places = listOf(Place(1, "Riverton", listOf(tile(1)))), categories = listOf(Category("pet", "Pets", emptyList(), tile(1), listOf(tile(1))))) }
        assertSame("Favorites", before, rule.onNodeWithText("Favorites").top())
    }

    /** Rows scrolled to their end, where the shorter round arrow shows: no row changes height (mockup "Library, rows at their end"). */
    @Test fun library_rowsAtTheirEnd_shortcutsStayPut() {
        val tiles = listOf(tile(1))
        val data = library(places = (1..4).map { Place(it, "Town $it", tiles) }, categories = (1..4).map { Category("c$it", "Category $it", emptyList(), tile(1), tiles) })
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val favorites = rule.onNodeWithText("Favorites").top()
        val places = rule.onNodeWithText("Places").top()
        for (row in listOf("albumRow", "placeRow", "categoryRow")) rule.onNodeWithTag(row).performScrollToNode(hasTestTag("rowEnd"))
        assertSame("Places", places, rule.onNodeWithText("Places").top())
        assertSame("Favorites", favorites, rule.onNodeWithText("Favorites").top())
    }

    @Test fun library_placesArriving_shortcutsStayPut() {
        var data by mutableStateOf(library())
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        // one town: the row keeps its height with fewer than 3 tiles
        val before = rule.onNodeWithText("Favorites").top()
        rule.runOnIdle { data = library(places = listOf(Place(1, "Riverton", listOf(tile(1))))) }
        assertSame("Favorites", before, rule.onNodeWithText("Favorites").top())
    }

    @Test fun library_categoriesArriving_shortcutsStayPut() {
        var data by mutableStateOf(library())
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        // one category: the row keeps its height with fewer than 3 tiles
        val before = rule.onNodeWithText("Favorites").top()
        rule.runOnIdle { data = library(categories = listOf(Category("pet", "Pets", emptyList(), tile(1), listOf(tile(1))))) }
        assertSame("Favorites", before, rule.onNodeWithText("Favorites").top())
    }

    /** Help recognize card: 3 faces down to 1, the text keeps its place. */
    @Test fun library_fewerUnsureFaces_reviewTextStaysPut() {
        var data by mutableStateOf(library(unsure = listOf(face(101, 0.3f), face(102, 0.3f), face(103, 0.3f))))
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val before = rule.onNodeWithText("Help recognize").getUnclippedBoundsInRoot().left
        rule.runOnIdle { data = library(unsure = listOf(face(101, 0.3f))) }
        assertSame("Help recognize", before, rule.onNodeWithText("Help recognize").getUnclippedBoundsInRoot().left)
    }

    /** Folders to skip: a check comes and goes in its own slot, so the count and the rows below stay put. */
    @Test fun skip_checking_rowsStayPut() {
        val albums = listOf(Album(1, "Camera", listOf(tile(1))), Album(2, "WhatsApp", listOf(tile(2))), Album(3, "Telegram", listOf(tile(3))))
        var skipped by mutableStateOf(setOf<Long>())
        rule.setContent { MemoriaTheme { Surface { SkipContent(albums, skipped) } } }

        val countBefore = rule.onNodeWithText("WhatsApp").getUnclippedBoundsInRoot()
        val belowBefore = rule.onNodeWithText("Telegram").top()
        rule.runOnIdle { skipped = setOf(2L) }
        assertSame("WhatsApp row height", countBefore.bottom - countBefore.top, rule.onNodeWithText("WhatsApp").height())
        assertSame("Telegram", belowBefore, rule.onNodeWithText("Telegram").top())
    }

    @Test fun library_loadingToEmpty_peopleRowStaysSameHeight() {
        var data by mutableStateOf<LibraryUiState?>(null)
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val before = rule.onNodeWithTag("peopleRow").height()
        rule.runOnIdle { data = library(people = emptyList()) }
        assertSame("People row height", before, rule.onNodeWithTag("peopleRow").height())
    }

    /** A drag on People moves the first person back: a row at its start stays there instead of following them to the end. */
    @Test fun library_firstPersonMoved_rowStaysAtStart() {
        val people = (1L..8L).map { i -> face(i).let { Person(listOf(it), it, i, "Person $i") } }
        var data by mutableStateOf(library(people = people))
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val start = rule.onNodeWithText("Person 1").getUnclippedBoundsInRoot().left
        rule.runOnIdle { data = library(people = people.drop(1) + people.first()) }
        assertSame("Person 2", start, rule.onNodeWithText("Person 2").getUnclippedBoundsInRoot().left)
    }

    @Test fun library_unnamedPeople_rowStaysSameHeight() {
        var data by mutableStateOf(library(named = true))
        rule.setContent { MemoriaTheme { Surface { LibraryContent(data) } } }

        val before = rule.onNodeWithTag("peopleRow").height()
        rule.runOnIdle { data = library(named = false) }
        assertSame("People row height", before, rule.onNodeWithTag("peopleRow").height())
    }

    @Test fun trash_selecting_keepsTopAndHeader() {
        var selected by mutableStateOf(emptySet<Long>())
        rule.setContent { MemoriaTheme { Surface { TrashContent(trashed, selected = selected) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val noteBefore = rule.onNodeWithText("Items are deleted for good after 30 days").top()
        rule.runOnIdle { selected = setOf(2L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("note top", noteBefore, rule.onNodeWithText("Items are deleted for good after 30 days").top())
    }

    @Test fun locked_selecting_keepsTopAndGrid() {
        val items = listOf(
            VaultItem(1, "IMG_1.jpg", "image/jpeg", 1, 1, 3_000_000, 4000, 3000, null, "DCIM/Camera/"),
            VaultItem(2, "VID_1.mp4", "video/mp4", 2, 2, 9_000_000, 1920, 1080, 42_000, "DCIM/Camera/"),
            VaultItem(3, "IMG_3.jpg", "image/jpeg", 3, 3, 1_500_000, 1080, 1080, null, "Pictures/Memoria/"),
        )
        var selected by mutableStateOf(emptySet<Long>())
        rule.setContent { MemoriaTheme { Surface { LockedContent(items, selected = selected) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val firstBefore = rule.onNodeWithTag("vault-1").top()
        val gridBefore = rule.onNodeWithTag("lockedGrid").height()
        rule.runOnIdle { selected = setOf(-1L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("first tile top", firstBefore, rule.onNodeWithTag("vault-1").top())
        // the Select bar floats over the grid (mockup "Locked folder, selecting"), so the grid keeps its height
        assertSame("grid height", gridBefore, rule.onNodeWithTag("lockedGrid").height())
    }

    // Back from Settings with a lock set, the no-lock screen gives way to the phone's sheet: the bar stays put
    @Test fun locked_noLock_keepsTopBar() {
        var noLock by mutableStateOf(true)
        rule.setContent { MemoriaTheme { Surface { LockedContent(emptyList(), ready = false, noLock = noLock) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val titleBefore = rule.onNodeWithText("Locked folder").top()
        rule.runOnIdle { noLock = false }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("title top", titleBefore, rule.onNodeWithText("Locked folder").top())
    }

    @Test fun topBar_emptySubtitle_keepsHeight() {
        var subtitle by mutableStateOf<String?>(null)
        rule.setContent { MemoriaTheme { Surface { Column { TopBar("Trash", subtitle, onBack = {}) } } } }

        val before = rule.onNodeWithTag("topBar").height()
        rule.runOnIdle { subtitle = "7 items" }
        assertSame("top bar height", before, rule.onNodeWithTag("topBar").height())
    }

    // Mockup Settings: a bar with no subtitle has its title on one line with Back
    @Test fun topBar_noSubtitle_centersTitleOnBack() {
        rule.setContent { MemoriaTheme { Surface { Column { TopBar("Settings", "", onBack = {}) } } } }

        val back = rule.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        val title = rule.onNodeWithText("Settings").getUnclippedBoundsInRoot()
        assertSame("title center", (back.top + back.bottom) / 2, (title.top + title.bottom) / 2)
    }

    @Test fun sectionHead_longHint_keepsTitleAndHeight() {
        var hint by mutableStateOf("These faces match Dana")
        rule.setContent { MemoriaTheme { Surface { Column { SectionHead("Faces", hint = hint); Text("anchor") } } } }

        val title = rule.onNodeWithText("Faces").width()
        val below = rule.onNodeWithText("anchor").top()
        rule.runOnIdle { hint = "These faces match " + "W".repeat(40) }
        assertSame("title width", title, rule.onNodeWithText("Faces").width())
        assertSame("below the head", below, rule.onNodeWithText("anchor").top())
    }

    @Test fun topBar_longName_keepsHeight() {
        var name by mutableStateOf("Dana")
        rule.setContent { MemoriaTheme { Surface { Column { TopBar(name, "$name · 7.4 MB", onBack = {}) } } } }

        val before = rule.onNodeWithTag("topBar").height()
        rule.runOnIdle { name = "W".repeat(40) }
        assertSame("top bar height", before, rule.onNodeWithTag("topBar").height())
    }

    /** The name sheet: the typing placeholder must not move the field or the buttons under it. */
    @Test fun namePerson_typingPlaceholder_keepsFieldAndButtonsPut() {
        var text by mutableStateOf("")
        val person = face(1).let { Person(listOf(it), it, 1, null) }
        rule.setContent { MemoriaTheme { Surface { NamePersonContent(person, text, { text = it }, {}, {}) } } }

        val fieldBefore = rule.onNodeWithText("Type a name").top()
        val cancelBefore = rule.onNodeWithText("Cancel").top()
        rule.runOnIdle { text = "Dana" }
        assertSame("name field", fieldBefore, rule.onNodeWithText("Dana").top())
        assertSame("Cancel button", cancelBefore, rule.onNodeWithText("Cancel").top())
    }

    private fun person(id: Long, name: String? = null) = face(id).let { Person(listOf(it), it, id, name) }

    /** Who is this?: a search that hides people must not move the field or the New person row. */
    @Test fun whoIsThis_filtering_keepsFieldAndRowsPut() {
        var text by mutableStateOf("")
        val people = listOf(person(1, "Dana"), person(2, "Arman"), person(3, "Bota"))
        rule.setContent { MemoriaTheme { Surface { WhoIsThisContent(face(9), null, people, text, { text = it }, {}, null, {}) } } }

        val titleBefore = rule.onNodeWithText("Who is this?").top()
        val newBefore = rule.onNodeWithText("New person").top()
        rule.runOnIdle { text = "Arman" }
        assertSame("title", titleBefore, rule.onNodeWithText("Who is this?").top())
        assertSame("New person row", newBefore, rule.onNodeWithText("New person").top())
        rule.runOnIdle { text = "Tom" }
        rule.onNodeWithText("Nothing for \"Tom\"").assertExists()
        assertSame("New person row, no match", newBefore, rule.onNodeWithText("New person").top())
    }

    @Test fun whoIsThis_longTaggedName_keepsFieldPut() {
        var now by mutableStateOf(person(1, "Dana"))
        rule.setContent { MemoriaTheme { Surface { WhoIsThisContent(face(9), now, listOf(person(2, "Arman")), "", {}, {}, null, {}) } } }

        val before = rule.onNodeWithText("Arman").top()
        rule.runOnIdle { now = person(1, "W".repeat(40)) }
        assertSame("Arman row", before, rule.onNodeWithText("Arman").top())
    }

    /** Help recognize: a long name wraps to two lines next to the 88 dp face, so the buttons must not move. */
    @Test fun helpRecognize_longName_keepsButtonsPut() {
        var dana by mutableStateOf(person(1, "Dana"))
        rule.setContent { MemoriaTheme { Surface { HelpRecognizeContent(face(9, 0.3f) to dana, 0, 5, 0, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}) } } }

        val before = rule.onNodeWithText("Yes").top()
        rule.runOnIdle { dana = person(1, "W".repeat(40)) }
        assertSame("Yes button", before, rule.onNodeWithText("Yes").top())
    }

    /** Merge with: the grid is a fixed height, so filtering people must not move the buttons. */
    @Test fun merge_filtering_keepsGridAndButtonsPut() {
        var text by mutableStateOf("")
        val people = listOf(person(2, "Arman"), person(3, "Bota"))
        rule.setContent { MemoriaTheme { Surface { MergeContent(person(1), people, text, { text = it }, null, {}, {}, {}) } } }

        val subtitleBefore = rule.onNodeWithText("Pick the same person, most alike first").top()
        val mergeBefore = rule.onNodeWithText("Merge").top()
        rule.runOnIdle { text = "Bota" }
        assertSame("subtitle", subtitleBefore, rule.onNodeWithText("Pick the same person, most alike first").top())
        assertSame("Merge button", mergeBefore, rule.onNodeWithText("Merge").top())
    }

    /** Change cover: the loaded list replaces the short one and picking adds a ring, but the fixed grid keeps the header and Save put. */
    @Test fun changeCover_listChanges_keepsHeaderAndSavePut() {
        var picked by mutableStateOf<Long?>(null)
        val light = face(1).let { Person((1L..32L).map { i -> face(i) }, it, 1, "Dana") }
        val full = Person(light.faces.filter { it.id != 3L }, light.main, light.id, light.name)
        var person by mutableStateOf(light)
        rule.setContent { MemoriaTheme { Surface { ChangeCoverContent(person, picked, { picked = it }, {}, {}) } } }

        val titleBefore = rule.onNodeWithText("Change cover").top()
        val saveBefore = rule.onNodeWithText("Save").top()
        rule.onNodeWithTag("coverFace-2").assertExists()
        rule.onNodeWithText("32 faces, clearest first").assertExists()
        rule.runOnIdle { person = full }
        rule.onNodeWithText("31 faces, clearest first").assertExists()
        rule.onNodeWithTag("coverFace-2").assertExists()
        rule.onNodeWithTag("coverFace-3").assertDoesNotExist()
        rule.onNodeWithTag("pickCheck", useUnmergedTree = true).assertDoesNotExist()
        rule.runOnIdle { picked = 2L }
        rule.onNodeWithTag("pickCheck", useUnmergedTree = true).assertExists()
        assertSame("title", titleBefore, rule.onNodeWithText("Change cover").top())
        assertSame("Save button", saveBefore, rule.onNodeWithText("Save").top())
    }

    /** People select: the top bar swaps in place and the Hide / Merge bar comes up under the grid, so no card moves; a pick only adds a ring. */
    @Test fun people_selecting_keepsGridPut() {
        var selected by mutableStateOf<List<Long>?>(null)
        val people = (1L..3L).map { person(it, "Person $it") } + (4L..8L).map { person(it, null) }
        rule.setContent { MemoriaTheme { Surface { PeopleContent(PeopleData("8 people", people, emptyList()), selected = selected) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val cardBefore = rule.onNodeWithText("Person 1").top()
        rule.runOnIdle { selected = emptyList() }
        rule.onNodeWithText("Merge").assertExists()
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("first card", cardBefore, rule.onNodeWithText("Person 1").top())
        rule.runOnIdle { selected = listOf(1L, 4L) }
        rule.onAllNodesWithTag("pickCheck", useUnmergedTree = true).assertCountEquals(2)
        assertSame("first card, picked", cardBefore, rule.onNodeWithText("Person 1").top())
    }

    /** Unmerge: a pick moves neither the header nor the button, and "Unmerging…" keeps the button's place and width. */
    @Test fun unmerge_pickingFace_keepsHeaderAndButtonPut() {
        var picked by mutableStateOf(emptySet<Long>())
        var busy by mutableStateOf(false)
        val person = face(1).let { Person((1L..8L).map { i -> face(i) }, it, 1, "Dana") }
        rule.setContent { MemoriaTheme { Surface { UnmergeContent(person, person.faces.take(3), picked, {}, {}, {}, busy) } } }

        val titleBefore = rule.onNodeWithText("Unmerge Dana").top()
        val buttonBefore = rule.onNodeWithText("Unmerge").getUnclippedBoundsInRoot()
        rule.runOnIdle { picked = setOf(2L) }
        rule.onNodeWithTag("pickCheck", useUnmergedTree = true).assertExists()
        assertSame("title", titleBefore, rule.onNodeWithText("Unmerge Dana").top())
        assertSame("Unmerge button", buttonBefore.top, rule.onNodeWithText("Unmerge").top())
        rule.runOnIdle { busy = true }
        assertEquals("Unmerging button", buttonBefore, rule.onNodeWithText("Unmerging…").getUnclippedBoundsInRoot())
    }

    /** Merge with: picking a face draws the check at its top right and must not move the grid or the buttons. */
    @Test fun merge_pickingFace_keepsGridAndButtonsPut() {
        var picked by mutableStateOf<Person?>(null)
        val people = listOf(person(2, "Arman"), person(3, "Bota"))
        rule.setContent { MemoriaTheme { Surface { MergeContent(person(1), people, "", {}, picked, { picked = it }, {}, {}) } } }

        val armanBefore = rule.onNodeWithText("Arman").top()
        val mergeBefore = rule.onNodeWithText("Merge").top()
        rule.runOnIdle { picked = people.first() }
        rule.onNodeWithTag("pickCheck", useUnmergedTree = true).assertExists()
        assertSame("Arman card", armanBefore, rule.onNodeWithText("Arman").top())
        assertSame("Merge button", mergeBefore, rule.onNodeWithText("Merge").top())
    }

    /** The month slider fades in over the grid; showing it must not move the content under it. */
    @Test fun monthSlider_appearing_keepsContentPut() {
        var visible by mutableStateOf(false)
        rule.setContent {
            MemoriaTheme {
                Surface {
                    MonthSlider(
                        months = listOf("September 2026", "August 2026", "July 2026"),
                        current = 1,
                        dragging = null,
                        visible = visible,
                        onDragging = {},
                        onJump = {},
                    ) {
                        Column { Text("anchor") }
                    }
                }
            }
        }

        val before = rule.onNodeWithText("anchor").top()
        rule.runOnIdle { visible = true }
        assertSame("content", before, rule.onNodeWithText("anchor").top())
    }

    /** The rail starts under the pinned month heading, never through it (mockup: slider top 3 dp under the heading). */
    @Test fun monthSlider_rail_startsUnderPinnedHeading() {
        rule.setContent {
            MemoriaTheme {
                Surface {
                    MonthSlider(
                        months = listOf("September 2026", "August 2026", "July 2026"),
                        current = 1,
                        dragging = null,
                        visible = true,
                        onDragging = {},
                        onJump = {},
                        top = monthHeadingHeight(below = 2.dp),
                    ) {
                        Text("September 2026", Modifier.padding(start = 16.dp, top = 20.dp, bottom = 2.dp), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }

        val heading = rule.onNodeWithText("September 2026").getUnclippedBoundsInRoot()
        val rail = rule.onNodeWithTag("monthRail").getUnclippedBoundsInRoot()
        assertTrue("rail top ${rail.top} is above the heading bottom ${heading.bottom}", rail.top >= heading.bottom)
    }

    /** Move to album: New album swaps the list for the name field; the sheet head must not move. */
    @Test fun moveToAlbum_naming_keepsHeadPut() {
        var naming by mutableStateOf(false)
        rule.setContent {
            MemoriaTheme {
                Surface {
                    MoveToAlbumContent(
                        tile(1), "Camera", listOf(MoveTarget("Screenshots", "Pictures/Screenshots/", null, 214)),
                        naming, "", {}, {}, { naming = true }, {}, {},
                    )
                }
            }
        }

        val head = rule.onNodeWithText("Move to album").top()
        val now = rule.onNodeWithText("Now in Camera").top()
        rule.runOnIdle { naming = true }
        assertSame("head top", head, rule.onNodeWithText("Move to album").top())
        assertSame("now in top", now, rule.onNodeWithText("Now in Camera").top())
    }

    @Test fun moveToAlbum_longAlbumName_keepsRowsPut() {
        var name by mutableStateOf("Screenshots")
        rule.setContent {
            MemoriaTheme {
                Surface {
                    MoveToAlbumContent(
                        tile(1), "Camera",
                        listOf(MoveTarget(name, "Pictures/Screenshots/", null, 214), MoveTarget("Telegram", "Pictures/Telegram/", null, 96)),
                        false, "", {}, {}, {}, {}, {},
                    )
                }
            }
        }

        val before = rule.onNodeWithText("Telegram").top()
        rule.runOnIdle { name = "W".repeat(40) }
        assertSame("next album", before, rule.onNodeWithText("Telegram").top())
    }

    /** Photos select mode: the top bar swaps for "N selected" and the tiles grow a circle; the grid must not move. */
    /** New album: the picker opens in select mode; loading the timeline must not move its bar or footer. */
    @Test fun newAlbumPick_loadingToLoaded_topBarAndFooterStayPut() {
        var items by mutableStateOf<List<TimelineItem>?>(null)
        val selection = PhotoSelection()
        rule.setContent {
            MemoriaTheme {
                Surface {
                    PhotosContent(
                        items, selection = selection,
                        forceSelecting = true, titleWhileSelecting = "Add to Holidays",
                        footer = { ActionBar("Cancel", null, {}, "Move here", R.drawable.ic_move, {}, danger = false) },
                    )
                }
            }
        }

        val titleBefore = rule.onNodeWithText("Add to Holidays").top()
        val moveBefore = rule.onNodeWithText("Move here").top()
        rule.runOnIdle { items = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) } }
        assertSame("picker title", titleBefore, rule.onNodeWithText("Add to Holidays").top())
        assertSame("Move here", moveBefore, rule.onNodeWithText("Move here").top())
    }

    /** New album sheet: typing must not move the field or the buttons under it. */
    @Test fun newAlbum_typingPlaceholder_keepsFieldAndButtonsPut() {
        var name by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { NewAlbumContent(name, { name = it }, false, {}, {}) } } }

        val fieldBefore = rule.onNodeWithText("Album name").top()
        val cancelBefore = rule.onNodeWithText("Cancel").top()
        rule.runOnIdle { name = "Holidays" }
        assertSame("name field", fieldBefore, rule.onNodeWithText("Holidays").top())
        assertSame("Cancel button", cancelBefore, rule.onNodeWithText("Cancel").top())
    }

    @Test fun photos_selecting_keepsGridPut() {
        val tiles = (1L..9L).map { tile(it) }
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + tiles
        val selection = PhotoSelection()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = selection) } } }

        val gridBefore = rule.onNodeWithTag("photosGrid").top()
        val dayBefore = rule.onNodeWithText("Sat, 11 Oct").top()
        val headerBefore = rule.onNodeWithTag("dayHeader").height()
        rule.runOnIdle { selection.start(tiles.first()) }
        assertSame("grid top", gridBefore, rule.onNodeWithTag("photosGrid").top())
        assertSame("day header", dayBefore, rule.onNodeWithText("Sat, 11 Oct").top())
        assertSame("day header height", headerBefore, rule.onNodeWithTag("dayHeader").height())
    }

    /** Zooming out to months and years: the wordmark is the first item at every level, so it must not move. */
    @Test fun photos_zoom_daysMonthsYears_keepsWordmarkPut() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var zoom by mutableStateOf(ZoomLevel.Days)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, zoom = zoom) } } }

        val before = rule.onNodeWithText("Memoria Photo").top()
        for (level in listOf(ZoomLevel.Months, ZoomLevel.Years, ZoomLevel.Days)) {
            rule.runOnIdle { zoom = level }
            assertSame("wordmark at $level", before, rule.onNodeWithText("Memoria Photo").top())
        }
    }

    /** The view menu floats over the grid: opening and closing it moves neither the wordmark, the button nor the tiles. */
    @Test fun photos_viewMenu_openingAndClosing_movesNothing() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = PhotoSelection()) } } }

        val wordmark = rule.onNodeWithText("Memoria Photo").top()
        val button = rule.onNodeWithContentDescription("View options").top()
        val tile = rule.onNodeWithTag("tile-1").top()
        rule.onNodeWithContentDescription("View options").performClick()
        rule.onNodeWithText("Zoom").assertIsDisplayed()
        assertSame("wordmark with the menu open", wordmark, rule.onNodeWithText("Memoria Photo").top())
        assertSame("button with the menu open", button, rule.onNodeWithContentDescription("View options").top())
        assertSame("tile with the menu open", tile, rule.onNodeWithTag("tile-1").top())
        rule.onNodeWithText("Days").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Zoom").assertIsDisplayed()
        rule.onRoot().performTouchInput { click(Offset(10f, height - 10f)) }
        rule.waitForIdle()
        rule.onNodeWithText("Zoom").assertDoesNotExist()
        assertSame("tile after the menu closes", tile, rule.onNodeWithTag("tile-1").top())
    }

    /** Group similar photos: a cluster tile is as big as any tile, and the view menu's switch moves neither the menu nor anything above the grid. */
    @Test fun photos_groupSimilar_clusterTileSameSize_andSwitchMovesNothingAbove() {
        val heads = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false))
        val all: List<TimelineItem> = heads + (1L..9L).map { tile(it) }
        val grouped: List<TimelineItem> = heads + listOf(tile(1), tile(2), tile(3).copy(stack = listOf(tile(3), tile(4), tile(5)))) + (6L..9L).map { tile(it) }
        var on by mutableStateOf(true)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(all, grouped = if (on) grouped else null, selection = PhotoSelection(), groupSimilar = on, onGroupSimilar = { on = it }) } } }

        assertSame("cluster tile height", rule.onNodeWithTag("tile-2").height(), rule.onNodeWithTag("tile-3").height())
        assertSame("cluster tile width", rule.onNodeWithTag("tile-2").width(), rule.onNodeWithTag("tile-3").width())
        val wordmark = rule.onNodeWithText("Memoria Photo").top()
        val button = rule.onNodeWithContentDescription("View options").top()
        val day = rule.onNodeWithText("Sat, 11 Oct").top()
        val first = rule.onNodeWithTag("tile-1").top()
        rule.onNodeWithContentDescription("View options").performClick()
        val zoom = rule.onNodeWithText("Zoom").top()
        val row = rule.onNodeWithText("Group similar photos").top()
        for (to in listOf("off", "on")) {
            rule.onNodeWithText("Group similar photos").performClick()
            rule.waitForIdle()
            assertSame("wordmark, switch $to", wordmark, rule.onNodeWithText("Memoria Photo").top())
            assertSame("button, switch $to", button, rule.onNodeWithContentDescription("View options").top())
            assertSame("day header, switch $to", day, rule.onNodeWithText("Sat, 11 Oct").top())
            assertSame("first tile, switch $to", first, rule.onNodeWithTag("tile-1").top())
            assertSame("Zoom row, switch $to", zoom, rule.onNodeWithText("Zoom").top())
            assertSame("switch row, switch $to", row, rule.onNodeWithText("Group similar photos").top())
        }
    }

    /** Layout (view menu): Classic to Immersive and back moves neither the menu nor anything above the grid; the opener spans the grid at 3:2. */
    @Test fun photos_layoutPick_movesNothingAbove() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var immersive by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = PhotoSelection(), immersive = immersive, onImmersive = { immersive = it }) } } }

        val wordmark = rule.onNodeWithText("Memoria Photo").top()
        val button = rule.onNodeWithContentDescription("View options").top()
        rule.onNodeWithContentDescription("View options").performClick()
        val zoom = rule.onNodeWithText("Zoom").top()
        val layout = rule.onNodeWithText("Immersive").top()
        val row = rule.onNodeWithText("Group similar photos").top()
        for (to in listOf("Immersive", "Classic")) {
            rule.onNodeWithText(to).performClick()
            rule.waitForIdle()
            assertSame("wordmark, $to", wordmark, rule.onNodeWithText("Memoria Photo").top())
            assertSame("button, $to", button, rule.onNodeWithContentDescription("View options").top())
            assertSame("Zoom row, $to", zoom, rule.onNodeWithText("Zoom").top())
            assertSame("Layout row, $to", layout, rule.onNodeWithText("Immersive").top())
            assertSame("switch row, $to", row, rule.onNodeWithText("Group similar photos").top())
            if (to == "Immersive") {
                val opener = rule.onNodeWithTag("monthOpener")
                assertSame("opener 3:2", opener.width() * 2 / 3, opener.height())
            }
        }
    }

    /** Cluster, selecting: the top bar swaps for "N selected" and the photos grow circles; the best photo, its label and the grid must not move. */
    @Test fun cluster_selecting_keepsThePhotosPut() {
        val cluster = ClusterView(tile(3), listOf(tile(1), tile(2), tile(4)))
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { ClusterContent(cluster, pick = Pick(ids, set = { ids = it })) } } }

        val best = rule.onNodeWithTag("tile-3").top()
        val bestHeight = rule.onNodeWithTag("tile-3").height()
        val first = rule.onNodeWithTag("tile-1").top()
        val firstHeight = rule.onNodeWithTag("tile-1").height()
        rule.runOnIdle { ids = setOf(3L) }
        rule.waitForIdle()
        assertSame("best photo", best, rule.onNodeWithTag("tile-3").top())
        assertSame("best photo height", bestHeight, rule.onNodeWithTag("tile-3").height())
        assertSame("first photo", first, rule.onNodeWithTag("tile-1").top())
        assertSame("first photo height", firstHeight, rule.onNodeWithTag("tile-1").height())
        rule.onNodeWithText("Best").assertIsDisplayed()
    }

    /** Cluster, loading to loaded: the top bar keeps its place. */
    @Test fun cluster_loadingToLoaded_topBarStaysPut() {
        var cluster by mutableStateOf<ClusterView?>(null)
        rule.setContent { MemoriaTheme { Surface { ClusterContent(cluster) } } }

        val title = rule.onNodeWithText("Similar photos").top()
        val titleHeight = rule.onNodeWithText("Similar photos").height()
        rule.runOnIdle { cluster = ClusterView(tile(3), listOf(tile(1), tile(2), tile(4))) }
        rule.waitForIdle()
        assertSame("title", title, rule.onNodeWithText("Similar photos").top())
        assertSame("title height", titleHeight, rule.onNodeWithText("Similar photos").height())
    }

    /** Zooming through the menu from the top: the wordmark and the button sit where they were at every level. */
    @Test fun photos_viewMenu_zoomFromTheTop_keepsWordmarkAndButtonPut() {
        // 6 months, a tile each: more than a screen of month tiles, or a scroll to the first month has nowhere to go
        val items: List<TimelineItem> = (6 downTo 1).flatMap { m ->
            val date = java.time.LocalDate.of(2026, m, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            listOf(Header("m$m", "month $m", true), Header("d$m", "day $m", false), tile(m * 10L).copy(date = date))
        }
        var zoom by mutableStateOf(ZoomLevel.Days)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = PhotoSelection(), zoom = zoom, onZoom = { zoom = it }) } } }

        val wordmark = rule.onNodeWithText("Memoria Photo").top()
        val button = rule.onNodeWithContentDescription("View options").top()
        rule.onNodeWithContentDescription("View options").performClick()
        for (label in listOf("Months", "Years", "Days")) {
            rule.onNodeWithText(label).performClick()
            rule.waitForIdle()
            assertSame("wordmark at $label", wordmark, rule.onNodeWithText("Memoria Photo").top())
            assertSame("button at $label", button, rule.onNodeWithContentDescription("View options").top())
        }
    }

    /** A pinch scales the grid under the fingers; once it ends and settles the grid is back at scale 1: the wordmark and the tile edge sit where they should. */
    @Test fun photos_pinch_endsAtRest() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var zoom by mutableStateOf(ZoomLevel.Days)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = PhotoSelection(), zoom = zoom, onZoom = { zoom = it }) } } }

        val wordmark = rule.onNodeWithText("Memoria Photo").top()
        rule.onNodeWithTag("photosGrid").performTouchInput {
            pinch(Offset(centerX - 100, centerY), Offset(centerX - 40, centerY), Offset(centerX + 100, centerY), Offset(centerX + 40, centerY))
        }
        rule.waitForIdle()
        assertEquals(ZoomLevel.Months, zoom)
        assertSame("wordmark after the pinch", wordmark, rule.onNodeWithText("Memoria Photo").top())
        // `period-m1` is the grid item, full width; the tile inside its 16 dp margin is the edge that moves with a scale
        // (the fake tiles have date 0, so their month is January 1970, whatever the header says)
        assertSame("tile edge after the pinch", 16.dp, rule.onNodeWithContentDescription("January 1970, 9 photos").getUnclippedBoundsInRoot().left)
    }

    /** A menu pick zooms like a pinch release: zooming out shrinks the grid first, then it settles at scale 1 with the wordmark where it was. */
    @Test fun photos_viewMenu_pickZoomingOut_shrinksThenEndsAtRest() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var zoom by mutableStateOf(ZoomLevel.Days)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = PhotoSelection(), zoom = zoom, onZoom = { zoom = it }) } } }

        val wordmark = rule.onNodeWithText("Memoria Photo").top()
        rule.onNodeWithContentDescription("View options").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Months").performClick()
        rule.mainClock.advanceTimeBy(60)
        // the fake tiles have date 0, so their month is January 1970; the tile inside its 16 dp margin is the edge that moves with a scale
        assertTrue("shrunk first", rule.onNodeWithContentDescription("January 1970, 9 photos").getUnclippedBoundsInRoot().left > 16.dp)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(ZoomLevel.Months, zoom)
        assertSame("tile edge at rest", 16.dp, rule.onNodeWithContentDescription("January 1970, 9 photos").getUnclippedBoundsInRoot().left)
        assertSame("wordmark at rest", wordmark, rule.onNodeWithText("Memoria Photo").top())
    }

    /** The other way: zooming in grows the grid first, then it settles at scale 1. */
    @Test fun photos_viewMenu_pickZoomingIn_growsThenEndsAtRest() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var zoom by mutableStateOf(ZoomLevel.Months)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = PhotoSelection(), zoom = zoom, onZoom = { zoom = it }) } } }

        rule.onNodeWithContentDescription("View options").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Days").performClick()
        rule.mainClock.advanceTimeBy(60)
        assertTrue("grown first", rule.onNodeWithTag("tile-1").getUnclippedBoundsInRoot().left < 0.dp)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(ZoomLevel.Days, zoom)
        assertSame("tile edge at rest", 0.dp, rule.onNodeWithTag("tile-1").getUnclippedBoundsInRoot().left)
    }

    /** A tap on a photo in a month zooms in about the finger and settles: afterwards the days grid is at scale 1, its tiles a third of the width. */
    @Test fun photos_tapZoom_endsAtRest() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var zoom by mutableStateOf(ZoomLevel.Months)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, selection = PhotoSelection(), zoom = zoom, onZoom = { zoom = it }) } } }

        rule.onAllNodes(SemanticsMatcher("cover") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("cover-") == true }, useUnmergedTree = true).onFirst().performClick()
        rule.waitForIdle()
        assertEquals(ZoomLevel.Days, zoom)
        assertEquals("tile width after the tap zoom", (360f - 2f) / 3f, rule.onNodeWithTag("tile-1").width().value, 0.5f)
    }

    /** The tag scores arrive after the first frame and may swap a tile's covers: the tile and its text stay where they are. */
    @Test fun photosMonths_scoresArriving_keepsTilesPut() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var scores by mutableStateOf(emptyMap<Long, Map<String, Float>>())
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, zoom = ZoomLevel.Months, scores = scores) } } }

        val tileBefore = rule.onNodeWithTag("period-m1").top()
        val heightBefore = rule.onNodeWithTag("period-m1").height()
        rule.runOnIdle { scores = mapOf(9L to mapOf("nice" to 0.9f), 8L to mapOf("nice" to 0.8f, "selfie" to 0.2f), 7L to mapOf("nice" to 0.7f)) }
        assertSame("tile top", tileBefore, rule.onNodeWithTag("period-m1").top())
        assertSame("tile height", heightBefore, rule.onNodeWithTag("period-m1").height())
    }

    /** A month cover is grey until the tag scores load: the cover, its text and the tiles under it stay where they are. */
    @Test fun photosImmersive_scoresArriving_keepsTilesPut() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var scores by mutableStateOf<Map<Long, Map<String, Float>>?>(null)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, immersive = true, scores = scores) } } }

        val cover = rule.onNodeWithTag("monthOpener").top()
        val height = rule.onNodeWithTag("monthOpener").height()
        val name = rule.onNodeWithText("October").top()
        val tile = rule.onNodeWithTag("tile-1").top()
        rule.runOnIdle { scores = mapOf(9L to mapOf("nice" to 0.9f)) }
        rule.waitForIdle()
        assertSame("cover", cover, rule.onNodeWithTag("monthOpener").top())
        assertSame("cover height", height, rule.onNodeWithTag("monthOpener").height())
        assertSame("month name", name, rule.onNodeWithText("October").top())
        assertSame("first tile", tile, rule.onNodeWithTag("tile-1").top())
    }

    /** The wordmark, the month heading and the day heading start on one left edge. */
    @Test fun photos_wordmarkMonthAndDay_shareTheLeftEdge() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items) } } }

        val left = rule.onNodeWithText("Memoria Photo").getUnclippedBoundsInRoot().left
        assertSame("month heading", left, rule.onNodeWithText("October 2026").getUnclippedBoundsInRoot().left)
        assertSame("day heading", left, rule.onNodeWithText("Sat, 11 Oct").getUnclippedBoundsInRoot().left)
    }

    /** The top bar is hidden by scrolling: select mode puts its bar over the pinned month, and the grid must not move. */
    @Test fun photos_topBarHidden_selecting_keepsGridPut() {
        val tiles = (1L..80L).map { tile(it) }
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + tiles
        val selection = PhotoSelection()
        val grid = LazyGridState()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, grid = grid, selection = selection) } } }

        rule.onNodeWithTag("photosGrid").performTouchInput { swipeUp() }
        rule.waitForIdle()
        val id = grid.layoutInfo.visibleItemsInfo.first { it.contentType == "tile" }.key as Long
        val gridBefore = rule.onNodeWithTag("photosGrid").top()
        val tileBefore = rule.onNodeWithTag("tile-$id").top()
        rule.runOnIdle { selection.start(tiles.first()) }
        rule.waitForIdle()
        assertSame("grid top", gridBefore, rule.onNodeWithTag("photosGrid").top())
        assertSame("tile", tileBefore, rule.onNodeWithTag("tile-$id").top())
        rule.onNodeWithText("1 selected").assertIsDisplayed()
    }

    /** The tabs fade out under the taller Select bar: while both show, the tabs must not move up. */
    @Test fun bottomBar_startSelecting_tabsStayPut() {
        var selecting by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { TestBottomBar(selecting) } } }

        val before = rule.onNodeWithTag("tabs").bottom()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { selecting = true }
        rule.mainClock.advanceTimeBy(60)
        assertSame("tabs bottom while fading out", before, rule.onNodeWithTag("tabs").bottom())
        rule.mainClock.autoAdvance = true
    }

    /** Select mode ends: the tabs fade in while the taller Select bar fades out, and must not drop when it is gone. */
    @Test fun bottomBar_cancelSelecting_tabsStayPut() {
        var selecting by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { TestBottomBar(selecting) } } }

        val before = rule.onNodeWithTag("tabs").bottom()
        rule.runOnUiThread { selecting = true }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { selecting = false }
        rule.mainClock.advanceTimeBy(60)
        assertSame("tabs bottom while fading in", before, rule.onNodeWithTag("tabs").bottom())
        rule.mainClock.autoAdvance = true
        assertSame("tabs bottom after the fade", before, rule.onNodeWithTag("tabs").bottom())
    }

    /** New photos arrive while the user is scrolled down: they land above, and the tile on screen stays put. */
    @Test fun photos_newPhotosArriving_scrolledDown_keepsTilePut() {
        val old = (1L..80L).map { tile(it) }
        val oldItems: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + old
        var items by mutableStateOf(oldItems)
        val grid = LazyGridState()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, grid = grid) } } }

        rule.onNodeWithTag("photosGrid").performScrollToIndex(40)
        rule.waitForIdle()
        val id = grid.layoutInfo.visibleItemsInfo.first { it.contentType == "tile" }.key as Long
        val before = rule.onNodeWithTag("tile-$id").top()
        rule.runOnIdle { items = listOf(Header("m1", "October 2026", true), Header("d2", "Sun, 12 Oct", false), tile(100), tile(101)) + oldItems.drop(1) }
        assertSame("tile on screen", before, rule.onNodeWithTag("tile-$id").top())
    }

    /** New photos arrive while the grid is at the top (a new month too): they show, the grid does not stay on the old first month. */
    @Test fun photos_newPhotosArriving_atTop_showsThem() {
        val old: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..9L).map { tile(it) }
        var items by mutableStateOf(old)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items) } } }

        rule.runOnIdle { items = listOf(Header("m2", "November 2026", true), Header("d2", "Sun, 2 Nov", false), tile(100)) + old }
        rule.onNodeWithText("November 2026").assertIsDisplayed()
        rule.onNodeWithTag("tile-100").assertIsDisplayed()
    }

    /** Tabs: each has a fixed width, so neither the bold one nor a swipe half way moves the other. */
    @Test fun tabs_switching_keepsThemPut() {
        var tab by mutableStateOf(0f)
        rule.setContent { MemoriaTheme { Surface { Tabs({ tab }, {}, {}) } } }

        val before = rule.onNodeWithText("Library").getUnclippedBoundsInRoot().left
        rule.runOnIdle { tab = 0.5f }
        assertSame("Library tab mid-swipe", before, rule.onNodeWithText("Library").getUnclippedBoundsInRoot().left)
        rule.runOnIdle { tab = 1f }
        assertSame("Library tab", before, rule.onNodeWithText("Library").getUnclippedBoundsInRoot().left)
    }

    /** Select bar: Favorite turning into Unfavorite keeps every action where it was. */
    @Test fun selectBar_unfavorite_keepsActionsPut() {
        var favorite by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { SelectBar(favorite, {}, {}, {}) } } }

        val before = rule.onNodeWithText("Delete").getUnclippedBoundsInRoot().left
        rule.runOnIdle { favorite = true }
        rule.onNodeWithText("Unfavorite").assertIsDisplayed()
        assertSame("Delete", before, rule.onNodeWithText("Delete").getUnclippedBoundsInRoot().left)
    }

    /** The month heading turns into a pill once pinned, in a box of the same height, so the photos under it never move. */
    @Test fun photos_monthHeadingPinned_keepsItsHeight() {
        val items: List<TimelineItem> = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..80L).map { tile(it) }
        val grid = LazyGridState()
        rule.setContent { MemoriaTheme { Surface { PhotosContent(items, grid = grid) } } }

        val before = rule.onNodeWithTag("monthHeading").height()
        rule.onNodeWithTag("photosGrid").performScrollToIndex(20)
        rule.waitForIdle()
        assertTrue("pinned", rule.runOnIdle { grid.firstVisibleItemIndex } > 1)
        assertSame("month heading", before, rule.onNodeWithTag("monthHeading").height())
        rule.onNodeWithText("October 2026").assertIsDisplayed()
    }

    /**
     * A month heading below the pinned one stays in its own slot, on a grid with a top padding like the
     * Photos tab under the status bar: scrolled, after new photos arrive on top, after scrolling back up
     * from that month pinned, and after a jump.
     */
    @Test fun monthHeading_belowThePinnedOne_staysInItsSlot() {
        var newOnTop by mutableStateOf(0)
        val grid = LazyGridState()
        rule.setContent {
            MemoriaTheme {
                Surface {
                    LazyVerticalGrid(GridCells.Fixed(3), state = grid, contentPadding = PaddingValues(top = 40.dp)) {
                        if (newOnTop > 0) {
                            stickyHeader(key = "nov", contentType = "month") { MonthHeading("November 2026", "nov", grid, below = 2.dp) }
                            items(newOnTop, key = { "n$it" }) { Box(Modifier.aspectRatio(1f)) }
                        }
                        stickyHeader(key = "oct", contentType = "month") { MonthHeading("October 2026", "oct", grid, below = 2.dp) }
                        items(15, key = { "o$it" }) { Box(Modifier.aspectRatio(1f)) }
                        stickyHeader(key = "sep", contentType = "month") { MonthHeading("September 2026", "sep", grid, below = 2.dp) }
                        item(key = "day", span = { GridItemSpan(maxLineSpan) }) { Text("Wed, 30 Sep", Modifier.padding(top = 12.dp, bottom = 6.dp)) }
                        items(60, key = { "s$it" }) { Box(Modifier.aspectRatio(1f)) }
                    }
                }
            }
        }
        fun assertInSlot(step: String) {
            rule.waitForIdle()
            val heading = rule.onNodeWithText("September 2026").getUnclippedBoundsInRoot()
            val day = rule.onNodeWithText("Wed, 30 Sep").getUnclippedBoundsInRoot()
            assertTrue("$step: heading ${heading.bottom} over the day ${day.top}", heading.bottom <= day.top)
        }

        rule.runOnIdle { runBlocking { grid.scrollToItem(4) } } // October pinned, September further down
        assertInSlot("scrolled")
        rule.runOnIdle { newOnTop = 3 }
        assertInSlot("new photos on top")
        rule.runOnIdle { runBlocking { grid.scrollToItem(newOnTop + 1 + 15 + 2 + 6); grid.scrollBy(-600f) } } // September pinned, then back up
        assertInSlot("back up")
        rule.runOnIdle { runBlocking { grid.scrollToItem(newOnTop + 1 + 6) } }
        assertInSlot("jump")
    }

    /**
     * Person: the viewer replaces the whole screen tree, so the person's photo grid leaves
     * composition. Back from a photo must keep the grid where it was, not land at the top: the
     * grid's restored scroll clamps to an empty first frame (the bug). Mirrors `App`'s
     * `SaveableStateProvider("people")` + viewer swap; fails if the photos reload empty.
     */
    @Test fun personDetail_backFromViewer_keepsGridScroll() {
        val faces = (1L..40L).map { face(it) }
        val person = Person(faces, faces.first(), 1, "Dana")
        val photos = (1L..40L).map { tile(it) }
        var viewing by mutableStateOf(false)
        rule.setContent {
            MemoriaTheme {
                Surface {
                    val holder = rememberSaveableStateHolder()
                    if (viewing) Box(Modifier.fillMaxSize().testTag("viewer"))
                    else holder.SaveableStateProvider("person") {
                        PersonDetail(person, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = photos)
                    }
                }
            }
        }

        // scroll past the first tile; it is off-screen while the scroll holds
        rule.onNodeWithTag("personPhotos").performScrollToIndex(35)
        rule.onNodeWithTag("tile-1").assertDoesNotExist()

        rule.runOnIdle { viewing = true }  // the viewer takes over the tree
        rule.runOnIdle { viewing = false } // back to the person
        rule.onNodeWithTag("tile-1").assertDoesNotExist()
    }

    /**
     * Person: the title line gains "3 videos" when the videos land. The subtitle is one ellipsized
     * line, so the grid under it must not move.
     */
    @Test fun personDetail_titleGainsVideos_keepsGridPut() {
        val photos = (1L..6L).map { tile(it) }
        var person by mutableStateOf(Person((1L..6L).map { face(it) }, face(1), 1, "Dana"))
        rule.setContent {
            MemoriaTheme { Surface { PersonDetail(person, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = photos) } }
        }
        val gridBefore = rule.onNodeWithTag("personPhotos").top()
        val titleBefore = rule.onNodeWithText("6 photos").top()
        rule.runOnIdle { person = Person(person.faces + (11L..13L).map { videoFace(it) }, person.main, 1, "Dana") }
        assertSame("Photos grid", gridBefore, rule.onNodeWithTag("personPhotos").top())
        assertSame("title line", titleBefore, rule.onNodeWithText("6 photos · 3 videos").top())
    }

    private fun albumTiles(id: Long, count: Int) = (1L..count).map { tile(id * 1000 + it) }
    private fun album(id: Long, name: String, count: Int) = Album(id, name, albumTiles(id, count))

    /** Albums: the cover grid loads after the bar; the "On this device" heading must not move. */
    @Test fun albums_loadingToLoaded_headerStaysPut() {
        var albums by mutableStateOf<List<Album>?>(null)
        rule.setContent { MemoriaTheme { Surface { AlbumsContent(albums) } } }

        val headerBefore = rule.onNodeWithText("On this device").top()
        rule.runOnIdle { albums = listOf(album(1, "Camera", 5), album(2, "Screenshots", 3)) }
        assertSame("On this device", headerBefore, rule.onNodeWithText("On this device").top())
    }

    /** Places: the latest place and the towns load after the bar and come in together; the bar must not move. */
    @Test fun places_loadingToLoaded_barStaysPut() {
        val places = listOf(Place(1, "Riverton", albumTiles(1, 5)), Place(2, "Northport", albumTiles(2, 10)))
        var loaded by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { PlacesContent(places.takeIf { loaded }, latest = Visit(places[1], places[1].tiles).takeIf { loaded }) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val titleBefore = rule.onNodeWithText("Places").top()
        rule.onNodeWithText("All places").assertDoesNotExist() // shown now, the latest place would push it down
        rule.runOnIdle { loaded = true }
        rule.onNodeWithText("Latest place").assertExists()
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("title", titleBefore, rule.onNodeWithText("Places").top())
    }

    /** Places: a scene and a photo card have one size, and so do a short and a long name. */
    @Test fun placeCards_sameHeight() {
        val places = listOf(Place(1609350, "Bangkok", albumTiles(1, 5)), Place(2, "A town with a very long name indeed", albumTiles(2, 3)))
        rule.setContent { MemoriaTheme { Surface { PlacesContent(places) } } }
        val cards = rule.onAllNodesWithTag("placeTile")
        assertSame("card height", cards[0].height(), cards[1].height())
    }

    /** Places: loaded and empty, the empty state takes the grid's place; the bar and its subtitle must not move. */
    @Test fun places_loadingToEmpty_keepsBarAndEmptyStateInPlace() {
        var places by mutableStateOf<List<Place>?>(null)
        rule.setContent { MemoriaTheme { Surface { PlacesContent(places) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val titleBefore = rule.onNodeWithText("Places").top()
        rule.runOnIdle { places = emptyList() }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("title", titleBefore, rule.onNodeWithText("Places").top())
        rule.onNodeWithText("None yet").assertExists()
        rule.onNodeWithText("No places yet").assertExists()
    }

    /** Place, Filter: the filter is the place bar's only trailing button, so its menu sits on the right edge like More's, not 56 dp in. */
    @Test fun placeFilterMenu_sitsOnTheRightEdge() {
        rule.setContent { MemoriaTheme { Surface { PlaceContent(Place(1, "Riverton", listOf(tile(1)))) } } }

        rule.onNodeWithContentDescription("Filter").performClick()
        val screen = rule.onRoot().getUnclippedBoundsInRoot().right
        assertEquals("menu right edge", 8f, (screen - rule.onNodeWithText("Photos").getUnclippedBoundsInRoot().right).value, 1f)
    }

    /** Categories: the cover grid loads after the bar; the title and the "In your photos" heading must not move. */
    @Test fun categories_loadingToLoaded_titleStaysPut() {
        var categories by mutableStateOf<List<Category>?>(null)
        rule.setContent { MemoriaTheme { Surface { CategoriesContent(categories) } } }

        val titleBefore = rule.onNodeWithText("Categories").top()
        val headerBefore = rule.onNodeWithText("In your photos").top()
        rule.runOnIdle { categories = listOf(Category("pet", "Pets", emptyList(), tile(1), albumTiles(1, 5)), Category("food", "Food", emptyList(), tile(2), albumTiles(2, 3))) }
        assertSame("title", titleBefore, rule.onNodeWithText("Categories").top())
        assertSame("In your photos", headerBefore, rule.onNodeWithText("In your photos").top())
    }

    /** Albums: alone in the grid while loading, the New album tile would slide from the first slot to the last. */
    @Test fun albums_newAlbumTile_waitsForTheLoad() {
        var albums by mutableStateOf<List<Album>?>(null)
        rule.setContent { MemoriaTheme { Surface { AlbumsContent(albums) } } }

        rule.onNodeWithText("New album").assertDoesNotExist()
        rule.runOnIdle { albums = listOf(album(1, "Camera", 5), album(2, "Screenshots", 3)) }
        rule.onNodeWithText("New album").assertExists()
    }

    /** Album: the title is a space while loading so the bar keeps its height; it must not move. */
    @Test fun album_loadingToLoaded_topBarStaysPut() {
        var album by mutableStateOf<Album?>(null)
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        rule.runOnIdle { album = album(1, "Camera", 9) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
    }

    /** Album, selecting: the top bar swaps in place and the Select bar comes up under the grid; the grid's top must not move. */
    @Test fun album_selecting_keepsTopBarAndGridTop() {
        var selected by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album(1, "Camera", 9), selected = selected) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val gridBefore = rule.onNodeWithTag("albumGrid").top()
        rule.runOnIdle { selected = setOf(1001L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top", gridBefore, rule.onNodeWithTag("albumGrid").top())
        rule.runOnIdle { selected = (1001L..1009L).toSet() } // Select all hides itself
        assertSame("top bar height, all picked", barBefore, rule.onNodeWithTag("topBar").height())
    }

    /** The Filter icon sits in the top bar and its menu drops over the screen: opening it and picking must move nothing. */
    @Test fun album_filter_menuAndPick_keepTopBarAndGridPut() {
        var filter by mutableStateOf(Filter.All)
        val tiles = albumTiles(1, 9) + videoTile(50)
        rule.setContent {
            MemoriaTheme { Surface { AlbumContent(Album(1, "Camera", tiles), filter = filter, onFilter = { filter = it }) } }
        }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val gridBefore = rule.onNodeWithTag("albumGrid").top()
        rule.onNodeWithContentDescription("Filter").performClick()
        assertSame("top bar height, menu open", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top, menu open", gridBefore, rule.onNodeWithTag("albumGrid").top())
        rule.onNodeWithText("Videos").performClick()
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top", gridBefore, rule.onNodeWithTag("albumGrid").top())
    }

    /** Videos: the month header is pinned; loading must not move the screen's bar. */
    @Test fun videos_loadingToLoaded_topBarStaysPut() {
        var videos by mutableStateOf<Videos?>(null)
        rule.setContent { MemoriaTheme { Surface { VideosContent(videos) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        rule.runOnIdle { videos = Videos(linkedMapOf("October 2026" to albumTiles(1, 4)), albumTiles(1, 4), 2_500_000_000L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
    }

    /** No access: once Android stops asking, the button turns into Open settings; the title and text must not move. */
    @Test fun photos_noAccess_blocked_textStaysPut() {
        var blocked by mutableStateOf(false)
        rule.setContent { MemoriaTheme { Surface { PhotosContent(null, granted = false, blocked = blocked) } } }

        val title = rule.onNodeWithText("Allow access to your photos").top()
        val text = rule.onNodeWithText("Memoria shows and sorts them on this phone. Nothing leaves it").top()
        rule.runOnIdle { blocked = true }
        rule.onNodeWithText("Open settings").assertExists()
        assertSame("title", title, rule.onNodeWithText("Allow access to your photos").top())
        assertSame("text", text, rule.onNodeWithText("Memoria shows and sorts them on this phone. Nothing leaves it").top())
    }

    /** Favorites: the month header is pinned, no day headings; loading must not move the screen's bar. */
    @Test fun favorites_loadingToLoaded_topBarStaysPut() {
        var favorites by mutableStateOf<Favorites?>(null)
        rule.setContent { MemoriaTheme { Surface { FavoritesContent(favorites) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        rule.runOnIdle { favorites = Favorites(linkedMapOf("October 2026" to albumTiles(1, 4)), albumTiles(1, 4)) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
    }

    /** Favorites, selecting: the top bar swaps in place and the Select bar comes up under the grid; the grid's top must not move. */
    @Test fun favorites_selecting_keepsTopBarAndGridTop() {
        val tiles = albumTiles(1, 9)
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { FavoritesContent(Favorites(linkedMapOf("October 2026" to tiles), tiles), pick = Pick(ids)) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val gridBefore = rule.onNodeWithTag("favoritesGrid").top()
        rule.runOnIdle { ids = setOf(1001L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top", gridBefore, rule.onNodeWithTag("favoritesGrid").top())
    }

    /** Videos, selecting: same as Favorites. */
    @Test fun videos_selecting_keepsTopBarAndGridTop() {
        val tiles = albumTiles(1, 9)
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { VideosContent(Videos(linkedMapOf("October 2026" to tiles), tiles, 2_500_000_000L), pick = Pick(ids)) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val gridBefore = rule.onNodeWithTag("videosGrid").top()
        rule.runOnIdle { ids = setOf(1001L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top", gridBefore, rule.onNodeWithTag("videosGrid").top())
    }

    /** Place, selecting: same as Favorites. */
    @Test fun place_selecting_keepsTopBarAndGridTop() {
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { PlaceContent(Place(1, "Riverton", albumTiles(1, 9)), pick = Pick(ids)) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val gridBefore = rule.onNodeWithTag("placeGrid").top()
        rule.runOnIdle { ids = setOf(1001L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top", gridBefore, rule.onNodeWithTag("placeGrid").top())
    }

    /** Place with a scene: selecting makes the bar solid, the scene and the photos stay; the bar is as high as the grid thinks. */
    @Test fun placeScene_selecting_keepsSceneAndPhotos() {
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { PlaceContent(Place(2988507, "Paris", albumTiles(1, 9)), pick = Pick(ids), people = listOf(person(1, "Dana"))) } } }

        val barBefore = rule.onNodeWithTag("placeBar").height()
        val rowBefore = rule.onNodeWithTag("withRow").top()
        val tileBefore = rule.onNodeWithTag("tile-1001").top()
        rule.runOnIdle { ids = setOf(1001L) }
        assertSame("bar height", barBefore, rule.onNodeWithTag("placeBar").height())
        assertSame("With row", rowBefore, rule.onNodeWithTag("withRow").top())
        assertSame("first photo", tileBefore, rule.onNodeWithTag("tile-1001").top())
    }

    /** Selecting: the top bar fades between the two modes, so for a moment both are there. Same for the five tests below. */
    @Test fun favorites_selecting_topBarFades() {
        val tiles = albumTiles(1, 9)
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { FavoritesContent(Favorites(linkedMapOf("October 2026" to tiles), tiles), pick = Pick(ids)) } } }

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { ids = setOf(1001L) }
        rule.mainClock.advanceTimeBy(60)
        rule.onAllNodesWithTag("topBar").assertCountEquals(2)
        rule.mainClock.autoAdvance = true
        rule.onAllNodesWithTag("topBar").assertCountEquals(1)
    }

    @Test fun videos_selecting_topBarFades() {
        val tiles = albumTiles(1, 9)
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { VideosContent(Videos(linkedMapOf("October 2026" to tiles), tiles, 2_500_000_000L), pick = Pick(ids)) } } }

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { ids = setOf(1001L) }
        rule.mainClock.advanceTimeBy(60)
        rule.onAllNodesWithTag("topBar").assertCountEquals(2)
        rule.mainClock.autoAdvance = true
        rule.onAllNodesWithTag("topBar").assertCountEquals(1)
    }

    @Test fun place_selecting_topBarFades() {
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { PlaceContent(Place(1, "Riverton", albumTiles(1, 9)), pick = Pick(ids)) } } }

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { ids = setOf(1001L) }
        rule.mainClock.advanceTimeBy(60)
        rule.onAllNodesWithTag("topBar").assertCountEquals(2)
        rule.mainClock.autoAdvance = true
        rule.onAllNodesWithTag("topBar").assertCountEquals(1)
    }

    @Test fun album_selecting_topBarFades() {
        var selected by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { AlbumContent(album(1, "Camera", 9), selected = selected) } } }

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { selected = setOf(1001L) }
        rule.mainClock.advanceTimeBy(60)
        rule.onAllNodesWithTag("topBar").assertCountEquals(2)
        rule.mainClock.autoAdvance = true
        rule.onAllNodesWithTag("topBar").assertCountEquals(1)
    }

    @Test fun personDetail_selecting_topBarFades() {
        val faces = (1L..6L).map { face(it) }
        val person = Person(faces, faces.first(), 1, "Dana")
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { PersonDetail(person, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = albumTiles(1, 6), pick = Pick(ids)) } } }

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { ids = setOf(1001L) }
        rule.mainClock.advanceTimeBy(60)
        rule.onAllNodesWithTag("topBar").assertCountEquals(2)
        rule.mainClock.autoAdvance = true
        rule.onAllNodesWithTag("topBar").assertCountEquals(1)
    }

    @Test fun people_selecting_topBarFades() {
        var selected by mutableStateOf<List<Long>?>(null)
        val people = (1L..3L).map { person(it, "Person $it") } + (4L..8L).map { person(it, null) }
        rule.setContent { MemoriaTheme { Surface { PeopleContent(PeopleData("8 people", people, emptyList()), selected = selected) } } }

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { selected = emptyList() }
        rule.mainClock.advanceTimeBy(60)
        rule.onAllNodesWithTag("topBar").assertCountEquals(2)
        rule.mainClock.autoAdvance = true
        rule.onAllNodesWithTag("topBar").assertCountEquals(1)
    }

    /** Person, selecting: the bar loses the face and More, but keeps its height; the Review row and grid stay put. */
    @Test fun personDetail_selecting_keepsTopBarAndReviewRow() {
        val faces = (1L..5L).map { face(it) } + face(6, 0.2f)
        val person = Person(faces, faces.first(), 1, "Dana")
        var ids by mutableStateOf<Set<Long>?>(null)
        rule.setContent { MemoriaTheme { Surface { PersonDetail(person, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = albumTiles(1, 6), pick = Pick(ids)) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val gridBefore = rule.onNodeWithTag("personPhotos").top()
        val rowBefore = rule.onNodeWithText("Unsure faces").top()
        rule.runOnIdle { ids = setOf(1001L) }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top", gridBefore, rule.onNodeWithTag("personPhotos").top())
        assertSame("Review row", rowBefore, rule.onNodeWithText("Unsure faces").top())
    }

    /** Person: "Add name" and a name are one line each, so naming the person must not move the grid. */
    @Test fun personDetail_naming_keepsGridPut() {
        val faces = (1L..6L).map { face(it) }
        var person by mutableStateOf(Person(faces, faces.first(), 1, null))
        rule.setContent { MemoriaTheme { Surface { PersonDetail(person, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = albumTiles(1, 6)) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        val gridBefore = rule.onNodeWithTag("personPhotos").top()
        rule.runOnIdle { person = Person(faces, faces.first(), 1, "Dana") }
        rule.onNodeWithText("Dana").assertIsDisplayed()
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
        assertSame("grid top", gridBefore, rule.onNodeWithTag("personPhotos").top())
    }

    /** Person More: the menu drops over the screen (no dim, no reflow), so opening it must not move the bar or the grid. */
    @Test fun personMore_opening_keepsContentPut() {
        val faces = (1L..6L).map { face(it) }
        val person = Person(faces, faces.first(), 1, "Dana")
        rule.setContent { MemoriaTheme { Surface { PersonDetail(person, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = albumTiles(1, 6)) } } }

        val barTop = rule.onNodeWithTag("topBar").top()
        val gridTop = rule.onNodeWithTag("personPhotos").top()
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Rename").assertIsDisplayed()
        assertSame("bar top", barTop, rule.onNodeWithTag("topBar").top())
        assertSame("grid top", gridTop, rule.onNodeWithTag("personPhotos").top())
    }

    /** Pet More: the pet screen has no Review row, and its menu must not move the bar or the grid either. */
    @Test fun petMore_opening_keepsContentPut() {
        val pictures = (1L..6L).map { FaceVec(it, it, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(384), 0.8f, PhotoKind.camera, null, pet = true) }
        val pet = Person(pictures, pictures.first(), 1, "Murka")
        rule.setContent { MemoriaTheme { Surface { PersonDetail(pet, onBack = {}, onName = {}, onOpen = { _, _ -> }, photos = albumTiles(1, 6)) } } }

        val barTop = rule.onNodeWithTag("topBar").top()
        val gridTop = rule.onNodeWithTag("personPhotos").top()
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Hide pet").assertIsDisplayed()
        assertSame("bar top", barTop, rule.onNodeWithTag("topBar").top())
        assertSame("grid top", gridTop, rule.onNodeWithTag("personPhotos").top())
    }

    /** Details: faces, pets, place and camera facts fill in below the date; the date header must not move. */
    @Test fun details_fillingInSections_keepsDatePut() {
        val tile = Tile(1, Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null)
        val bare = PhotoInfo("a.jpg", "DCIM/Camera", 0, 0, 0, null, null, null)
        val full = PhotoInfo("a.jpg", "DCIM/Camera", 3_500_000, 4032, 3024, "Mountain View", "Pixel 9", "f/1.8 · 1/120 s")
        var faces by mutableStateOf(emptyList<FaceVec>())
        var info by mutableStateOf(bare)
        rule.setContent { MemoriaTheme { Surface { DetailsContent(tile, info, faces, emptyMap()) } } }

        val dateText = java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
            .format(java.time.Instant.ofEpochMilli(tile.date).atZone(java.time.ZoneId.systemDefault()))
        val dateBefore = rule.onNodeWithText(dateText).top()
        rule.runOnIdle {
            faces = listOf(face(1), FaceVec(2, 1, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), 0.9f, PhotoKind.camera, null, pet = true))
            info = full
        }
        assertSame("date", dateBefore, rule.onNodeWithText(dateText).top())
    }

    /** Details of a video: the camera line, the length and the facts fill in below the date; the date must not move. */
    @Test fun details_videoFillingIn_keepsDatePut() {
        val tile = Tile(1, Uri.parse("content://media/external/video/media/1"), 1_700_000_000_000L, 58_000L)
        val bare = PhotoInfo("a.mp4", "DCIM/Camera", 0, 0, 0, null, null, null)
        val full = PhotoInfo(
            "VID_20261011_143212.mp4", "DCIM/Camera", 366_000_000, 3840, 2160, "Mountain View",
            "4K · 30 fps · HDR Dolby Vision", "HEVC 10-bit · 50 Mbps · AAC stereo 48 kHz",
        )
        var info by mutableStateOf(bare)
        rule.setContent { MemoriaTheme { Surface { DetailsContent(tile, info, emptyList(), emptyMap()) } } }

        val dateText = java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
            .format(java.time.Instant.ofEpochMilli(tile.date).atZone(java.time.ZoneId.systemDefault()))
        val dateBefore = rule.onNodeWithText(dateText).top()
        rule.runOnIdle { info = full }
        assertSame("date", dateBefore, rule.onNodeWithText(dateText).top())
    }

    /** Details, debug builds: the five "…" rows hold the space, so the Debug head and the panel keep their place when the real rows come in. */
    @Test fun details_debugRowsLoading_keepPanelHeight() {
        val tile = Tile(1, Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null)
        val info = PhotoInfo("a.jpg", "DCIM/Camera", 3_500_000, 4032, 3024, null, null, null, "image/jpeg", 6)
        var debug by mutableStateOf(List(5) { "…" to "…" })
        rule.setContent { MemoriaTheme { Surface { DetailsContent(tile, info, emptyList(), emptyMap(), modifier = Modifier.testTag("details"), debug = debug) } } }

        val headBefore = rule.onNodeWithText("Debug").top()
        val panelBefore = rule.onNodeWithTag("details").height()
        rule.runOnIdle {
            debug = listOf(
                "image/jpeg · orientation 6" to "MediaStore id 48213",
                "2 faces · quality 0.92, 0.81" to "People #3, #7",
                "Tag vector: yes" to "Sea 0.40 · Beach 0.31 · Sky 0.22",
                "1 person · 1 cat" to "Box scores 0.88, 0.74",
                "Indexed · camera photo" to "Objects model v3",
            )
        }
        assertSame("debug head", headBefore, rule.onNodeWithText("Debug").top())
        assertSame("panel height", panelBefore, rule.onNodeWithTag("details").height())
    }

    /** People: the bar keeps its height while the list loads, and the grid below must not shift. */
    @Test fun people_loadingToLoaded_topBarKeepsHeight() {
        var data by mutableStateOf<PeopleData?>(null)
        rule.setContent { MemoriaTheme { Surface { PeopleContent(data) } } }

        val barBefore = rule.onNodeWithTag("topBar").height()
        rule.runOnIdle {
            data = PeopleData(
                "7 people · 412 faces",
                (1L..7L).map { person(it, if (it % 2 == 0L) "Person $it" else null) },
                emptyList(),
            )
        }
        assertSame("top bar height", barBefore, rule.onNodeWithTag("topBar").height())
    }

    /**
     * People redesign: named people are 3 a row, unnamed 5 a row. Every card in a lazy row must be the
     * same height, or the row resizes (and everything below shifts) once a face's name or picture lands.
     */
    @Test fun people_rowCards_sameHeight() {
        val named = (1L..3L).map { person(it, "Person $it") }
        val unnamed = (4L..8L).map { person(it, null) }
        rule.setContent { MemoriaTheme { Surface { PeopleContent(PeopleData("8 people", named + unnamed, emptyList())) } } }

        fun heights(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.height }
        val namedH = heights("namedCard")
        assertEquals("named cards on screen", 3, namedH.size)
        assertTrue("named cards differ in height: $namedH", namedH.all { it == namedH.first() })
        val unnamedH = heights("unnamedCard")
        assertEquals("unnamed cards on screen", 5, unnamedH.size)
        assertTrue("unnamed cards differ in height: $unnamedH", unnamedH.all { it == unnamedH.first() })

        // one grid now, not rows: it keeps the mockup's 16 dp sides and 8 dp gaps, and the heads their 16 dp
        val cards = rule.onAllNodesWithTag("namedCard", useUnmergedTree = true)
        val first = cards[0].getUnclippedBoundsInRoot()
        val second = cards[1].getUnclippedBoundsInRoot()
        val screen = rule.onRoot().getUnclippedBoundsInRoot().right
        assertEquals("left side", 16f, first.left.value, 0.5f)
        assertEquals("gap", 8f, (second.left - first.right).value, 0.5f)
        assertEquals("right side", 16f, (screen - cards[2].getUnclippedBoundsInRoot().right).value, 0.5f)
        assertEquals("head left", 16f, rule.onNodeWithText("Named").getUnclippedBoundsInRoot().left.value, 0.5f)
    }

    /** Search: the field is the top bar, so loading, typing (the × shows, hits replace the lists) and clearing never move it. */
    @Test fun search_loadingAndTyping_keepFieldPut() {
        var data by mutableStateOf<SearchData?>(null)
        var text by mutableStateOf("")
        rule.setContent { MemoriaTheme { Surface { SearchContent(data, text, onQuery = { text = it }) } } }

        val top = rule.onNodeWithTag("searchField").top()
        val height = rule.onNodeWithTag("searchField").height()
        rule.runOnIdle {
            data = SearchData(listOf(person(1, "Dana")), listOf(Hit(HitKind.person, "1", "Dana", "1 photo", face = face(1))), listOf(Hit(HitKind.videos, "videos", "Videos")))
        }
        assertSame("field after loading", top, rule.onNodeWithTag("searchField").top())
        rule.runOnIdle { text = "d" }
        assertSame("field while typing", top, rule.onNodeWithTag("searchField").top())
        assertSame("field height while typing", height, rule.onNodeWithTag("searchField").height())
        rule.runOnIdle { text = "" }
        assertSame("field after clearing", top, rule.onNodeWithTag("searchField").top())
    }

    /** A video adds the player line above the action row: the row (Share, Favorite, Details, Delete) must not move for it. */
    @Test fun viewer_playerBar_keepsTheActionRowPut() {
        var video by mutableStateOf(false)
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize()) {
                ViewerChrome(
                    visible = true, title = "Sat, 11 Oct", subtitle = "14:32", favorite = false,
                    onBack = {}, onShare = {}, onFavorite = {}, onInfo = {}, onDelete = {},
                    playerBar = if (video) ({ PlayerBar(true, 84_000, 190_000, {}, {}) }) else null,
                )
            } } }
        }

        val share = rule.onNodeWithContentDescription("Share")
        val top = share.top()
        val width = share.width()
        rule.runOnIdle { video = true }
        assertSame("Share after the player line", top, rule.onNodeWithContentDescription("Share").top())
        assertSame("Share width", width, rule.onNodeWithContentDescription("Share").width())
    }

    /** A motion photo adds its tag under the top bar: the title and the action row must not move. */
    @Test fun viewer_motionTag_keepsTheBarsPut() {
        var motion by mutableStateOf(false)
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize()) {
                ViewerChrome(
                    visible = true, title = "Sat, 11 Oct", subtitle = "14:32", favorite = false,
                    onBack = {}, onShare = {}, onFavorite = {}, onInfo = {}, onDelete = {},
                    motion = motion,
                )
            } } }
        }

        val share = rule.onNodeWithContentDescription("Share").top()
        val title = rule.onNodeWithText("Sat, 11 Oct").top()
        rule.runOnIdle { motion = true }
        rule.onNodeWithText("Motion photo").assertExists()
        assertSame("Share after the tag", share, rule.onNodeWithContentDescription("Share").top())
        assertSame("title after the tag", title, rule.onNodeWithText("Sat, 11 Oct").top())
    }

    /** Another app's file: the empty More slot keeps Back, the title's centre and the action row where they are; "No date" alone sits centred in the bar. */
    @Test fun viewer_foreign_keepsTheBarsPut() {
        var foreign by mutableStateOf(false)
        rule.setContent {
            MemoriaTheme { Surface { Box(Modifier.fillMaxSize()) {
                ViewerChrome(
                    visible = true, title = if (foreign) "No date" else "Sat, 11 Oct", subtitle = if (foreign) "" else "14:32", favorite = false,
                    onBack = {}, onShare = {}, onFavorite = {}, onInfo = {}, onDelete = {}, foreign = foreign,
                )
            } } }
        }

        val back = rule.onNodeWithContentDescription("Back").top()
        val title = rule.onNodeWithText("Sat, 11 Oct").getUnclippedBoundsInRoot()
        val share = rule.onNodeWithContentDescription("Share").top()
        rule.runOnIdle { foreign = true }
        assertSame("Back", back, rule.onNodeWithContentDescription("Back").top())
        val noDate = rule.onNodeWithText("No date").getUnclippedBoundsInRoot()
        val backBox = rule.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        assertEquals("title centred on Back", ((backBox.top + backBox.bottom) / 2).value, ((noDate.top + noDate.bottom) / 2).value, 0.5f)
        assertEquals("title centre", ((title.left + title.right) / 2).value, ((noDate.left + noDate.right) / 2).value, 0.5f)
        assertSame("action row", share, rule.onNodeWithContentDescription("Share").top())
    }

    /** A video keeps its own shape on screen: letterboxed, never stretched (the 2026-11-12 bug). */
    @Test fun viewer_video_keepsItsShape() {
        var aspect by mutableStateOf(9f / 16f)
        rule.setContent {
            // a box of no video's shape, so letterboxing shows in both
            MemoriaTheme { Surface { Box(Modifier.size(360.dp, 480.dp).testTag("screen")) {
                VideoBox(aspect) { Box(Modifier.fillMaxSize().testTag("texture")) }
            } } }
        }

        val screen = rule.onNodeWithTag("screen").getUnclippedBoundsInRoot()
        fun texture() = rule.onNodeWithTag("texture").getUnclippedBoundsInRoot()
        val portrait = texture()
        assertEquals(
            "portrait keeps 9:16", 9f / 16f,
            (portrait.right - portrait.left).value / (portrait.bottom - portrait.top).value, 0.01f,
        )
        assertEquals("portrait fills the height", 480f, (portrait.bottom - portrait.top).value, 1f)
        assertTrue("portrait letterboxes the sides", (portrait.right - portrait.left).value < (screen.right - screen.left).value - 1f)

        rule.runOnIdle { aspect = 16f / 9f }
        val land = texture()
        assertEquals(
            "landscape keeps 16:9", 16f / 9f,
            (land.right - land.left).value / (land.bottom - land.top).value, 0.01f,
        )
        assertEquals("landscape fills the width", 360f, (land.right - land.left).value, 1f)
        assertTrue("landscape letterboxes top and bottom", (land.bottom - land.top).value < (screen.bottom - screen.top).value - 1f)
    }
}
