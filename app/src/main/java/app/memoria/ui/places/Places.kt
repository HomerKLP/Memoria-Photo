package app.memoria.ui.places

import android.app.Application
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.lifecycle.viewmodel.compose.viewModel
import app.memoria.R
import app.memoria.data.Place
import app.memoria.data.Tile
import app.memoria.data.Visit
import app.memoria.data.count
import app.memoria.data.dates
import app.memoria.data.peopleSaved
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.Filter
import app.memoria.ui.common.FilterButton
import app.memoria.ui.common.FilterEmpty
import app.memoria.ui.common.Menu
import app.memoria.ui.common.MonthHeading
import app.memoria.ui.common.MonthSliderBox
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.SelectBar
import app.memoria.ui.common.TileImage
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.filterItems
import app.memoria.ui.common.keeps
import app.memoria.ui.common.lift
import app.memoria.ui.common.monthHeadingHeight
import app.memoria.ui.library.CoverTile
import app.memoria.ui.library.RowEnd
import app.memoria.ui.library.SectionHead
import app.memoria.ui.library.keepDrag
import app.memoria.ui.people.overSides
import app.memoria.ui.photos.FollowViewer
import app.memoria.ui.photos.Pick
import app.memoria.ui.photos.formatBytes
import app.memoria.ui.photos.rememberPick
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.runtime.LaunchedEffect
import app.memoria.ui.common.topBarHeight
import app.memoria.data.placeCounts
import app.memoria.data.placeNote
import app.memoria.data.peopleIn
import app.memoria.data.Person
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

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

/** The latest place, then every town in the user's order (a drag), then most photos first. Layout per docs/design.html "Places". */
@Composable
fun PlacesScreen(onBack: () -> Unit, onOpenPlace: (Int) -> Unit, reload: Int = 0) {
    val context = LocalContext.current
    val model = viewModel { PlacesViewModel(context.applicationContext as Application) }
    val saved by peopleSaved.collectAsState()
    LaunchedEffect(saved, reload) { model.load(saved, reload) }
    val data by model.data.collectAsState()
    PlacesContent(data?.places, onBack, onOpenPlace, onReorder = model::reorder, latest = data?.latest)
}

@Composable
fun PlacesContent(places: List<Place>?, onBack: () -> Unit = {}, onOpenPlace: (Int) -> Unit = {}, onReorder: (List<Place>) -> Unit = {}, latest: Visit? = null) {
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
        // nothing under the bar while loading: a "Latest place" card that comes later would move the rest
        else if (places != null) LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.testTag("placesGrid"), state = gridState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp), // + 12 under the last card
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (latest != null) item("latest", { GridItemSpan(maxLineSpan) }) {
                Column {
                    Box(Modifier.overSides()) { SectionHead("Latest place", hint = latest.dates()) }
                    PlaceCard(latest.place, count(latest.place.tiles.size, "photo"), Modifier.testTag("latestCard").clickable { onOpenPlace(latest.place.id) }, big = true)
                }
            }
            item("head", { GridItemSpan(maxLineSpan) }) { Box(Modifier.overSides()) { SectionHead("All places", hint = "Hold and drag to reorder") } }
            items(order, key = { it.id }) { p ->
                ReorderableItem(reorder, p.id, animateItemModifier = Modifier.animateItem(fadeInSpec = null)) { lifted ->
                    PlaceCard(
                        p, "${p.tiles.size}",
                        Modifier.padding(bottom = 12.dp).longPressDraggableHandle(onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) })
                            .lift(lifted, RoundedCornerShape(16.dp))
                            .testTag("placeTile").clickable { if (!reorder.isAnyItemDragging) onOpenPlace(p.id) }, // a lift dropped in place is not a tap
                    )
                }
            }
        }
    }
}

/** One town's photos by month, the month pinned on top, like Videos, with the town's scene above them if it has one. Tap opens the viewer. */
@Composable
fun PlaceScreen(id: Int, onBack: () -> Unit, onOpen: (List<Tile>, Tile) -> Unit) {
    val context = LocalContext.current
    val pick = rememberPick()
    val model = viewModel { PlaceViewModel(context.applicationContext as Application, id) }
    LaunchedEffect(pick.changes) { model.load() }
    // the last photo of the place was deleted: the town is gone, so close instead of a blank page
    LaunchedEffect(model.gone) { if (model.gone) onBack() }
    // All until you leave the screen
    var filter by remember { mutableStateOf(Filter.All) }
    val people by model.people.collectAsState()
    val place = model.place
    val with = remember(place, people) { place?.let { peopleIn(it, people?.people.orEmpty()) }.orEmpty() }
    PlaceContent(place, onBack, onOpen, pick, filter, { filter = it }, people = with)
}

/** With a scene the grid fills the screen and the bar floats on it: clear over the scene, solid once the scene is gone or while selecting. [people] show on a scene only. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceContent(
    place: Place?, onBack: () -> Unit = {}, onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> }, pick: Pick = Pick(null),
    filter: Filter = Filter.All, onFilter: (Filter) -> Unit = {}, filterable: Boolean = true,
    people: List<Person> = emptyList(),
) {
    val p = place
    val sel = pick.ids
    if (sel != null) BackHandler { pick.set(null) }
    val scene = rememberScene(p?.id ?: 0)
    val month = DateTimeFormatter.ofPattern("LLLL yyyy")
    val zone = ZoneId.systemDefault()
    // the filter narrows the grid only; the title keeps the place's totals
    val shown = remember(p?.tiles, filter) { p?.tiles.orEmpty().filter { filter.keeps(it) } }
    val noMatch = filter != Filter.All && shown.isEmpty()
    // one (grid item index, month name) per month heading, so the slider can jump to it; the scene, if any, comes first
    val groups = remember(shown) {
        shown.groupBy { month.format(Instant.ofEpochMilli(it.date).atZone(zone)) }.entries.toList()
    }
    val months = remember(groups, scene != null) {
        var i = if (scene != null) 1 else 0
        groups.map { (m, tiles) -> (i to m).also { i += 1 + tiles.size } }
    }
    var filtering by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    FollowViewer(grid, shown)
    val density = LocalDensity.current
    // the scene has scrolled up to the bar, all but its last 24 dp, which have the page's color
    val passed by remember(grid, density) {
        derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > with(density) { (sceneText - 24.dp).toPx() } + sceneArtHeight(grid.layoutInfo.viewportSize.width) }
    }
    val clear = scene != null && !passed && sel == null

    @Composable
    fun Bar() = Crossfade(if (sel != null) 2 else if (clear) 0 else 1, Modifier.fillMaxWidth(), animationSpec = MotionSpec.swap(), label = "topBar") { mode ->
        if (mode == 2) TopBar(
            "${sel.orEmpty().size} selected", "${p?.name} · ${formatBytes(pick.size)}",
            onBack = { pick.set(null) }, backIcon = R.drawable.ic_close, backLabel = "Cancel",
        ) {
            if (p != null && sel.orEmpty().size < shown.size) TextButton({ pick.set(shown.map { it.id }.toSet()) }) { Text("Select all") }
        }
        else CompositionLocalProvider(LocalContentColor provides (scene?.ink?.takeIf { mode == 0 } ?: LocalContentColor.current)) {
            // " " while loading: an empty title may measure to nothing and the grid would jump. On the scene the name is under the bar
            TopBar(
                p?.name?.takeIf { mode == 1 }?.ifEmpty { " " } ?: " ", p?.takeIf { mode == 1 }?.let { placeCounts(it) }, onBack = onBack,
                trailing = { if (filterable) FilterButton(filter) { filtering = true } },
            )
        }
    }

    // [bar]: the height of the bar floating on the grid
    @Composable
    fun Photos(modifier: Modifier, bar: Dp) = Box(modifier) {
        // nothing matches the filter: the empty state takes the grid's place, the icon stays. Under a scene it takes the photos' place
        if (noMatch && scene == null) FilterEmpty(filter, "This place")
        else MonthSliderBox(grid = grid, months = months, enabled = sel == null, top = bar + monthHeadingHeight(below = 12.dp), modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.testTag("placeGrid"), state = grid,
                contentPadding = PaddingValues(top = bar, bottom = if (sel != null) 72.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                // "opener": a swipe in the viewer must not take it for a pinned month
                if (scene != null && p != null) item("scene", { GridItemSpan(maxLineSpan) }, contentType = "opener") {
                    Column {
                        PlaceHero(p.name, placeNote(p), scene, bar) { if (grid.firstVisibleItemIndex > 0) Int.MAX_VALUE else grid.firstVisibleItemScrollOffset }
                        if (people.isNotEmpty()) WithRow(people)
                        if (noMatch) FilterEmpty(filter, "This place")
                    }
                }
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
        // the Select bar floats over the grid, so nothing moves when it comes in
        if (sel != null) {
            val picked = shown.filter { it.id in sel }
            SelectBar(picked.isNotEmpty() && picked.all { it.favorite }, { pick.share(picked) }, { pick.favorite(picked) }, { pick.delete(picked) }, onLock = { pick.lock(picked) }, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (scene == null) Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Bar()
            Photos(Modifier.weight(1f), 0.dp)
        }
        else {
            // IgnoringVisibility: the viewer hides the status bar, and the grid behind it must not move
            val status = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
            Photos(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)), status + topBarHeight())
            val solid by animateFloatAsState(if (clear) 0f else 1f, MotionSpec.swap(), label = "barColor")
            val page = MaterialTheme.colorScheme.background
            Box(
                Modifier.testTag("placeBar").drawBehind { drawRect(page, alpha = solid) }
                    .then(if (clear) Modifier else Modifier.pointerInput(Unit) {}) // a tap between the buttons must not reach the photo under a solid bar
                    .padding(top = status),
            ) { Bar() }
        }
        // the Filter is Places' only trailing button, so its menu sits at the right edge, like More's
        Menu(filtering, onDismiss = { filtering = false }, items = filterItems(filter) { filtering = false; onFilter(it) }, end = 8.dp)
    }
}
