package app.memoria.ui.places

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.memoria.R
import app.memoria.data.Db
import app.memoria.data.LibraryRepository
import app.memoria.data.PhotoRow
import app.memoria.data.Tile
import app.memoria.data.TileImage
import app.memoria.data.peopleSaved
import app.memoria.data.photosAndVideos
import app.memoria.data.photosByIds
import app.memoria.data.saveItemOrder
import app.memoria.ui.categories.Tag
import app.memoria.ui.categories.niceScores
import app.memoria.ui.common.CloseWhenEmpty
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.Filter
import app.memoria.ui.common.FilterButton
import app.memoria.ui.common.FilterEmpty
import app.memoria.ui.common.Menu
import app.memoria.ui.common.MonthHeading
import app.memoria.ui.common.MonthSliderBox
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.SelectBar
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.cachedProduceState
import app.memoria.ui.common.filterItems
import app.memoria.ui.common.keeps
import app.memoria.ui.common.lift
import app.memoria.ui.common.monthHeadingHeight
import app.memoria.ui.library.CoverTile
import app.memoria.ui.library.RowEnd
import app.memoria.ui.library.SectionHead
import app.memoria.ui.library.keepDrag
import app.memoria.ui.photos.FollowViewer
import app.memoria.ui.photos.Pick
import app.memoria.ui.photos.formatBytes
import app.memoria.ui.photos.rememberPick
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/** GeoNames towns of 1000+ people, city districts left out (decisions.md). `assets/towns.tsv` comes from `bench/places.py towns`. */
class Towns(val id: IntArray, val name: Array<String>, val lat: FloatArray, val lon: FloatArray) {
    /** Index of the nearest town. */
    fun nearest(la: Double, lo: Double): Int {
        val k = cos(Math.toRadians(la)) // flat-earth distance: fine at town distances, and only the order matters
        var best = 0
        var bestD = Double.MAX_VALUE
        for (i in id.indices) {
            val dy = lat[i] - la
            val dx = abs(lon[i] - lo).let { if (it > 180) 360 - it else it } * k
            val d = dy * dy + dx * dx
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    companion object {
        fun parse(lines: List<String>): Towns {
            val rows = lines.filter { it.isNotEmpty() }.map { it.split('\t') }
            return Towns(
                IntArray(rows.size) { rows[it][0].toInt() }, Array(rows.size) { rows[it][1] },
                FloatArray(rows.size) { rows[it][2].toFloat() }, FloatArray(rows.size) { rows[it][3].toFloat() },
            )
        }

        @Volatile private var loaded: Towns? = null

        /** Parsed once per process (~140k towns), shared by the index worker and the viewer. */
        fun load(context: Context) = loaded ?: synchronized(this) {
            loaded ?: parse(context.assets.open("towns.tsv").bufferedReader().readLines()).also { loaded = it }
        }
    }
}

/** Photo GPS from the original file (MediaStore hides it since Android 10), null if it has none. Blocking. */
fun photoGps(context: Context, uri: Uri): Pair<Double, Double>? =
    runCatching { context.contentResolver.openInputStream(MediaStore.setRequireOriginal(uri))!!.use { ExifInterface(it) } }.getOrNull()?.let { photoGps(it) }

/** GPS from [exif], null if it has none. */
fun photoGps(exif: ExifInterface): Pair<Double, Double>? {
    val ll = exif.latLong ?: return null
    if (ll[0] == 0.0 && ll[1] == 0.0) return null // some cameras write 0,0 when they have no GPS
    return ll[0] to ll[1]
}

/** A town and its photos, newest first. [cover] is the photo the tagger finds most like a nice place, else the newest. */
class Place(val id: Int, val name: String, val tiles: List<Tile>, val cover: Tile? = null)

/** Towns of the indexed photos, most photos first. Photos only: videos have no town yet. [tiles] drops photos gone from the phone. */
fun places(rows: List<PhotoRow>, tiles: List<Tile>, scores: Map<Long, Float> = emptyMap()): List<Place> {
    val byId = tiles.associateBy { it.id }
    return rows.groupBy { it.townId!! }
        .mapNotNull { (id, r) -> r.mapNotNull { byId[it.id] }.takeIf { it.isNotEmpty() }?.let { t ->
            val sorted = t.sortedByDescending { it.date }
            Place(id, r[0].town!!, sorted, sorted.maxByOrNull { scores[it.id] ?: Float.NEGATIVE_INFINITY })
        } }
        .sortedByDescending { it.tiles.size }
}

/** Library's Places row: up to 12 towns, most photos first, as 153 x 115 dp tiles (4:3, the height of the Categories tiles), then the round arrow. null (loading) or no places yet: grey tiles hold the space. */
@Composable
fun PlaceRow(places: List<Place>?, onOpen: (Int) -> Unit, onSeeAll: () -> Unit) {
    val shown: List<Place?> = places?.take(12)?.takeIf { it.isNotEmpty() } ?: List(3) { null }
    LazyRow(
        Modifier.testTag("placeRow").nestedScroll(keepDrag).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(shown) { p ->
            if (p == null) CoverTile(null, "", "", Modifier.width(153.dp), ratio = 4 / 3f)
            else CoverTile(p.cover, p.name, "${p.tiles.size}", Modifier.width(153.dp).clickable { onOpen(p.id) }, ratio = 4 / 3f)
        }
        if (places.orEmpty().isNotEmpty()) item { RowEnd(onSeeAll) }
    }
}

/** Every town in the user's order (a drag), then most photos first. Layout per docs/design.html "Places". Reuses Library's snapshot (see [LibraryRepository.load]). */
@Composable
fun PlacesScreen(onBack: () -> Unit, onOpenPlace: (Int) -> Unit, reload: Int = 0) {
    val context = LocalContext.current
    val saved by peopleSaved.collectAsState()
    LaunchedEffect(saved, reload) { LibraryRepository.load(context, saved, reload) }
    val data by LibraryRepository.data.collectAsState()
    val places = data?.places
    val scope = rememberCoroutineScope()
    PlacesContent(places, onBack, onOpenPlace, onReorder = { list ->
        // Places and Library start from the new order on their next frame, before any load
        LibraryRepository.change { it.copy(places = list) }
        scope.launch { saveItemOrder(context, "places", list.map { "${it.id}" }) }
    })
}

@Composable
fun PlacesContent(places: List<Place>?, onBack: () -> Unit = {}, onOpenPlace: (Int) -> Unit = {}, onReorder: (List<Place>) -> Unit = {}) {
    // the order while dragging; the next load starts it over from the saved one. [saved]: the last order given to onReorder
    var order by remember(places) { mutableStateOf(places.orEmpty()) }
    var saved by remember(places) { mutableStateOf(places.orEmpty()) }
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    val reorder = rememberReorderableLazyGridState(gridState) { from, to ->
        order = order.toMutableList().apply { add(indexOfFirst { it.id == to.key }, removeAt(indexOfFirst { it.id == from.key })) }
    }
    // saved on drop, here and not in the handle's onDragStopped: the handle keeps its first lambda, which can hold an old [order]
    LaunchedEffect(reorder.isAnyItemDragging) { if (!reorder.isAnyItemDragging && order != saved) { saved = order; onReorder(order) } }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(
            "Places",
            places?.let { p -> if (p.isEmpty()) "None yet" else "${p.size} places · ${p.sumOf { it.tiles.size }} photos" },
            onBack = onBack,
        )
        // loaded and empty: the index read every photo and none has a location (mockup "Places, empty")
        if (places != null && places.isEmpty()) EmptyState(
            R.drawable.ic_pin, "No places yet",
            "Photos with a location show up here, by town. For new ones, turn on location in your camera app",
        )
        else {
            // shown while loading too, so the grid never moves down under it
            SectionHead("Towns", hint = "Hold and drag to reorder")
            LazyVerticalGrid(
                GridCells.Fixed(3), state = gridState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(order, key = { it.id }) { p ->
                    ReorderableItem(reorder, p.id, animateItemModifier = Modifier.animateItem(fadeInSpec = null)) { lifted ->
                        CoverTile(
                            p.cover, p.name, "${p.tiles.size}",
                            Modifier.longPressDraggableHandle(onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) })
                                .lift(lifted, RoundedCornerShape(12.dp))
                                .testTag("placeTile").clickable { if (!reorder.isAnyItemDragging) onOpenPlace(p.id) }, // a lift dropped in place is not a tap
                        )
                    }
                }
            }
        }
    }
}

/** One town's photos by month, the month pinned on top, like Videos. Tap opens the viewer. */
@Composable
fun PlaceScreen(id: Int, onBack: () -> Unit, onOpen: (List<Tile>, Tile) -> Unit) {
    val context = LocalContext.current
    val pick = rememberPick()
    val place by cachedProduceState("place$id", pick.changes, isEmpty = { it.tiles.isEmpty() }) {
        // this town's photos and tags only, no scan of the whole library
        withContext(Dispatchers.IO) {
            val dao = Db.get(context).index()
            Tag.load(context) // sets Tag.stamp
            dao.photosIn(id).let { rows -> places(rows, photosByIds(context, rows.map { it.id }), niceScores(dao.tagsInTown(id, Tag.stamp))) }
        }.firstOrNull() ?: Place(id, "", emptyList())
    }
    // the last photo of the place was deleted: the town is gone, so close instead of a blank page
    CloseWhenEmpty(place, place?.tiles?.isEmpty() == true, onBack)
    // All until you leave the screen
    var filter by remember { mutableStateOf(Filter.All) }
    PlaceContent(place, onBack, onOpen, pick, filter, { filter = it })
}

@Composable
fun PlaceContent(
    place: Place?, onBack: () -> Unit = {}, onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> }, pick: Pick = Pick(null),
    filter: Filter = Filter.All, onFilter: (Filter) -> Unit = {}, filterable: Boolean = true,
) {
    val p = place
    val sel = pick.ids
    if (sel != null) BackHandler { pick.set(null) }
    val month = DateTimeFormatter.ofPattern("LLLL yyyy")
    val zone = ZoneId.systemDefault()
    // the filter narrows the grid only; the title keeps the place's totals
    val shown = remember(p?.tiles, filter) { p?.tiles.orEmpty().filter { filter.keeps(it) } }
    // one (grid item index, month name) per month heading, so the slider can jump to it
    val groups = remember(shown) {
        shown.groupBy { month.format(Instant.ofEpochMilli(it.date).atZone(zone)) }.entries.toList()
    }
    val months = remember(groups) {
        var i = 0
        groups.map { (m, tiles) -> (i to m).also { i += 1 + tiles.size } }
    }
    var filtering by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Crossfade(sel != null, Modifier.fillMaxWidth(), animationSpec = MotionSpec.swap(), label = "topBar") { on ->
                if (on) TopBar(
                    "${sel.orEmpty().size} selected", "${p?.name} · ${formatBytes(pick.size)}",
                    onBack = { pick.set(null) }, backIcon = R.drawable.ic_close, backLabel = "Cancel",
                ) {
                    if (p != null && sel.orEmpty().size < shown.size) TextButton({ pick.set(shown.map { it.id }.toSet()) }) { Text("Select all") }
                }
                // " " while loading: an empty title may measure to nothing and the grid would jump
                else TopBar(
                    p?.name?.ifEmpty { " " } ?: " ", p?.let { val v = it.tiles.count { t -> t.duration != null }; photosAndVideos(it.tiles.size - v, v) }, onBack = onBack,
                    trailing = { if (filterable) FilterButton(filter) { filtering = true } },
                )
            }
            val grid = rememberLazyGridState()
            FollowViewer(grid, shown)
            // the Select bar floats over the grid, so nothing moves when it comes in
            Box(Modifier.weight(1f)) {
                // nothing matches the filter: the empty state takes the grid's place, the icon stays
                if (filter != Filter.All && shown.isEmpty()) FilterEmpty(filter, "This place")
                else MonthSliderBox(grid = grid, months = months, enabled = sel == null, top = monthHeadingHeight(below = 12.dp), modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        GridCells.Fixed(3), Modifier.testTag("placeGrid"), state = grid,
                        contentPadding = PaddingValues(bottom = if (sel != null) 72.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        groups.forEach { (m, tiles) ->
                            stickyHeader(key = m, contentType = "month") { MonthHeading(m, m, grid, below = 12.dp) }
                            items(tiles, key = { it.id }) { t ->
                                val on = sel != null && t.id in sel
                                TileImage(
                                    t,
                                    Modifier.combinedClickable(
                                        onClick = { if (sel == null) onOpen(shown, t) else pick.set(if (on) sel - t.id else sel + t.id) },
                                        onLongClick = { pick.set(sel.orEmpty() + t.id) },
                                    ).testTag("tile-${t.id}").animateItem(fadeInSpec = null), // no fade in: a first load shows at once
                                    selecting = sel != null, selected = on,
                                )
                            }
                        }
                    }
                }
                if (sel != null) {
                    val picked = shown.filter { it.id in sel }
                    SelectBar(picked.isNotEmpty() && picked.all { it.favorite }, { pick.share(picked) }, { pick.favorite(picked) }, { pick.delete(picked) }, onLock = { pick.lock(picked) }, modifier = Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        // the Filter is Places' only trailing button, so its menu sits at the right edge, like More's
        Menu(filtering, onDismiss = { filtering = false }, items = filterItems(filter) { filtering = false; onFilter(it) }, end = 8.dp)
    }
}
