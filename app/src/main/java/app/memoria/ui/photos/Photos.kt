package app.memoria.ui.photos

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalWindowInfo
import app.memoria.AppLog
import app.memoria.R
import app.memoria.data.Db
import app.memoria.data.Header
import app.memoria.data.PhotoClusterRow
import app.memoria.data.Tile
import app.memoria.data.TileImage
import app.memoria.data.TimelineItem
import app.memoria.data.clustersSaved
import app.memoria.data.findActivity
import app.memoria.data.group
import app.memoria.data.groupClusters
import app.memoria.data.timeline
import app.memoria.ui.categories.scoredTags
import app.memoria.ui.categories.tagScores
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.Menu
import app.memoria.ui.common.MonthHeading
import app.memoria.ui.common.MonthSliderBox
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.monthHeadingHeight
import app.memoria.ui.common.rememberMediaAsk
import kotlin.math.roundToInt
import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animate
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Job
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Shown at once when the tab opens again, then replaced by a fresh query
var lastTimeline: List<TimelineItem>? = null
var lastFavorites: List<TimelineItem>? = null
private var lastClusters: List<PhotoClusterRow>? = null // the saved clusters, shown at once when the tab opens again
private var lastCovers: Pair<Map<Long, Map<String, Float>>, Map<Long, FloatArray>> = emptyMap<Long, Map<String, Float>>() to emptyMap() // what the covers of months and years are picked from, so they do not swap when it loads

/** Replaces tiles in the cached timelines after a change, so the grid and viewer see them on the next open. One pass for any number. */
fun updateTiles(tiles: List<Tile>) {
    if (tiles.isEmpty()) return
    val byId = tiles.associateBy { it.id }
    lastTimeline = lastTimeline?.map { if (it is Tile) byId[it.id] ?: it else it }
    lastFavorites = lastFavorites?.map { if (it is Tile) byId[it.id] ?: it else it }
}

/** Drops trashed tiles from the cached timelines, so the grid does not flash them before the reload. */
fun forgetTiles(ids: Set<Long>) {
    lastTimeline = lastTimeline?.filterNot { it is Tile && it.id in ids }
    lastFavorites = lastFavorites?.filterNot { it is Tile && it.id in ids }
}

/** Goes up on every photo edit (the viewer or select mode), so the screens showing it reload. */
var viewerEdits by mutableIntStateOf(0)

/** Where each grid tile is on screen, so the viewer can grow a photo out of it and shrink it back in. */
val tileSpots = HashMap<Long, LayoutCoordinates>()

/** The photo open in the viewer; its tile stays empty, since the viewer draws it. */
var viewerTile by mutableStateOf<Long?>(null)

/** The viewer just left a photo in its tile at [velocity] (of `shown`, per second): the tile finishes the bounce. */
class Landing(val id: Long, val velocity: Float, val at: Long = System.currentTimeMillis())

var landing by mutableStateOf<Landing?>(null)

/** How far the viewer is open, 0 to 1; the page under it blurs with it. */
var viewerOpen by mutableFloatStateOf(0f)

/**
 * A tab-tap scroll to the top is running. Tiles that fly by don't start a thumbnail decode; they load
 * once it settles, so the fly-by stays cheap instead of decoding (and dropping frames) on the way up.
 */
var fastScrolling by mutableStateOf(false)

/**
 * Keeps the viewer's photo in view in [grid], whose tiles come in [order], so closing the viewer lands in its tile.
 * Only after a swipe: on open the grid stays put, since the photo is growing out of its tile.
 * [enabled] false: the grid sits under another screen, whose own grid follows the viewer.
 */
@Composable
fun FollowViewer(grid: LazyGridState, order: List<Tile>, enabled: () -> Boolean = { true }) {
    val tiles by rememberUpdatedState(order)
    val follow by rememberUpdatedState(enabled)
    LaunchedEffect(grid) {
        var last: Long? = null
        snapshotFlow { viewerTile }.collectLatest { id ->
            val swiped = last != null
            last = id
            if (swiped && id != null && follow()) grid.reveal(id, tiles)
        }
    }
}

/** Scrolls until the tile of [photo] (its group's tile, when the photo is in one) is fully in view and not under a pinned month header. */
private suspend fun LazyGridState.reveal(photo: Long, order: List<Tile>) {
    val at = order.indexOfFirst { t -> t.group.any { it.id == photo } }
    if (at < 0) return
    val id = order[at].id
    repeat(50) {
        val info = layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == id }
        if (item == null) {
            val seen = info.visibleItemsInfo.firstOrNull { it.key is Long }?.let { v -> order.indexOfFirst { it.id == v.key } } ?: return
            scrollBy(if (at < seen) -info.viewportSize.height.toFloat() else info.viewportSize.height.toFloat())
            return@repeat
        }
        // tile keys are Long, header keys are not; a pinned header is drawn where the content starts (offset 0,
        // under the top padding), with tiles passing under it
        val top = info.visibleItemsInfo.filter { it.key !is Long && it.contentType != "opener" && it.offset.y <= 0 }
            .maxOfOrNull { maxOf(it.offset.y, 0) + it.size.height } ?: 0
        val below = item.offset.y + item.size.height - info.viewportEndOffset
        if (item.offset.y < top) animateScrollBy((item.offset.y - top).toFloat())
        else if (below > 0) animateScrollBy(below.toFloat())
        return
    }
}

/**
 * Writes MediaStore's own favorite flag. Throws SecurityException for photos the app does not own:
 * the caller then asks the user once through MediaStore.createFavoriteRequest.
 */
fun setFavorite(context: Context, tile: Tile, favorite: Boolean) {
    context.contentResolver.update(tile.uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_FAVORITE, if (favorite) 1 else 0) }, null, null)
}

@Composable
fun PhotosScreen(
    favoritesOnly: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpen: (List<Tile>, Tile) -> Unit,
    onOpenCluster: (Tile) -> Unit = {},
    grid: LazyGridState = rememberLazyGridState(),
    selection: PhotoSelection? = null,
    reload: Int = 0,
    onSearch: () -> Unit = {},
    scrollToTop: Int = 0,
    onTop: () -> Boolean = { true },
    onPinchStart: () -> Unit = {},
    canPinch: () -> Boolean = { true },
    away: Boolean = false,
) {
    val context = LocalContext.current
    val media = arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    val perms = media + Manifest.permission.ACCESS_MEDIA_LOCATION // photo GPS, optional
    fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(media.all(::has)) }
    // After two no's Android stops asking, so the button opens the app's settings page instead
    var blocked by remember { mutableStateOf(false) }
    // Media management, last of the first-open questions; with no photos allowed there is nothing to change yet
    val mediaAsk = rememberMediaAsk()
    val askMedia = { if (!favoritesOnly && granted) mediaAsk() }
    // the face search notification, optional: asked once, after the photos dialog, so a no is never asked again
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { AppLog.i("photos: notifications ${if (it) "allowed" else "denied"}"); askMedia() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = media.all(::has)
        AppLog.i("photos: media permission ${if (granted) "granted" else "denied"}")
        // ponytail: a first dialog closed with Back reads as blocked too; Open settings still lets the user allow
        blocked = !granted && context.findActivity()?.let { a -> media.none(a::shouldShowRequestPermissionRationale) } == true
        if (!has(Manifest.permission.POST_NOTIFICATIONS)) notify.launch(Manifest.permission.POST_NOTIFICATIONS) else askMedia()
    }
    LaunchedEffect(Unit) { if (!perms.all(::has)) ask.launch(perms) else askMedia() }
    val onAsk = {
        if (blocked) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        else ask.launch(perms)
    }
    val pick = rememberPick() // Favorites only, the timeline has its own select mode
    // New photos while the tab is open: reload once the burst of changes has been quiet.
    // In the background only note it, and reload once on return.
    var mediaChanges by remember { mutableIntStateOf(0) }
    var missed by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(context, lifecycle) {
        val handler = Handler(Looper.getMainLooper())
        val bump = Runnable { if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mediaChanges++ else missed = true }
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                handler.removeCallbacks(bump)
                // 300 ms: enough to swallow a burst, short enough that a single new photo shows at once
                handler.postDelayed(bump, 300)
            }
        }
        context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
            handler.removeCallbacks(bump)
        }
    }
    LifecycleStartEffect(Unit) {
        granted = media.all(::has) // back from the settings page
        if (missed) { missed = false; mediaChanges++ }
        onStopOrDispose {}
    }
    val items by produceState(if (favoritesOnly) lastFavorites else lastTimeline, granted, reload, pick.changes, mediaChanges) {
        if (granted) value = withContext(Dispatchers.IO) { timeline(context, favoritesOnly) }
            .also { if (favoritesOnly) lastFavorites = it else lastTimeline = it }
    }
    ReportDrawnWhen { items != null } // "fully drawn" for startup timing (bench/perf.py)
    if (favoritesOnly) {
        FavoritesContent(
            favorites = items?.let(::groupFavorites),
            granted = granted,
            blocked = blocked,
            onAsk = onAsk,
            onBack = onBack ?: {},
            onOpen = onOpen,
            pick = pick,
        )
        return
    }
    // Group similar photos (the view menu): on by default. The Days grid waits for the saved clusters, so a tile never swaps for its cluster after the first frame
    val view = remember { context.getSharedPreferences("view", Context.MODE_PRIVATE) }
    var groupSimilar by remember { mutableStateOf(view.getBoolean("groupSimilar", true)) }
    var immersive by remember { mutableStateOf(view.getBoolean("immersive", false)) } // the view menu's Layout: Classic unless picked
    val savedClusters by clustersSaved.collectAsState()
    val clusters by produceState(lastClusters, savedClusters) {
        value = withContext(Dispatchers.IO) { Db.get(context).index().clusters() }.also { lastClusters = it }
    }
    val grouped = remember(items, clusters, groupSimilar) { if (groupSimilar) clusters?.let { c -> items?.let { groupClusters(it, c) } } else null }
    // loaded at any level, so the first zoom to months already has the vectors and its covers do not swap
    val covers by produceState(lastCovers, items) {
        val all = items
        if (all != null) {
            // off the main thread: tagScores and coverPoolIds took 9 and 20 ms of it at start-up
            value = withContext(Dispatchers.Default) {
                val rows = scoredTags(context).second
                val scores = traced("tagScores") { tagScores(rows) }
                val pool = traced("coverPoolIds") { coverPoolIds(all, scores) }
                scores to coverVectors(context, pool)
            }.also { lastCovers = it }
        }
    }
    // total bytes of the picked tiles, for the select top bar
    val pickedSize by produceState(0L, selection?.ids) {
        value = selection?.ids?.takeIf { it.isNotEmpty() }?.let { withContext(Dispatchers.IO) { selectedSize(context, it) } } ?: 0L
    }
    PhotosContent(
        items = if (groupSimilar && clusters == null) null else items,
        grouped = grouped,
        groupSimilar = groupSimilar,
        onGroupSimilar = { groupSimilar = it; view.edit().putBoolean("groupSimilar", it).apply(); AppLog.i("photos: group similar ${if (it) "on" else "off"}") },
        immersive = immersive,
        onImmersive = { immersive = it; view.edit().putBoolean("immersive", it).apply(); AppLog.i("photos: layout ${if (it) "immersive" else "classic"}") },
        granted = granted,
        blocked = blocked,
        onAsk = onAsk,
        onOpen = onOpen,
        onOpenCluster = onOpenCluster,
        grid = grid,
        selection = selection,
        pickedSize = pickedSize,
        onSearch = onSearch,
        scrollToTop = scrollToTop,
        onTop = onTop,
        zoom = photosZoom,
        onZoom = { photosZoom = it },
        onPinchStart = onPinchStart,
        canPinch = canPinch,
        away = away,
        scores = covers.first,
        vectors = covers.second,
    )
}

/** Photos layout per docs/design.html: the timeline, the months slider and the select mode. No MediaStore, so previews and tests render it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotosContent(
    items: List<TimelineItem>?,
    grouped: List<TimelineItem>? = null, // the Days grid with clusters ([groupClusters]); null: every photo is a tile
    groupSimilar: Boolean = true,
    onGroupSimilar: (Boolean) -> Unit = {},
    immersive: Boolean = false, // the Days grid with month openers and no day headings (mockup "Photos in the Immersive layout")
    onImmersive: (Boolean) -> Unit = {},
    granted: Boolean = true,
    blocked: Boolean = false,
    onAsk: () -> Unit = {},
    onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> },
    onOpenCluster: (Tile) -> Unit = {}, // a tap on a cluster tile
    grid: LazyGridState = rememberLazyGridState(),
    selection: PhotoSelection? = null,
    pickedSize: Long = 0L,
    onSearch: () -> Unit = {},
    // The New album picker opens already in select mode (empty pick), under its own title and bar:
    forceSelecting: Boolean? = null,
    titleWhileSelecting: String? = null,
    onSelectBack: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    scrollToTop: Int = 0,
    onTop: () -> Boolean = { true }, // false while another screen covers the tab
    zoom: ZoomLevel = ZoomLevel.Days, // months and years: one tile each, covers picked by favorite, then `nice` score, then other subjects
    onZoom: (ZoomLevel) -> Unit = {},
    onPinchStart: () -> Unit = {}, // the tab pager goes back to its page: the first finger may have slid it
    canPinch: () -> Boolean = { true }, // asked at every touch event: false while the tab pager leaves Photos
    away: Boolean = false, // the tab pager is moving or on Library: the view menu closes, and stays closed on the way back
    scores: Map<Long, Map<String, Float>> = emptyMap(),
    vectors: Map<Long, FloatArray> = emptyMap(), // the twin check of the covers
) {
    val full = items.orEmpty() // months and years count every photo
    val picker = forceSelecting != null // New album: always selecting, under its own title bar and footer
    val wall = immersive && !picker // the album picker always keeps its day headings
    val list = (grouped ?: full).let { l -> if (wall) l.filterNot { it is Header && !it.month } else l }
    val photos = list.filterIsInstance<Tile>()
    val allPhotos = full.filterIsInstance<Tile>() // the viewer swipes through every photo, cluster or not
    val tabs = selection != null // the main tab supports select mode; Favorites passes none
    val selecting = forceSelecting ?: (selection?.active == true)
    val selectedIds = selection?.ids.orEmpty()
    // One entry per month header: the grid item a month starts at (the tab's wordmark is item 0), and its name for the slider
    val months = remember(list, picker) { list.mapIndexedNotNull { i, x -> if (x is Header && x.month) i + (if (picker) 0 else 1) to x.text else null } }
    // select mode and the album picker work on days only
    val level = if (selecting || picker) ZoomLevel.Days else zoom
    val monthsGrid = rememberLazyGridState()
    val yearsGrid = rememberLazyGridState()
    val active = when (level) { ZoomLevel.Days -> grid; ZoomLevel.Months -> monthsGrid; ZoomLevel.Years -> yearsGrid }
    // Tab tap to the top, Immich style: one continuous scroll, capped at MotionSpec.scrollMs whatever the
    // distance, and no thumbnail decode for the tiles that only fly by (Thumb waits on fastScrolling).
    // The value it had when the tab came back is an old tap: only a newer one scrolls.
    val seenScrollToTop = remember { scrollToTop }
    LaunchedEffect(scrollToTop) {
        if (scrollToTop == seenScrollToTop) return@LaunchedEffect
        fastScrolling = true
        try {
            // Far down, a scroll composes every row it passes (a second per thousand rows), so first jump
            // to about three screens below the top and scroll only the rest.
            val shown = active.layoutInfo.visibleItemsInfo.size
            if (active.firstVisibleItemIndex > shown * 3) active.scrollToItem(shown * 3)
            // A pinned month heading has no line, so the cache window can start at line -1 and the jump asks the grid for it; moving by 1 px resets the window.
            active.scrollToItem(active.firstVisibleItemIndex, active.firstVisibleItemScrollOffset + 1)
            // The exact pixel distance to the top, measured with a scroll there and back inside one
            // frame: the two scrolls happen before the next draw, so the jump is never shown.
            val back = active.scrollBy(-1e9f)
            if (back >= 0f) return@LaunchedEffect // already at the top
            active.scrollBy(-back)
            active.animateScrollBy(back, MotionSpec.scroll())
        } finally {
            fastScrolling = false
        }
    }
    // a day header's key -> its tiles, for the day circle
    val dayTiles = remember(list) {
        val map = linkedMapOf<String, MutableList<Tile>>()
        var current: String? = null
        for (x in list) when (x) {
            is Header -> if (!x.month) { current = x.key; map.getOrPut(x.key) { mutableListOf() } }
            is Tile -> current?.let { map[it]?.addAll(x.group) }
        }
        map
    }
    // a month header's key -> its tiles, for the opener's best photo and count
    val monthTiles = remember(list) {
        val map = linkedMapOf<String, MutableList<Tile>>()
        var current: String? = null
        for (x in list) when (x) {
            is Header -> if (x.month) { current = x.key; map.getOrPut(x.key) { mutableListOf() } }
            is Tile -> current?.let { map[it]?.add(x) }
        }
        map
    }
    val tilesById = remember(photos) { photos.associateBy { it.id } }
    if (selecting) BackHandler { onSelectBack?.invoke() ?: selection?.clear() }
    val density = LocalDensity.current
    val barH = maxOf(48.dp, 36.dp + with(density) { MaterialTheme.typography.headlineSmall.lineHeight.toDp() })
    // The grid runs under the status bar and, on the tab, to the bottom edge behind the floating tabs
    // (mockup "Photos, scrolled"). The picker's grid starts under its title bar and ends at its footer.
    // Ignoring visibility: the viewer hides the system bars on a tap, and the grid must not move for it
    val status = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val gridTop = status + if (picker) barH else 0.dp
    val navBottom = if (picker) 0.dp else WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    // The wordmark is the grid's first item, so it scrolls away with the list and comes back only at the
    // very top. When a scroll stops halfway it settles to the nearest end.
    val barPx = with(density) { barH.toPx() }
    LaunchedEffect(active, barPx) {
        snapshotFlow { active.isScrollInProgress }.collect { scrolling ->
            val o = active.firstVisibleItemScrollOffset.toFloat()
            if (!picker && !scrolling && active.firstVisibleItemIndex == 0 && o > 0f && o < barPx)
                launch { active.animateScrollBy(if (o < barPx / 2) -o else barPx - o, MotionSpec.swap()) }
        }
    }
    // A pinch lands on the month (or year) at the top of the level it leaves, so the same photos stay in view
    val zoomTo = { target: ZoomLevel -> traced("zoomTo") {
        val months = periods(full, scores, years = false)
        val top = if (level == ZoomLevel.Days) monthKeyAt(list, grid.firstVisibleItemIndex - 1)
        else active.layoutInfo.visibleItemsInfo.firstOrNull { it.index == active.firstVisibleItemIndex }?.key as? String
        // at the very top (the wordmark in view) the new level starts at its top too, so the bar and the view button stay
        val at = if (active.firstVisibleItemIndex == 0) null else months.firstOrNull { it.key == top } ?: months.firstOrNull { "y${it.year}" == top }
        when (target) {
            ZoomLevel.Days -> grid.requestScrollToItem(if (at == null) 0 else list.indexOfFirst { it is Header && it.key == at.key } + 1)
            ZoomLevel.Months -> monthsGrid.requestScrollToItem(if (at == null) 0 else if (level == ZoomLevel.Years) yearHeadingIndex(months, at.year) else monthItemIndex(months, at.key))
            ZoomLevel.Years -> yearsGrid.requestScrollToItem(if (at == null) 0 else 1 + months.map { it.year }.distinct().indexOf(at.year))
        }
        onZoom(target)
    } }
    // the grid follows the fingers; on release it springs back to 1, and a new level crossfades in meanwhile
    var pinchScale by remember { mutableFloatStateOf(1f) }
    var pinchOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val originSet = remember { booleanArrayOf(false) } // the zoom grows from where the fingers landed, so sliding them never moves the grid
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    // where the last finger landed: x and y as shares of the grid (the zoom's center), then y in px
    val touch = remember { floatArrayOf(0.5f, 0.5f, 0f) }
    val gridTopPx = with(density) { gridTop.toPx() }
    val firstRowPx = with(density) { (gridTop + if (wall) 0.dp else monthHeadingHeight(below = 2.dp)).toPx() } // under the pinned month, if any
    val tileHalfPx = LocalWindowInfo.current.containerSize.width / 6f
    // a tap that changes the level: a pinch release without the finger (mockup "Motion", tap zoom). [to] is how far the grid
    // grows (above 1) or shrinks (below 1) before it settles; [center] zooms about the middle, for a tap that is not on the grid
    val tapZoom = { to: Float, center: Boolean, change: () -> Unit ->
        settling?.cancel()
        if (pinchScale == 1f) pinchOrigin = if (center) TransformOrigin.Center else TransformOrigin(touch[0], touch[1])
        change()
        settling = scope.launch {
            animate(pinchScale, to, 0f, MotionSpec.quick()) { x, _ -> pinchScale = x }
            animate(pinchScale, 1f, 0f, MotionSpec.settle(0.002f)) { x, _ -> pinchScale = x }
        }
    }
    var viewMenu by remember { mutableStateOf(false) }
    LaunchedEffect(selecting) { if (selecting) viewMenu = false } // it must not come back when select mode ends
    LaunchedEffect(away) { if (away) viewMenu = false }
    val wordmark = @Composable {
        Row(Modifier.fillMaxWidth().height(barH).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(buildAnnotatedString {
                append("Memoria ")
                withStyle(SpanStyle(MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)) { append("Photo") }
            }, Modifier.weight(1f).padding(start = 16.dp, top = 18.dp, bottom = 18.dp), style = MaterialTheme.typography.headlineSmall)
            IconButton(onSearch) { Icon(painterResource(R.drawable.ic_search), "Search") }
            // the view button (mockup "Photos, view button"): part of the top bar, so it scrolls away with it
            if (tabs) IconButton(
                { viewMenu = !viewMenu },
                colors = IconButtonDefaults.iconButtonColors(containerColor = if (viewMenu) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
            ) { Icon(painterResource(R.drawable.ic_more), "View options") }
        }
    }
    Box {
        Column {
            if (!granted) {
                Column(Modifier.padding(top = status)) {
                    wordmark()
                    NoAccess(blocked, onAsk)
                }
                return@Column
            }
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .pinchZoom(
                        enabled = { tabs && !selecting && !picker && canPinch() },
                        onStart = { settling?.cancel(); originSet[0] = false; onPinchStart(); pinchScale },
                        onScale = { s, at ->
                            if (!originSet[0]) { originSet[0] = true; if (pinchScale == 1f) pinchOrigin = TransformOrigin(at.x, at.y) }
                            pinchScale = pinchShown(level, s)
                        },
                        onEnd = { s, v ->
                            val target = pinchTarget(level, s, v)
                            if (target != level) { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); zoomTo(target) }
                            // a new level starts from where the finger left it; staying keeps the finger's speed
                            val speed = if (target != level) 0f else v
                            settling = scope.launch { animate(pinchScale, 1f, speed, MotionSpec.settle(0.002f)) { x, _ -> pinchScale = x } }
                        },
                    )
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val at = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
                            touch[0] = at.x / size.width; touch[1] = at.y / size.height; touch[2] = at.y
                        }
                    }
                    .graphicsLayer { scaleX = pinchScale; scaleY = pinchScale; transformOrigin = pinchOrigin },
            ) {
                Crossfade(level, Modifier.fillMaxSize(), animationSpec = MotionSpec.swap(), label = "zoom") { lvl ->
                    if (lvl != ZoomLevel.Days) {
                        val shown = remember(full, scores, vectors, lvl) { periods(full, scores, years = lvl == ZoomLevel.Years, vectors = vectors) }
                        // the months level has the slider of the days grid, one stop per month; the years level is too short for one
                        MonthSliderBox(
                            grid = if (lvl == ZoomLevel.Years) yearsGrid else monthsGrid,
                            months = remember(shown) { if (lvl == ZoomLevel.Months) monthStops(shown) else emptyList() },
                            enabled = lvl == ZoomLevel.Months,
                            top = gridTop + monthHeadingHeight(below = 2.dp),
                            bottom = navBottom + 24.dp,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            PeriodsGrid(
                                periods = shown,
                                years = lvl == ZoomLevel.Years,
                                state = if (lvl == ZoomLevel.Years) yearsGrid else monthsGrid,
                                top = gridTop,
                                bottom = navBottom + 72.dp,
                                wordmark = wordmark,
                                // a year opens its months, a month's photo opens the days at that photo, both zooming in about the finger
                                onOpen = { p, photo ->
                                    tapZoom(TAP_ZOOM, false) {
                                        if (lvl == ZoomLevel.Years) {
                                            monthsGrid.requestScrollToItem(yearHeadingIndex(periods(full, scores, years = false), p.year))
                                            onZoom(ZoomLevel.Months)
                                        } else {
                                            val row = if (photo == null) -1 else list.indexOfFirst { it is Tile && it.group.any { g -> g.id == photo.id } }
                                            // the photo's row lands where the finger was, not under the pinned month
                                            if (row >= 0) grid.requestScrollToItem(row + 1, (gridTopPx - maxOf(touch[2] - tileHalfPx, firstRowPx)).roundToInt())
                                            else grid.requestScrollToItem(list.indexOfFirst { it is Header && it.key == p.key } + 1)
                                            onZoom(ZoomLevel.Days)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else MonthSliderBox(
                        grid = grid,
                        months = months,
                        // the top row's day while scrolling (item 0 is the wordmark)
                        date = if (!wall) null else { i -> (maxOf(i - 1, 0) until list.size).firstNotNullOfOrNull { list[it] as? Tile }?.date?.takeIf { it > 0 }?.let(::sliderDate) },
                        // always on for the timeline (Favorites has its own screen and no slider)
                        enabled = !selecting,
                        // from under the pinned month to just above the floating tabs; Immersive keeps the same top (mockup)
                        top = gridTop + monthHeadingHeight(below = 2.dp),
                        bottom = if (picker) 0.dp else navBottom + 24.dp,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        FollowViewer(grid, photos, onTop)
                        LazyVerticalGrid(
                            GridCells.Fixed(3), state = grid,
                            modifier = Modifier.testTag("photosGrid"),
                            contentPadding = PaddingValues(top = gridTop, bottom = if (picker) 0.dp else navBottom + 72.dp),
                            horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            if (!picker) item(key = "wordmark", span = { GridItemSpan(maxLineSpan) }, contentType = "wordmark") { wordmark() }
                            for (x in list) when (x) {
                                is Header -> if (x.month && wall) item(key = x.key, span = { GridItemSpan(maxLineSpan) }, contentType = "opener") {
                                    val tiles = monthTiles[x.key].orEmpty()
                                    // the Months collage's first cover, so a change to the pick moves both
                                    val best = remember(tiles, scores, vectors) { pickCovers(tiles, scores, vectors).firstOrNull() }
                                    if (best != null) MonthOpener(
                                        x.text, best, tiles.sumOf { it.group.size },
                                        // 12 dp of air before every month but the first, so a month reads as a new start
                                        Modifier.animateItem().padding(top = if (x.key == monthTiles.keys.first()) 0.dp else 12.dp)
                                            // a tap only brings its photo to the top of the grid; the photo's own tile opens it
                                            .clickable {
                                                // the photo's row lands mid-screen (a negative offset puts it below the grid's top)
                                                val mid = (grid.layoutInfo.viewportSize.height - gridTopPx) / 2 - tileHalfPx
                                                scope.launch { grid.animateScrollToItem(list.indexOfFirst { it is Tile && it.id == best.id } + 1, -mid.roundToInt()) }
                                            },
                                    )
                                } else if (x.month) {
                                    stickyHeader(key = x.key, contentType = "month") { MonthHeading(x.text, x.key, grid, below = 2.dp) }
                                } else item(key = x.key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                                    val day = dayTiles[x.key].orEmpty()
                                    val all = selecting && day.isNotEmpty() && day.all { it.id in selectedIds }
                                    // the circle is an overlay: the header keeps its height, so the photos under it never move
                                    Box(Modifier.fillMaxWidth().testTag("dayHeader").animateItem()) {
                                        Text(x.text, Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
                                        if (selecting) DayCircle(all, Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)) {
                                            if (all) selection?.remove(day.map { it.id }) else selection?.addAll(day)
                                        }
                                    }
                                }
                                is Tile -> item(key = x.id, contentType = "tile") {
                                    val group = x.group // a cluster tile acts for all its photos
                                    TileImage(
                                        x,
                                        // The long press starts select mode (and swallows the tap on lift, or it would
                                        // toggle the tile straight off again); the drag detector adds the tiles it passes.
                                        (if (tabs) Modifier.combinedClickable(
                                            onClick = { if (selecting) selection.toggleAll(group) else if (x.stack.isEmpty()) onOpen(allPhotos, x) else onOpenCluster(x) },
                                            onLongClick = { selection.start(group) },
                                        ).selectDrag(grid, x, tilesById, selection) else Modifier.clickable { onOpen(photos, x) })
                                            .testTag("tile-${x.id}").animateItem(),
                                        selecting = selecting,
                                        selected = group.all { it.id in selectedIds },
                                        onTop = onTop,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            footer?.invoke()
        }
        // the view menu (mockup "Photos, view menu"): Zoom for now, under the top bar's view button
        Menu(
            viewMenu && !selecting, { viewMenu = false },
            top = gridTop + barH,
            extra = {
                ZoomPicker(level, { to ->
                    // the menu stays open; a tap anywhere else closes it
                    if (to != level) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        // like a pinch release: zooming out shrinks the grid first, zooming in grows it, then it settles at 1
                        tapZoom(if (to.ordinal > level.ordinal) 1f / TAP_ZOOM else TAP_ZOOM, true) { zoomTo(to) }
                    }
                })
                LayoutPicker(immersive, onImmersive)
                GroupSimilarRow(groupSimilar, onGroupSimilar)
            },
        )
        // fade the select bar in over the wordmark, or over the pinned month when the wordmark is gone;
        // solid behind the status bar too
        Crossfade(selecting, Modifier.fillMaxWidth(), animationSpec = MotionSpec.swap(), label = "selectBar") { on ->
            if (on) Row(
                // the empty pointerInput keeps a tap on the bar from reaching the tiles under it
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {}
                    .padding(top = status).height(barH).padding(start = 4.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ onSelectBack?.invoke() ?: selection?.clear() }) { Icon(painterResource(R.drawable.ic_close), "Cancel") }
                Column(Modifier.weight(1f)) {
                    // The picker shows "Add to <name>" with the count under it; the tab shows "N selected"
                    Text(titleWhileSelecting ?: "${selectedIds.size} selected", style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = if (titleWhileSelecting == null) "tnum" else null))
                    Text(
                        if (titleWhileSelecting != null) "${selectedIds.size} selected · ${formatBytes(pickedSize)}" else formatBytes(pickedSize),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The day's select circle (mockup "Photos, selecting"): an outline, filled with a check when the whole day is picked. */
@Composable
private fun DayCircle(on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(22.dp).clip(CircleShape)
            .then(
                if (on) Modifier.background(MaterialTheme.colorScheme.primary)
                else Modifier.border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary) }
}

/** No photo access (mockup "Photos, no access yet"), on Photos and Favorites. */
@Composable
fun NoAccess(blocked: Boolean, onAsk: () -> Unit) = EmptyState(
    R.drawable.ic_photo, "Allow access to your photos", "Memoria shows and sorts them on this phone. Nothing leaves it",
    button = if (blocked) "Open settings" else "Allow access", onButton = onAsk,
)

/** The view menu's Group similar photos switch (mockup "Photos, view menu"): under Zoom, on by default. The menu stays open. */
@Composable
internal fun GroupSimilarRow(on: Boolean, onChange: (Boolean) -> Unit) {
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().height(48.dp).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(R.drawable.ic_stack), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Group similar photos", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        Switch(
            on, null,
            colors = SwitchDefaults.colors(
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}
