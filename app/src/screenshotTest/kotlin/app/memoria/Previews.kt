package app.memoria

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.memoria.data.Album
import app.memoria.data.Category
import app.memoria.data.FaceVec
import app.memoria.data.Header
import app.memoria.data.LibraryData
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
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.Filter
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.common.Menu
import app.memoria.ui.common.MenuItem
import app.memoria.ui.common.MonthSlider
import app.memoria.ui.common.Note
import app.memoria.ui.common.SelectBar
import app.memoria.ui.common.Tabs
import app.memoria.ui.common.ThemeMode
import app.memoria.ui.common.Thumb
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.filterItems
import app.memoria.ui.common.monthHeadingHeight
import app.memoria.ui.common.viewerBg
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
import app.memoria.ui.photos.ClusterContent
import app.memoria.data.ClusterView
import app.memoria.ui.photos.Favorites
import app.memoria.ui.photos.FavoritesContent
import app.memoria.ui.photos.GroupSimilarRow
import app.memoria.ui.photos.LayoutPicker
import app.memoria.ui.photos.PhotoSelection
import app.memoria.ui.photos.PhotosContent
import app.memoria.ui.photos.Pick
import app.memoria.ui.photos.TrashContent
import app.memoria.ui.photos.ZoomLevel
import app.memoria.ui.photos.ZoomPicker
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
import app.memoria.ui.viewer.cityIcon
import app.memoria.ui.viewer.PlayerBar
import app.memoria.ui.viewer.PlayerFailed
import app.memoria.ui.viewer.ViewerChrome
import app.memoria.ui.viewer.landscapeSheetHeight
import app.memoria.ui.viewer.landscapeSheetWidth
import app.memoria.ui.viewer.viewerMenuTop
import com.android.tools.screenshot.PreviewTest

@PreviewTest
@Preview(widthDp = 360)
@Composable
fun FavoritesShortcut() = MemoriaTheme {
    Surface {
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            Shortcut(R.drawable.ic_favorite, "Favorites", "38", Modifier.weight(1f)) {}
            Spacer(Modifier.weight(1f))
        }
    }
}

/** The shared parts, in one place: keeps code and the mockup's "Shared parts" section in step. */
private fun fakeFace(id: Long, quality: Float) =
    FaceVec(id, 0, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), quality, PhotoKind.camera, 1)

private fun fakePerson(id: Long, name: String?) =
    (1L..7L).map { fakeFace(id * 100 + it, if (it == 7L) 0.3f else 0.9f) }
        .let { Person(it, it.first(), id, name) }

private fun fakePet(id: Long, name: String?) =
    (1L..7L).map { FaceVec(id * 100 + it, it, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(384), 0.8f, PhotoKind.camera, id, pet = true) }
        .let { Person(it, it.first(), id, name) }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PeopleList() = MemoriaTheme {
    Surface {
        PeopleContent(
            data = PeopleData(
                summary = "7 people · 2 pets",
                people = listOf(fakePerson(1, "Dana"), fakePerson(2, "Arman"), fakePerson(3, null), fakePet(8, "Murka"), fakePerson(4, null), fakePerson(5, "Bota"), fakePerson(6, null), fakePet(9, null), fakePerson(7, "Mei")),
                unsure = listOf(fakeFace(201, 0.3f), fakeFace(202, 0.3f), fakeFace(203, 0.3f)),
            ),
        )
    }
}

/** Person (mockup `#person`): a Review row for the one unsure face, then the photos. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PersonScreen() = MemoriaTheme {
    Surface {
        PeopleContent(
            data = PeopleData(
                summary = "7 people · 412 faces",
                people = listOf(fakePerson(1, "Dana"), fakePerson(2, "Arman")),
                unsure = emptyList(),
            ),
            openId = 1,
        )
    }
}

/** Person, nothing to review (mockup `#person-none`): the photos start under the top bar. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PersonNothingUnsure() = MemoriaTheme {
    Surface {
        PersonDetail(
            (1L..7L).map { fakeFace(100 + it, 0.9f) }.let { Person(it, it.first(), 1, "Dana") }, onBack = {}, onName = {}, onOpen = { _, _ -> },
            photos = (1L..7L).map { fakeFace(100 + it, 0.9f) }.let { Person(it, it.first(), 1, "Dana") }.faces.map { it.photoId }.distinct().map { Tile(it, android.net.Uri.parse("content://media/external/images/media/$it"), 0L, null) },
        )
    }
}

/** Pet (mockup): photos only in the title line, never a Review row. Pairs with petMore_opening_keepsContentPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PetScreen() = MemoriaTheme {
    Surface { PeopleContent(data = PeopleData(summary = "0 people · 1 pet", people = listOf(fakePet(1, "Murka")), unsure = emptyList()), openId = 1) }
}

/** Pet, More (mockup): the person's menu with pet words. Pairs with petMore_opening_keepsContentPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PetMore() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            PeopleContent(data = PeopleData(summary = "0 people · 1 pet", people = listOf(fakePet(1, "Murka")), unsure = emptyList()), openId = 1)
            Menu(
                true, onDismiss = {},
                items = listOf(
                    MenuItem(R.drawable.ic_paw, "Rename") {},
                    MenuItem(R.drawable.ic_person_add, "Merge with") {},
                    MenuItem(R.drawable.ic_photo, "Change cover") {},
                    MenuItem(R.drawable.ic_block, "Hide pet", dividerBefore = true) {},
                ),
            )
        }
    }
}

/** Person with a 40-letter name: the top bar stays one line. Pairs with topBar_longName_keepsHeight. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PersonLongName() = MemoriaTheme {
    Surface {
        PeopleContent(
            data = PeopleData(summary = "1 person · 7 faces", people = listOf(fakePerson(1, "W".repeat(40))), unsure = emptyList()),
            openId = 1,
        )
    }
}

/** Person, unnamed (mockup): "Add name" in the accent color. Pairs with personDetail_naming_keepsGridPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PersonUnnamed() = MemoriaTheme {
    Surface {
        PeopleContent(
            data = PeopleData(summary = "1 person · 7 faces", people = listOf(fakePerson(1, null)), unsure = emptyList()),
            openId = 1,
        )
    }
}

/** Person, More (mockup): the person's fixes, Hide person under a line. Pairs with personMore_opening_keepsContentPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PersonMore() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            PeopleContent(
                data = PeopleData(summary = "7 people · 412 faces", people = listOf(fakePerson(1, "Dana")), unsure = emptyList()),
                openId = 1,
            )
            Menu(
                true, onDismiss = {},
                items = listOf(
                    MenuItem(R.drawable.ic_person, "Rename") {},
                    MenuItem(R.drawable.ic_person_add, "Merge with") {},
                    MenuItem(R.drawable.ic_photo, "Change cover") {},
                    MenuItem(R.drawable.ic_block, "Hide person", dividerBefore = true) {},
                ),
            )
        }
    }
}

/** Person, selecting (mockup): the bar swaps, the Review row stays. Pairs with personDetail_selecting_keepsTopBarAndReviewRow. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PersonSelect() = MemoriaTheme {
    Surface {
        PersonDetail(
            fakePerson(1, "Dana"), onBack = {}, onName = {}, onOpen = { _, _ -> },
            photos = fakePerson(1, "Dana").faces.map { it.photoId }.distinct().map { Tile(it, android.net.Uri.parse("content://media/external/images/media/$it"), 0L, null) },
            pick = Pick(setOf(0L), size = 7_400_000),
        )
    }
}

/** The black theme (mockup switch "Dark") on the parts every screen shares: rows, a switch, a bar, the selection circles. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun PersonSelectDark() = PersonSelect()

@PreviewTest
@Preview(widthDp = 360, heightDp = 900, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun SettingsDark() = MemoriaTheme {
    Surface { SettingsContent(coolWhenHot = true, allowed = false, hidden = 2, version = "0.1", indexing = true, indexed = 412, total = 1706, theme = ThemeMode.Dark) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryLayout() = MemoriaTheme {
    Surface {
        LibraryContent(data = fakeLibrary())
    }
}

private fun fakeTrash(id: Long, days: Int) =
    Trashed(Tile(id, android.net.Uri.parse("content://media/external/images/media/$id"), 0L, if (id % 3 == 0L) 42_000L else null), days)

private val trashDays = listOf(29, 27, 27, 18, 12, 5, 2)

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun TrashList() = MemoriaTheme {
    Surface { TrashContent(trashDays.mapIndexed { i, d -> fakeTrash((i + 1).toLong(), d) }) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun TrashSelect() = MemoriaTheme {
    Surface {
        TrashContent(
            trashDays.mapIndexed { i, d -> fakeTrash((i + 1).toLong(), d) },
            selected = setOf(2L, 5L),
        )
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun TrashEmpty() = MemoriaTheme { Surface { TrashContent(emptyList()) } }

// Locked folder (mockup "Locked folder"): 12 tiles like the mockup, one video among the photos
private val lockedItems = (1L..12L).map { n ->
    val video = n == 4L
    VaultItem(n, "IMG_$n.jpg", if (video) "video/mp4" else "image/jpeg", n, n, 2_841_000, 4000, 3000, if (video) 42_000L else null, "DCIM/Camera/")
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun LockedGrid() = MemoriaTheme { Surface { LockedContent(lockedItems) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun LockedSelect() = MemoriaTheme { Surface { LockedContent(lockedItems, selected = setOf(lockedItems[2].id, lockedItems[5].id)) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun LockedEmpty() = MemoriaTheme { Surface { LockedContent(emptyList()) } }

/** No photo access yet: the shared empty screen with Allow access. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosNoAccess() = MemoriaTheme { Surface { PhotosContent(null, granted = false) } }

/** Android stopped asking: the same screen, the button opens settings. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun FavoritesNoAccessBlocked() = MemoriaTheme { Surface { FavoritesContent(null, granted = false, blocked = true) } }

/** Behind the phone's unlock sheet: the bar keeps its two lines, the grid waits. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun LockedLoading() = MemoriaTheme { Surface { LockedContent(emptyList(), ready = false) } }

/** No screen lock (mockup "Locked folder, no screen lock"): the phone's sheet cannot show, so the folder says why. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun LockedNoLock() = MemoriaTheme { Surface { LockedContent(emptyList(), ready = false, noLock = true) } }

/** The shared parts, in one place: keeps code and the mockup's "Shared parts" section in step. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 620)
@Composable
fun SharedParts() = MemoriaTheme {
    Surface {
        Column {
            TopBar("Trash", "7 items", onBack = {}) {
                Text("Empty trash", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
            }
            TopBar("2 selected", "7 items", onBack = {}, backIcon = R.drawable.ic_close, backLabel = "Cancel") {
                Text("Select all", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            }
            Note(R.drawable.ic_info, "Items are deleted for good after 30 days", Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            ActionBar("Delete", R.drawable.ic_trash_line, {}, "Restore", R.drawable.ic_restore, {})
            PeopleRow(emptyList(), {}, {})
            EmptyState(R.drawable.ic_trash, "Trash is empty", "Deleted items stay here 30 days")
        }
    }
}

// --- State previews: the same screen before and after data arrives. Pairs with LayoutJumpTest,
// which states the "nothing else may move" rule as an assertion. Regenerate with
// ./gradlew :app:updateStandardDebugScreenshotTest, compare with :app:validateStandardDebugScreenshotTest.

private fun fakeLibrary(people: List<Person>? = null, unsure: List<FaceVec>? = null) = LibraryUiState(people ?: (1L..4L).map { val f = fakeFace(it, 0.9f); Person(listOf(f), f, it, null) }, unsure ?: (1L..3L).map { fakeFace(100 + it, 0.3f) }, LibraryData(
    albums = listOf("Camera", "Screenshots", "Telegram", "WhatsApp", "Downloads").mapIndexed { i, n ->
        Album(i.toLong(), n, listOf(Tile(i.toLong(), android.net.Uri.parse("content://media/external/images/media/$i"), 0L, null)))
    },
    favorites = 38,
    videos = 211,
    trash = 7,
    places = fakePlaces,
    categories = fakeCategories,
))

private val fakePlaces = listOf("Riverton" to 642, "Northport" to 118, "Harborview" to 87, "Eastfield" to 64, "Lakemoor" to 52).mapIndexed { i, (n, c) ->
    val tiles = List(c) { Tile(i * 1000L + it, android.net.Uri.parse("content://media/external/images/media/$it"), 0L, null) }
    Place(i, n, tiles, tiles.first())
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun PlacesGrid() = MemoriaTheme { Surface { PlacesContent(scenePlaces, latest = Visit(scenePlaces[1], scenePlaces[1].tiles)) } }

/** Places at night: a scene shows its night, a photo stays as it is. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun PlacesNight() = PlacesGrid()

// as in the mockup: Bangkok and Paris have a scene
private val scenePlaces = fakePlaces.toMutableList().apply {
    val day = 86_400_000L
    val tiles = List(246) { Tile(9000L + it, android.net.Uri.parse("content://media/external/images/media/$it"), 1_700_600_000_000L - it * 8 * day / 246, null) }
    add(1, Place(1609350, "Bangkok", tiles, tiles.first()))
    add(2, Place(2988507, "Paris", tiles.take(212), tiles.first()))
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun PlacesLoading() = MemoriaTheme { Surface { PlacesContent(null) } }

/** Places, empty (mockup). Pairs with places_loadingToEmpty_keepsBarAndNotePlace. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun PlacesEmpty() = MemoriaTheme { Surface { PlacesContent(emptyList()) } }

/** Place with a scene (mockup). Pairs with placeScene_selecting_keepsSceneAndPhotos. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun PlaceWithScene() = MemoriaTheme { Surface {
    PlaceContent(scenePlaces[1], people = listOf(fakePerson(1, "Dana"), fakePerson(2, "Arman")))
} }

@PreviewTest
@Preview(widthDp = 360, heightDp = 760, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun PlaceWithSceneNight() = PlaceWithScene()

/** Place, selecting (mockup). Pairs with place_selecting_keepsTopBarAndGridTop. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun PlaceSelect() = MemoriaTheme { Surface { PlaceContent(fakePlaces[1], pick = Pick(setOf(1001L, 1003L, 1004L), size = 8_100_000)) } }

private fun fakeAlbum(id: Long, name: String, count: Int) =
    Album(id, name, List(count) { Tile(id * 1000 + it, android.net.Uri.parse("content://media/external/images/media/${id * 1000 + it}"), 1_700_000_000_000L - it * 86_400_000L, null) })

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumsGrid() = MemoriaTheme {
    Surface { AlbumsContent(listOf(fakeAlbum(1, "Camera", 5), fakeAlbum(2, "Screenshots", 3), fakeAlbum(3, "Telegram", 2), fakeAlbum(4, "Downloads", 1))) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumsLoading() = MemoriaTheme { Surface { AlbumsContent(null) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumGrid() = MemoriaTheme { Surface { AlbumContent(fakeAlbum(1, "Camera", 9)) } }

/** Album, selecting (mockup): three picked, the four-action Select bar under the grid. Pairs with album_selecting_keepsTopBarAndGridTop. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumSelect() = MemoriaTheme { Surface { AlbumContent(fakeAlbum(1, "Camera", 9), selected = setOf(1000L, 1001L, 1004L), pickedSize = 9_600_000) } }

private fun videoTile(id: Long) =
    Tile(id, android.net.Uri.parse("content://media/external/video/media/$id"), 1_700_000_000_000L, 42_000L)

private fun fakeAlbumMixed(id: Long, name: String, photos: Int, videos: Int) =
    Album(id, name, fakeAlbum(id, name, photos).tiles + List(videos) { videoTile(id * 1000 + 900 + it) })

/** Album, Filter (mockup): the icon opens the All / Photos / Videos menu under it. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumFilter() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            AlbumContent(fakeAlbumMixed(1, "Camera", 6, 3), filter = Filter.All)
            Menu(true, onDismiss = {}, items = filterItems(Filter.All) {}, end = 56.dp)
        }
    }
}

/** Album, Videos (mockup): only the videos in the grid; the title keeps the totals, the dot says a filter is on. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumVideosFilter() = MemoriaTheme {
    Surface { AlbumContent(fakeAlbumMixed(1, "Camera", 6, 3), filter = Filter.Videos) }
}

/** Album, Videos, none (mockup): the empty state takes the grid's place and the icon stays. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumVideosEmpty() = MemoriaTheme {
    Surface { AlbumContent(fakeAlbum(1, "Screenshots", 6), filter = Filter.Videos) }
}

/** Album, More (mockup): Select, then Don't index with its check on. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun AlbumMore() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            AlbumContent(fakeAlbum(1, "Camera", 9), ignored = true)
            Menu(
                true, onDismiss = {},
                items = listOf(
                    MenuItem(R.drawable.ic_select, "Select") {},
                    MenuItem(R.drawable.ic_block, "Don't index this album", dividerBefore = true, checked = true) {},
                ),
            )
        }
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun VideosGrid() = MemoriaTheme {
    val months = linkedMapOf(
        "October 2026" to (1L..4L).map { Tile(it, android.net.Uri.parse("content://media/external/video/media/$it"), 1_700_000_000_000L - it * 86_400_000L, 12_000L) },
        "September 2026" to (5L..7L).map { Tile(it, android.net.Uri.parse("content://media/external/video/media/$it"), 1_690_000_000_000L - it * 86_400_000L, 8_000L) },
    )
    Surface { VideosContent(Videos(months, months.values.flatten(), 2_500_000_000L)) }
}

/** Videos, selecting (mockup). Pairs with videos_selecting_keepsTopBarAndGridTop. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun VideosSelect() = MemoriaTheme {
    val tiles = (1L..7L).map { Tile(it, android.net.Uri.parse("content://media/external/video/media/$it"), 1_700_000_000_000L - it * 86_400_000L, 12_000L) }
    Surface { VideosContent(Videos(linkedMapOf("October 2026" to tiles), tiles, 2_500_000_000L), pick = Pick(setOf(2L, 4L), size = 412_000_000)) }
}

private fun fakeFavorites() = linkedMapOf(
    "October 2026" to (1L..4L).map { Tile(it, android.net.Uri.parse("content://media/external/images/media/$it"), 1_700_000_000_000L - it * 86_400_000L, null) },
    "September 2026" to (5L..7L).map { Tile(it, android.net.Uri.parse("content://media/external/images/media/$it"), 1_690_000_000_000L - it * 86_400_000L, null) },
).let { Favorites(it, it.values.flatten()) }

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun FavoritesGrid() = MemoriaTheme { Surface { FavoritesContent(fakeFavorites()) } }

/** Favorites, selecting (mockup): the bar reads Unfavorite. Pairs with favorites_selecting_keepsTopBarAndGridTop. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun FavoritesSelect() = MemoriaTheme { Surface { FavoritesContent(fakeFavorites(), pick = Pick(setOf(1L, 3L, 6L), size = 11_200_000)) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun FavoritesLoading() = MemoriaTheme { Surface { FavoritesContent(null) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun DetailsView() = MemoriaTheme {
    Surface(color = viewerBg) {
        DetailsContent(
            tile = Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
            info = PhotoInfo("IMG_20261011_143201.jpg", "DCIM/Camera", 3_500_000, 4032, 3024, "Mountain View", "Pixel 9", "f/1.8 · 1/120 s · ISO 64 · 24 mm", townId = 7),
            faces = listOf(
                fakeFace(1, 0.9f),
                FaceVec(2, 0, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512), 0.9f, PhotoKind.camera, null),
                fakePet(3, "Murka").main,
            ),
            names = mapOf(1L to "Dana", 3L to "Murka"),
            onOpenPlace = {},
            zone = java.time.ZoneOffset.UTC, // the recording machine's zone would leak into the baseline
        )
    }
}

/** A known city shows its landmark, mockup "viewer-details-city". */
@PreviewTest
@Preview(widthDp = 360, heightDp = 480)
@Composable
fun DetailsCity() = MemoriaTheme {
    Surface(color = viewerBg) {
        DetailsContent(
            tile = Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
            info = PhotoInfo(
                "IMG_20261011_143201.jpg", "DCIM/Camera", 3_500_000, 4032, 3024, "Paris", "Pixel 9", "f/1.8 · 1/120 s · ISO 64 · 24 mm",
                city = cityIcon(LocalContext.current, 2988507), townId = 2988507,
            ),
            onOpenPlace = {},
            faces = emptyList(), names = emptyMap(), zone = java.time.ZoneOffset.UTC,
        )
    }
}

/** A video, mockup "viewer-video-details": the camera line says how it was recorded. Pairs with details_videoFillingIn_keepsDatePut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun DetailsVideoView() = MemoriaTheme {
    Surface(color = viewerBg) {
        DetailsContent(
            tile = Tile(1, android.net.Uri.parse("content://media/external/video/media/1"), 1_700_000_000_000L, 58_000L),
            info = PhotoInfo("VID_20261011_143212.mp4", "DCIM/Camera", 366_000_000, 3840, 2160, "Mountain View", "4K · 30 fps · HDR Dolby Vision", "HEVC 10-bit · 50 Mbps · AAC stereo 48 kHz"),
            faces = emptyList(),
            names = emptyMap(),
            zone = java.time.ZoneOffset.UTC,
        )
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun DetailsDebugView() = MemoriaTheme {
    Surface(color = viewerBg) {
        DetailsContent(
            tile = Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
            info = PhotoInfo("IMG_20261011_143201.jpg", "DCIM/Camera", 3_500_000, 4032, 3024, null, null, null),
            faces = emptyList(),
            names = emptyMap(),
            debug = listOf(
                "image/jpeg · orientation 6" to "MediaStore id 48213",
                "2 faces · quality 0.92, 0.81" to "People #3, #7",
                "Tag vector: yes" to "Sea 0.40 · Beach 0.31 · Sky 0.22",
                "1 person · 1 cat" to "Box scores 0.88, 0.74",
                "Indexed · camera photo" to "Objects model v3",
            ),
            zone = java.time.ZoneOffset.UTC,
        )
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryEmpty() = MemoriaTheme {
    Surface { LibraryContent(fakeLibrary(people = emptyList(), unsure = emptyList())) }
}

/** One face to check; pairs with library_fewerUnsureFaces_reviewTextStaysPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryOneUnsure() = MemoriaTheme { Surface { LibraryContent(fakeLibrary(unsure = listOf(fakeFace(101, 0.3f)))) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryLoading() =MemoriaTheme { Surface { LibraryContent(data = null) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryIndexing() = MemoriaTheme { Surface { LibraryContent(fakeLibrary(people = emptyList(), unsure = emptyList()), indexing = true) } }

/** Models card (mockup Library): not downloaded, downloading and stopped; the ready state is LibraryIndexing. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryModelsMissing() = MemoriaTheme {
    Surface { LibraryContent(fakeLibrary(people = emptyList(), unsure = emptyList()), models = Models.Status.Missing) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryModelsDownloading() = MemoriaTheme {
    Surface { LibraryContent(fakeLibrary(people = emptyList(), unsure = emptyList()), models = Models.Status.Downloading, modelsDone = 77_594_624) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 1000)
@Composable
fun LibraryModelsStopped() = MemoriaTheme {
    Surface { LibraryContent(fakeLibrary(people = emptyList(), unsure = emptyList()), models = Models.Status.Stopped, modelsDone = 77_594_624) }
}

/** Mockup "Folders to skip", two skipped; pairs with skip_checking_rowsStayPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun SkipFolders() = MemoriaTheme {
    Surface {
        SkipContent(
            listOf("Camera" to 1204, "WhatsApp" to 312, "Screenshots" to 214, "Telegram" to 96, "Holidays 2024" to 47, "Instagram" to 21, "Downloads" to 18, "Edits" to 9)
                .mapIndexed { i, (n, c) -> fakeAlbum(i.toLong(), n, c) },
            skipped = setOf(1L, 2L),
        )
    }
}

/** Settings with a run going (mockup "Settings"); the Scan states pair with settings_faceSearchStates_rowsStayPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsPage() = MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", indexing = true, indexed = 412, total = 1706) } }

/** Media management on (mockup "Settings, Media management on"); pairs with settings_mediaOnOff_rowsBelowStayPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsMediaOn() = MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", media = true) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsSearchPaused() = MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", paused = true, indexed = 412, total = 1706) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsSearchCooling() = MemoriaTheme { Surface { SettingsContent(coolWhenHot = true, allowed = false, hidden = 2, version = "0.1", indexing = true, cooling = true, indexed = 412, total = 1706) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsSearchDone() = MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", indexed = 1706, total = 1706) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsModelsMissing() = MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Missing) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsModelsDownloading() = MemoriaTheme {
    Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Downloading, modelsDone = 77_594_624) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsModelsStopped() = MemoriaTheme {
    Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", models = Models.Status.Stopped, modelsDone = 77_594_624) }
}

/** Release Settings with the Updates row; taller, so About is in the shot. Pairs with settings_updateStates_rowsStayPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 1100)
@Composable
fun SettingsUpdateUpToDate() = MemoriaTheme {
    // a fixed day: the renderer prints the date, so now() changed the image daily
    Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0", update = Updates.State(Updates.Status.UpToDate, checkedAt = 1_792_497_600_000L)) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 1100)
@Composable
fun SettingsUpdateNew() = MemoriaTheme {
    Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0", update = Updates.State(Updates.Status.New, "0.3.0", 102_760_448)) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 1100)
@Composable
fun SettingsUpdateDownloading() = MemoriaTheme {
    Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0", update = Updates.State(Updates.Status.Downloading, "0.3.0", 102_760_448, 42_991_616)) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 1100)
@Composable
fun SettingsUpdateReady() = MemoriaTheme {
    Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.2.0", update = Updates.State(Updates.Status.Ready, "0.3.0", 102_760_448, 102_760_448)) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun SettingsDeveloper() = MemoriaTheme { Surface { SettingsContent(coolWhenHot = false, allowed = false, hidden = 2, version = "0.1", onDev = {}) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 1200)
@Composable
fun LicensesPage() = MemoriaTheme { Surface { LicensesContent() } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun DevToolsLoading() = MemoriaTheme { Surface { DevToolsContent(busy = false, numbers = null, log = "") } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun DevTools() = MemoriaTheme {
    Surface {
        DevToolsContent(busy = false, numbers = DevNumbers(1402, 180, 124, 2870, 685, 9, 33, 2, 1480, 226), heat = "Battery 39.5 °C · status none · headroom 0.21 / light 0.67", log = "00:12:58 I app start: 0.23.0, Android 36\n00:13:02 I models loaded in 840 ms\n00:13:40 I indexed 42 photos, tagged 42, caught up 0 in 38 s\n00:15:02 W player: ERROR_CODE_DECODING_FAILED", lastIndex = "20 Dec 2026, 14:32")
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PeopleLoading() = MemoriaTheme { Surface { PeopleContent(data = null) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PeopleEmpty() = MemoriaTheme {
    Surface { PeopleContent(data = PeopleData("No people", emptyList(), emptyList())) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 620)
@Composable
fun NamePersonSheetPreview() = MemoriaTheme {
    Surface { NamePersonContent(fakePerson(1, null), "", {}, {}, {}) }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 620)
@Composable
fun WhoIsThisSheetPreview() = MemoriaTheme {
    Surface {
        WhoIsThisContent(
            fakeFace(9, 0.9f), null,
            listOf(fakePerson(1, "Dana"), fakePerson(2, "Arman")),
            "", {}, {}, null, {},
        )
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 620)
@Composable
fun WhoIsThisPetSheetPreview() = MemoriaTheme {
    Surface {
        WhoIsThisContent(
            fakePet(9, "Murka").main, fakePet(9, "Murka"),
            listOf(fakePerson(1, "Dana"), fakePet(2, "Barsik"), fakePet(3, "Rex")),
            "", {}, {}, {}, {},
        )
    }
}

/** Help recognize with a name that wraps; pairs with helpRecognize_longName_keepsButtonsPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun HelpRecognizePreview() = MemoriaTheme {
    Surface {
        HelpRecognizeContent(fakeFace(9, 0.3f) to fakePerson(1, "Alexandra Konstantinopolskaya"), 2, 12, 0, {}, {}, { _, _ -> }, { _, _ -> }, {}, {})
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 620)
@Composable
fun WhoIsThisNoMatchPreview() = MemoriaTheme {
    Surface {
        WhoIsThisContent(
            fakePet(9, "Murka").main, fakePet(9, "Murka"),
            listOf(fakePet(2, "Barsik"), fakePet(3, "Rex")),
            "Tom", {}, {}, {}, {},
        )
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 720)
@Composable
fun MergeSheetPreview() = MemoriaTheme {
    Surface {
        MergeContent(fakePerson(1, null), listOf(fakePerson(2, "Dana"), fakePerson(3, "Arman")), "", {}, null, {}, {}, {})
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 720)
@Composable
fun ChangeCoverSheetPreview() = MemoriaTheme {
    Surface {
        ChangeCoverContent(fakePerson(1, null), null, {}, {}, {})
    }
}

/** Merge with, one picked (mockup `.pcard.on`): the accent ring and the check at the face's top right. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 720)
@Composable
fun MergePickedPreview() = MemoriaTheme {
    Surface {
        val picked = fakePerson(2, "Dana")
        MergeContent(fakePerson(1, null), listOf(picked, fakePerson(3, "Arman")), "", {}, picked, {}, {}, {})
    }
}

/** People, selecting (mockup `#people-select`): Dana and an unnamed person picked, Merge on. Pairs with people_selecting_keepsGridPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 900)
@Composable
fun PeopleSelectPreview() = MemoriaTheme {
    Surface {
        PeopleContent(
            data = PeopleData(
                summary = "5 people · 1 pet",
                people = listOf(fakePerson(1, "Dana"), fakePerson(2, "Arman"), fakePet(8, "Murka"), fakePerson(3, null), fakePerson(4, null), fakePerson(5, null)),
                unsure = emptyList(),
            ),
            selected = listOf(1L, 4L),
        )
    }
}

/** Unmerge, one picked. Pairs with unmerge_pickingFace_keepsHeaderAndButtonPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 520)
@Composable
fun UnmergeSheetPreview() = MemoriaTheme {
    Surface {
        val p = fakePerson(1, "Dana")
        UnmergeContent(p, p.faces.take(3), setOf(p.faces[1].id), {}, {}, {})
    }
}

/** Unmerge while the regroup runs: the button reads Unmerging… and is off. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 520)
@Composable
fun UnmergeBusyPreview() = MemoriaTheme {
    Surface {
        val p = fakePerson(1, "Dana")
        UnmergeContent(p, p.faces.take(3), setOf(p.faces[1].id), {}, {}, {}, busy = true)
    }
}

/** Change cover, one picked: the same ring and check, and Save on. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 720)
@Composable
fun ChangeCoverPickedPreview() = MemoriaTheme {
    Surface {
        val p = fakePerson(1, null)
        ChangeCoverContent(p, p.faces.first().id, {}, {}, {})
    }
}

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun TrashLoading() = MemoriaTheme { Surface { TrashContent(emptyList(), loading = true) } }

/** Move to album sheet (mockup "Move to album"): the head, New album, then the folders. */
@PreviewTest
@Preview(widthDp = 360)
@Composable
fun MoveToAlbumSheetPreview() = MemoriaTheme {
    Surface {
        MoveToAlbumContent(
            Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
            "Camera",
            listOf(
                MoveTarget("Screenshots", "Pictures/Screenshots/", null, 214),
                MoveTarget("Telegram", "Pictures/Telegram/", null, 96),
                MoveTarget("Holidays 2024", "Pictures/Holidays 2024/", null, 47),
            ),
            false, "", {}, {}, {}, {}, {},
        )
    }
}

/** Move to album with a 40-letter album name: the row stays one line. Pairs with moveToAlbum_longAlbumName_keepsRowsPut. */
@PreviewTest
@Preview(widthDp = 360)
@Composable
fun MoveToAlbumLongName() = MemoriaTheme {
    Surface {
        MoveToAlbumContent(
            Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
            "Camera",
            listOf(MoveTarget("W".repeat(40), "Pictures/Long/", null, 214), MoveTarget("Telegram", "Pictures/Telegram/", null, 96)),
            false, "", {}, {}, {}, {}, {},
        )
    }
}

/** Move to album, New album: the name field and Cancel / Move (the other state of the jump test). */
@PreviewTest
@Preview(widthDp = 360)
@Composable
fun MoveToAlbumNamingPreview() = MemoriaTheme {
    Surface {
        MoveToAlbumContent(
            Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
            "Camera", emptyList(), true, "", {}, {}, {}, {}, {},
        )
    }
}

/** New album sheet (mockup "New album"): the folder head, the name field, Cancel / Next. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 620)
@Composable
fun NewAlbumSheetPreview() = MemoriaTheme {
    Surface { NewAlbumContent("Holidays", {}, false, {}, {}) }
}

/** New album, pick photos (mockup): the timeline in select mode, "Add to <name>", Cancel / Move here. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun NewAlbumPickPreview() = MemoriaTheme {
    val tiles = (1L..9L).map { Tile(it, android.net.Uri.parse("content://media/external/images/media/$it"), 0L, null) }
    val items: List<TimelineItem> = remember { listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + tiles }
    val selection = remember { PhotoSelection().apply { addAll(tiles.take(6)) } }
    Surface {
        PhotosContent(
            items, selection = selection, pickedSize = 18_400_000,
            forceSelecting = true, titleWhileSelecting = "Add to Holidays",
            footer = { ActionBar("Cancel", null, {}, "Move here", R.drawable.ic_move, {}, danger = false) },
        )
    }
}

/** The timeline month slider (Ui.kt shared part): the rail and the knob on the month on screen. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 480)
@Composable
fun MonthSliderPreview() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            MonthSlider(
                months = listOf("September 2026", "August 2026", "July 2026", "June 2026", "May 2026", "April 2026"),
                current = 2,
                dragging = null,
                visible = true,
                onDragging = {},
                onJump = {},
                top = monthHeadingHeight(below = 2.dp),
            ) {
                Box(Modifier.fillMaxSize().background(Color(0xFFE9D8B8))) {
                    Text("September 2026", Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 16.dp, top = 20.dp, bottom = 2.dp), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** Viewer bars (Viewer.kt): they float on the photo, transparent (a soft gradient keeps the icons readable). */
private val viewerPhoto = Color(0xFF7FA36B)

@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerBars() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {})
        }
    }
}

/** Trash, viewer (mockup "Trash, viewer"): read-only, Details / Restore / Delete, no three dots slot. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerTrashed() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {}, trashed = true)
        }
    }
}

/** Locked folder, viewer (mockup "Locked folder"): Details / Move out / Delete, no Share, Favorite or More. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerLocked() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {}, vault = true)
        }
    }
}

/** Viewer, another app's file (mockup "Viewer, another app's file"): Share and Details only, no date in the file. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerForeign() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "No date", "", favorite = false, {}, {}, {}, {}, {}, foreign = true)
        }
    }
}

/** Viewer, tapped: the bars are gone, only the photo is left. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerTapped() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(false, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {})
        }
    }
}

/** Viewer, More (mockup): the menu drops under the More over the photo, no dim. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerMore() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            Menu(
                true, onDismiss = {},
                items = listOf(
                    MenuItem(R.drawable.ic_edit, "Edit in…") {},
                    MenuItem(R.drawable.ic_wallpaper, "Use as…") {},
                    MenuItem(R.drawable.ic_folder, "Show in album") {},
                    MenuItem(R.drawable.ic_move, "Move to album", dividerBefore = true) {},
                    MenuItem(R.drawable.ic_lock, "Move to Locked folder") {},
                ),
            )
        }
    }
}

/** Viewer, sideways, More: the bar is shorter there (no status bar), so the menu drops from the button's bottom. */
@PreviewTest
@Preview(widthDp = 760, heightDp = 360)
@Composable
fun ViewerMoreLandscape() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {})
            Menu(
                true, onDismiss = {}, top = viewerMenuTop(land = true),
                items = listOf(
                    MenuItem(R.drawable.ic_refresh, "Loop", checked = true) {},
                    MenuItem(R.drawable.ic_play, "Open in the phone's player") {},
                    MenuItem(R.drawable.ic_folder, "Show in album") {},
                    MenuItem(R.drawable.ic_move, "Move to album", dividerBefore = true) {},
                    MenuItem(R.drawable.ic_lock, "Move to Locked folder") {},
                    MenuItem(R.drawable.ic_video, "Compress video", dividerBefore = true, enabled = false) {},
                ),
            )
        }
    }
}

/** Motion photo (mockup "Viewer, motion photo"): its tag under the top bar. Pairs with viewer_motionTag_keepsTheBarsPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerMotion() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {}, motion = true)
        }
    }
}

/** Grid tiles (mockup "Tile"): a photo, a video with its length, a motion photo with its icon. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 120)
@Composable
fun TileBadges() = MemoriaTheme {
    Surface {
        Row {
            Thumb(Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 0L, null), Modifier.size(120.dp))
            Thumb(Tile(2, android.net.Uri.parse("content://media/external/video/media/2"), 0L, 42_000L), Modifier.size(120.dp))
            Thumb(Tile(3, android.net.Uri.parse("content://media/external/images/media/3"), 0L, null, motion = true), Modifier.size(120.dp))
        }
    }
}

/** Video, playing (mockup "Player"): the player line over the actions row. Pairs with viewer_playerBar_keepsTheActionRowPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerVideo() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(
                true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {},
                playerBar = { PlayerBar(playing = true, position = 84_000, length = 190_000, onToggle = {}, onSeek = {}) },
            )
        }
    }
}

/** Video, cannot play (mockup "player-error"): the card on a scrim, the bars stay bright over it. */@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ViewerVideoFailed() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            PlayerFailed(videoTile(1)) {}
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {})
        }
    }
}

/** Viewer, sideways (mockup #viewer-landscape): the photo fills the frame, the bars clear the side camera cutout. */
@PreviewTest
@Preview(widthDp = 760, heightDp = 360)
@Composable
fun ViewerLandscape() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {})
        }
    }
}

/** Video, sideways (mockup #player-landscape): the player line reaches across, the four actions sit as one group. */
/** Viewer, sideways, details (mockup #viewer-landscape-details): a 560 px sheet on the bottom edge, the photo at its sides. */
@PreviewTest
@Preview(widthDp = 760, heightDp = 360)
@Composable
fun ViewerLandscapeDetails() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {})
            Box(
                Modifier.fillMaxWidth(landscapeSheetWidth).fillMaxHeight(landscapeSheetHeight)
                    .align(Alignment.BottomCenter)
                    .background(viewerBg, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
            ) {
                DetailsContent(
                    tile = Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
                    info = PhotoInfo("IMG_20261011_143201.jpg", "DCIM/Camera", 3_500_000, 4032, 3024, "Mountain View", "Pixel 9", "f/1.8 · 1/120 s · ISO 64 · 24 mm"),
                    faces = emptyList(),
                    names = emptyMap(),
                    zone = java.time.ZoneOffset.UTC,
                )
            }
        }
    }
}

/** Viewer, sideways, details scrolled up (mockup #viewer-landscape-details-up): the sheet has the whole frame and the bars step aside. */
@PreviewTest
@Preview(widthDp = 760, heightDp = 360)
@Composable
fun ViewerLandscapeDetailsUp() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            Box(
                Modifier.fillMaxWidth(landscapeSheetWidth).fillMaxHeight()
                    .align(Alignment.BottomCenter)
                    .background(viewerBg, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
            ) {
                DetailsContent(
                    tile = Tile(1, android.net.Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null),
                    info = PhotoInfo("IMG_20261011_143201.jpg", "DCIM/Camera", 3_500_000, 4032, 3024, "Mountain View", "Pixel 9", "f/1.8 · 1/120 s · ISO 64 · 24 mm"),
                    faces = emptyList(),
                    names = emptyMap(),
                    zone = java.time.ZoneOffset.UTC,
                )
            }
        }
    }
}

/** Video, sideways (mockup #player-landscape): the player line reaches across, the four actions sit as one group. */
@PreviewTest
@Preview(widthDp = 760, heightDp = 360)
@Composable
fun ViewerLandscapeVideo() = MemoriaTheme {
    Surface {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(viewerPhoto))
            ViewerChrome(
                true, "Sat, 11 Oct", "14:32", favorite = false, {}, {}, {}, {}, {},
                playerBar = { PlayerBar(playing = true, position = 84_000, length = 190_000, onToggle = {}, onSeek = {}) },
            )
        }
    }
}

/** Photos, selecting (mockup): the select top bar and the day circle, some tiles picked. Pairs with photos_selecting_keepsGridPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosSelect() = MemoriaTheme {
    val tiles = (1L..9L).map { Tile(it, android.net.Uri.parse("content://media/external/images/media/$it"), 0L, if (it % 3 == 0L) 42_000L else null, it == 2L) }
    val items: List<TimelineItem> = remember { listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + tiles }
    val selection = remember { PhotoSelection().apply { addAll(tiles.take(6)) } }
    Surface { PhotosContent(items, selection = selection, pickedSize = 18_400_000) }
}

private fun zoomItems(): List<TimelineItem> {
    var id = 0L
    return listOf(2026 to 10, 2026 to 9, 2026 to 8, 2025 to 12, 2025 to 11, 2025 to 10).flatMap { (y, m) ->
        val date = java.time.LocalDate.of(y, m, 11).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        listOf<TimelineItem>(Header("m$y-$m", "$m $y", true)) + (1..4).map { Tile(++id, android.net.Uri.parse("content://media/external/images/media/$id"), date, null) }
    }
}

/** Photos, months (mockup "Photos, months"): one collage tile per month under a year heading. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosMonths() = MemoriaTheme { Surface { PhotosContent(remember { zoomItems() }, zoom = ZoomLevel.Months) } }

/** Photos, view menu (mockup "Photos, view menu"): the three-dots button in the top bar, its menu open on Zoom, Layout and the Group similar photos switch, here on Months. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosViewMenu() = MemoriaTheme {
    Surface {
        Box {
            PhotosContent(remember { zoomItems() }, selection = PhotoSelection(), zoom = ZoomLevel.Months)
            Menu(true, onDismiss = {}, top = 64.dp, extra = { ZoomPicker(ZoomLevel.Months, {}); LayoutPicker(false, {}); GroupSimilarRow(true, {}) })
        }
    }
}

/** Photos, Immersive layout (mockup "Photos, Immersive layout"): no day headings, each month opens with its first cover. Pairs with photos_layoutPick_movesNothingAbove. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosImmersive() = MemoriaTheme {
    fun tile(id: Long) = Tile(id, android.net.Uri.parse("content://media/external/images/media/$id"), 0L, if (id == 4L) 42_000L else null, id == 2L)
    val items: List<TimelineItem> = remember {
        listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + (1L..7L).map { tile(it) } +
            listOf(Header("m2", "September 2026", true), Header("d2", "Sun, 28 Sep", false)) + (8L..13L).map { tile(it) }
    }
    Surface { PhotosContent(items, selection = PhotoSelection(), immersive = true) }
}

/** Photos, clusters (mockup "Photos, clusters"): tile 3 stands for photos 3 to 5, with the stack icon and its count. Pairs with photos_groupSimilar_clusterTileSameSize_andSwitchMovesNothingAbove. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosClusters() = MemoriaTheme {
    fun tile(id: Long) = Tile(id, android.net.Uri.parse("content://media/external/images/media/$id"), 0L, if (id == 7L) 42_000L else null, id == 2L)
    val heads = listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false))
    val all: List<TimelineItem> = remember { heads + (1L..9L).map { tile(it) } }
    val grouped: List<TimelineItem> = remember { heads + listOf(tile(1), tile(2), tile(3).copy(stack = listOf(tile(3), tile(4), tile(5))), tile(6), tile(7), tile(8), tile(9).copy(stack = (9L..20L).map { tile(it) })) }
    Surface { PhotosContent(all, grouped = grouped, selection = PhotoSelection()) }
}

private fun clusterView(): ClusterView {
    fun tile(id: Long) = Tile(id, android.net.Uri.parse("content://media/external/images/media/$id"), 1_760_000_000_000L + id, null, id == 2L)
    return ClusterView(tile(3), listOf(tile(1), tile(2), tile(4), tile(5)))
}

/** Cluster (mockup "Cluster"): the best photo big with its label, the others below. Pairs with cluster_loadingToLoaded_topBarStaysPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ClusterOpen() = MemoriaTheme { Surface { ClusterContent(remember { clusterView() }) } }

/** Cluster, selecting (mockup "Cluster, selecting"): the best photo and one more picked, the Select bar. Pairs with cluster_selecting_keepsThePhotosPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun ClusterSelect() = MemoriaTheme { Surface { ClusterContent(remember { clusterView() }, pick = Pick(setOf(3L, 4L), size = 6_100_000)) } }

/** Photos, years (mockup "Photos, years"): the same tile with the biggest text. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosYears() = MemoriaTheme { Surface { PhotosContent(remember { zoomItems() }, zoom = ZoomLevel.Years) } }

/** Photos, scrolled (mockup): the month pinned as a floating pill, photos around it. Pairs with photos_monthHeadingPinned_keepsItsHeight. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 800)
@Composable
fun PhotosMonthPinned() = MemoriaTheme {
    val tiles = (1L..80L).map { Tile(it, android.net.Uri.parse("content://media/external/images/media/$it"), 0L, null) }
    val items: List<TimelineItem> = remember { listOf(Header("m1", "October 2026", true), Header("d1", "Sat, 11 Oct", false)) + tiles }
    Surface { PhotosContent(items, grid = rememberLazyGridState(20)) }
}

/** Tabs, mid-swipe tabs and the Select bar (mockup "Tabs", "Select bar"): floating pills over the photos. Pairs with tabs_switching_keepsThemPut and selectBar_unfavorite_keepsActionsPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 360)
@Composable
fun FloatingBars() = MemoriaTheme {
    Surface {
        Column(Modifier.fillMaxSize().background(Color(0xFF9CC3E6)), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            Tabs({ 0f }, {}, {})
            Tabs({ 0.4f }, {}, {})
            SelectBar(true, {}, {}, {})
            SelectBar(false, {}, {}, {}, onMove = {})
        }
    }
}

private val fakeCategories = listOf("Pets" to 412, "Food" to 174, "Selfies" to 96, "Group photos" to 71, "Documents" to 58, "Night" to 44, "Sunsets" to 41).mapIndexed { i, (n, c) ->
    val tiles = List(c) { Tile(5000L + i * 1000 + it, android.net.Uri.parse("content://media/external/images/media/$it"), 0L, null) }
    Category(n.lowercase(), n, if (n == "Pets") listOf("cat", "dog") else emptyList(), tiles.first(), tiles)
}

private val fakeSearch = SearchData(
    people = listOf(fakePerson(1, "Dana"), fakePerson(2, "Arman"), fakePerson(3, "Bota"), fakePerson(4, "Mei")),
    hits = listOf(
        Hit(HitKind.person, "1", "Dana", "230 photos", face = fakeFace(100, 0.9f)),
        Hit(HitKind.album, "5", "Downloads", "33 items", cover = fakeAlbum(5, "Downloads", 1).tiles.first()),
        Hit(HitKind.category, "pets", "Pets", "412 photos", cover = fakeCategories[0].cover, words = fakeCategories[0].words),
        Hit(HitKind.category, "documents", "Documents", "58 photos", cover = fakeCategories[4].cover),
        Hit(HitKind.year, "m2025-12", "2025", "412 items"),
        Hit(HitKind.month, "m2025-12", "December 2025", "48 items"),
        Hit(HitKind.album, "6", "Camera", "1,204 items", cover = fakeAlbum(6, "Camera", 1).tiles.first()),
    ),
    types = listOf(Hit(HitKind.videos, "videos", "Videos"), Hit(HitKind.favorites, "favorites", "Favorites"), Hit(HitKind.album, "7", "Screenshots")),
)

/** Search (mockup): named people, types and recent. Pairs with search_loadingAndTyping_keepFieldPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun SearchStart() = MemoriaTheme { Surface { SearchContent(fakeSearch, "", recent = listOf(fakeSearch.hits[0], fakeSearch.hits[5], fakeSearch.hits[6])) } }

/** Search, typing (mockup): word-start hits, the typed letter in the accent. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun SearchTyping() = MemoriaTheme { Surface { SearchContent(fakeSearch, "d") } }

/** Search, typing two letters: a category found by one of its words shows that word before the count. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 400)
@Composable
fun SearchWordHit() = MemoriaTheme { Surface { SearchContent(fakeSearch, "do") } }

/** Categories (mockup). Pairs with categories_loadingToLoaded_titleStaysPut. */
@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun CategoriesGrid() = MemoriaTheme { Surface { CategoriesContent(fakeCategories) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 760)
@Composable
fun CategoriesLoading() = MemoriaTheme { Surface { CategoriesContent(null) } }

@PreviewTest
@Preview(widthDp = 360, heightDp = 400)
@Composable
fun SearchNoHits() = MemoriaTheme { Surface { SearchContent(fakeSearch, "xyz") } }
