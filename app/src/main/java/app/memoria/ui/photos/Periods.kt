package app.memoria.ui.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.content.Context
import android.os.Trace
import app.memoria.R
import app.memoria.data.Db
import app.memoria.data.Header
import app.memoria.data.Thumb
import app.memoria.data.Tile
import app.memoria.data.TimelineItem
import app.memoria.ml.Tagger
import app.memoria.ml.dot
import app.memoria.ui.categories.COVER_TAG
import app.memoria.ui.categories.JUNK_TAG
import app.memoria.ui.common.MonthHeading
import app.memoria.ui.common.MotionSpec
import kotlin.math.roundToInt
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How far the Photos grid is zoomed out (mockup "Photos", "Photos, months", "Photos, years"). */
enum class ZoomLevel { Days, Months, Years }

/** The Photos zoom, process-wide like [lastTimeline]: a tile tap, `make jump` and later the pinch all set it. */
var photosZoom by mutableStateOf(ZoomLevel.Days)

/** One month or year tile: its name, how many photos it holds, and the 3 photos that stand for it. */
class Period(val key: String, val year: Int, val name: String, val count: Int, val covers: List<Tile>)

// a document, a meme or junk ([JUNK_TAG]) is a poor face for a month, and so is a file that is not a [Tile.real] photo; a video comes after the photos. They cover a month only when it has nothing better
private val notCovers = setOf("document", "meme", JUNK_TAG)

// two photos this alike (cosine of the tagger's vectors) are twins: a burst or a retake. 0.96 for a pair 9 s apart, 0.5 to 0.86 for the others of that month.
private const val TWIN = 0.9f

// a month or a year picks its covers from its best 24, so only 24 vectors are read per group. With 12, a third fewer months get 3 different subjects.
private const val COVER_POOL = 24

private fun Tile.tier(scores: Map<Long, Map<String, Float>>) =
    (if (!real || scores[id].orEmpty().keys.any { it in notCovers }) 2 else 0) + (if (duration != null) 1 else 0)

/** A group's best [COVER_POOL] photos, tier by tier: real photos, real videos, then the rest (photos, then videos). Inside a tier: favorite, `nice` score, newest. */
fun coverPool(tiles: List<Tile>, scores: Map<Long, Map<String, Float>>): List<Tile> =
    tiles.sortedWith(
        compareByDescending<Tile> { it.favorite }
            .thenByDescending { scores[it.id]?.get(COVER_TAG) ?: Float.NEGATIVE_INFINITY } // a photo with no score after every scored one
            .thenByDescending { it.date },
    ).sortedBy { it.tier(scores) }.take(COVER_POOL) // stable: the rank stays inside each tier

/**
 * The 3 covers, from the [coverPool]. The best is the first; each next one is the best left that shares no subject tag (selfie, food,
 * city...) with the covers so far, so a month is not 3 shots of one thing. A photo with no subject tag waits for the ones that have
 * one, unless it is a favorite. A lower tier is used only when the ones above run out, and a
 * photo that is a twin of a cover ([vectors]: photo id to tagger vector) never is, so a month of twins has fewer covers.
 * [scores]: photo id to tag id to score.
 */
fun pickCovers(tiles: List<Tile>, scores: Map<Long, Map<String, Float>>, vectors: Map<Long, FloatArray> = emptyMap()): List<Tile> {
    val picked = mutableListOf<Tile>()
    val used = mutableSetOf<String>()
    fun twin(t: Tile): Boolean {
        val v = vectors[t.id] ?: return false
        return picked.any { p -> vectors[p.id]?.let { dot(v, it) >= TWIN } == true }
    }
    for (tier in coverPool(tiles, scores).groupBy { it.tier(scores) }.values) {
        for (untagged in listOf(false, true)) for (t in tier) {
            val tags = scores[t.id].orEmpty().keys - COVER_TAG
            if (picked.size == 3 || t in picked || tags.isEmpty() && !untagged && !t.favorite && picked.isNotEmpty()) continue
            val subject = tags.ifEmpty { setOf("") } // a photo with no tag is its own subject
            if (subject.none { it in used } && !twin(t)) { picked += t; used += subject }
        }
        for (t in tier) if (picked.size < 3 && t !in picked && !twin(t)) picked += t
    }
    return picked
}

private val monthOnly = DateTimeFormatter.ofPattern("LLLL")

/** A photo's day for the timeline slider: "14 Sep", with the year when it is not this year. */
fun sliderDate(millis: Long): String {
    val day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return DateTimeFormatter.ofPattern(if (day.year == YearMonth.now().year) "d MMM" else "d MMM yyyy").format(day)
}

/** The timeline's tiles by month: the header key, the month, the tiles. Newest first. */
private fun monthGroups(items: List<TimelineItem>): List<Triple<String, YearMonth, List<Tile>>> {
    val byMonth = LinkedHashMap<String, MutableList<Tile>>()
    var current: MutableList<Tile>? = null
    for (x in items) when (x) {
        is Header -> if (x.month) current = byMonth.getOrPut(x.key) { mutableListOf() }
        is Tile -> current?.add(x)
    }
    // the month of a group is the month of its first photo, in the zone the timeline groups by
    val zone = ZoneId.systemDefault()
    return byMonth.filterValues { it.isNotEmpty() }.map { (key, tiles) -> Triple(key, YearMonth.from(Instant.ofEpochMilli(tiles.first().date).atZone(zone)), tiles) }
}

/** The timeline as month tiles, or as year tiles when [years] is set. Newest first, like the timeline. */
fun periods(items: List<TimelineItem>, scores: Map<Long, Map<String, Float>>, years: Boolean, vectors: Map<Long, FloatArray> = emptyMap()): List<Period> = traced("periods") {
    val months = monthGroups(items)
    if (years) months.groupBy({ it.second.year }, { it.third }).map { (y, groups) ->
        val tiles = groups.flatten()
        Period("y$y", y, y.toString(), tiles.size, pickCovers(tiles, scores, vectors))
    } else months.map { (key, ym, tiles) ->
        Period(key, ym.year, monthOnly.format(ym), tiles.size, pickCovers(tiles, scores, vectors))
    }
}

/** Names [block] in a Perfetto trace (`bench/perf.py --trace`). */
inline fun <T> traced(name: String, block: () -> T): T {
    Trace.beginSection(name)
    try {
        return block()
    } finally {
        Trace.endSection()
    }
}

/** The photos whose vectors [pickCovers] may need: the cover pool of every month and every year. */
fun coverPoolIds(items: List<TimelineItem>, scores: Map<Long, Map<String, Float>>): Set<Long> {
    val months = monthGroups(items)
    val years = months.groupBy({ it.second.year }, { it.third }).values.map { it.flatten() }
    return (months.map { it.third } + years).flatMapTo(HashSet()) { tiles -> coverPool(tiles, scores).map { it.id } }
}

/** The tagger vectors of [ids], for [pickCovers]' twin check. A photo with none (not read yet, or unreadable) is never a twin. */
suspend fun coverVectors(context: Context, ids: Set<Long>): Map<Long, FloatArray> = withContext(Dispatchers.IO) {
    traced("coverVectors") {
        val dao = Db.get(context).index()
        ids.chunked(500).flatMap { dao.vectorsOf(Tagger.VERSION, it) }.associate { it.photoId to it.vector }
    }
}

/** Item index of [year]'s heading in the months grid: the wordmark, then each newer year's heading and months. */
fun yearHeadingIndex(months: List<Period>, year: Int): Int {
    val newer = months.filter { it.year > year }
    return 1 + newer.size + newer.map { it.year }.distinct().size
}

/** The month header key at or before [index] in [items], or the first month's when [index] is above it: the month at the top of the days grid. */
fun monthKeyAt(items: List<TimelineItem>, index: Int): String? {
    val months = items.filterIsInstance<Header>().filter { it.month }
    val upTo = items.take(index.coerceAtLeast(0) + 1).filterIsInstance<Header>().lastOrNull { it.month }
    return (upTo ?: months.firstOrNull())?.key
}

/** Item index of the month [key] in the months grid: the wordmark, the headings of its year and newer ones, the months before it. */
fun monthItemIndex(months: List<Period>, key: String): Int {
    val i = months.indexOfFirst { it.key == key }
    return if (i < 0) 0 else 1 + i + months.take(i + 1).map { it.year }.distinct().size
}

/** The month slider's stops on the months grid: the item each month starts at (its year's heading, for the first month of a year), and its name. */
fun monthStops(months: List<Period>): List<Pair<Int, String>> = months.mapIndexed { i, p ->
    (monthItemIndex(months, p.key) - if (months.getOrNull(i - 1)?.year != p.year) 1 else 0) to "${p.name} ${p.year}"
}

// a pinch that ends below ZOOM_OUT (fingers together) zooms out one level, above ZOOM_IN (fingers apart) zooms in one
private const val ZOOM_OUT = 0.8f
private const val ZOOM_IN = 1.25f

/** How far a tap that changes the level grows the grid before it settles back: a gentler pinch. */
internal const val TAP_ZOOM = 1.2f

/** The level a pinch lands on: it ends at [scale], moving [velocity] per second, and a quick pinch counts a little further on. */
fun pinchTarget(level: ZoomLevel, scale: Float, velocity: Float): ZoomLevel {
    val end = scale + velocity * 0.12f
    return when {
        end < ZOOM_OUT && level != ZoomLevel.Years -> ZoomLevel.entries[level.ordinal + 1]
        end > ZOOM_IN && level != ZoomLevel.Days -> ZoomLevel.entries[level.ordinal - 1]
        else -> level
    }
}

/** The scale the grid draws for a pinch at [scale]: the finger's own, but past the last level only a fifth of it (a rubber band). */
fun pinchShown(level: ZoomLevel, scale: Float): Float {
    val pastEnd = scale < 1f && level == ZoomLevel.Years || scale > 1f && level == ZoomLevel.Days
    return (if (pastEnd) 1f + (scale - 1f) * 0.2f else scale).coerceIn(0.5f, 1.6f)
}

/**
 * A pinch's first finger may have slid the tab pager, or stopped a swipe still settling. Once the second finger cancels that
 * drag, the pager settles on the nearest page, so one frame later this takes it to [page]: where [Modifier.pagerFingerDown] saw it.
 */
suspend fun PagerState.backToSettled(page: Int) {
    withFrameNanos { }
    scrollToPage(page)
}

/** As the first finger lands (Initial pass, before the pager reacts), writes the page the pager rests on, or flings to, into [page]. */
fun Modifier.pagerFingerDown(pager: PagerState, page: IntArray): Modifier = pointerInput(pager) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        page[0] = if (pager.isScrollInProgress) pager.targetPage else pager.settledPage
    }
}

/**
 * A two-finger pinch, caught on the Initial pass: the grid and the tab pager never see those fingers (one finger stays theirs).
 * [enabled] is asked at every event, so it may read state that is not Compose state. [onStart] gives the scale the pinch starts from (a settling spring may still be running), [onScale] the scale since then and the
 * middle of the fingers (0 to 1 of the size) at every move, [onEnd] the last scale and its speed per second.
 */
@Composable
fun Modifier.pinchZoom(enabled: () -> Boolean, onStart: () -> Float, onScale: (Float, Offset) -> Unit, onEnd: (Float, Float) -> Unit): Modifier {
    val start by rememberUpdatedState(onStart)
    val scaled by rememberUpdatedState(onScale)
    val end by rememberUpdatedState(onEnd)
    val on by rememberUpdatedState(enabled)
    // always attached: a modifier that comes and goes (select mode starting under a long press) drops the fingers already down
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var scale = 1f
            var speed = 0f
            var last = 0L
            var pinching = false
            var ended = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (ended || !on() || event.changes.count { it.pressed } < 2) {
                    if (!pinching) continue
                    // a finger left: the pinch is over, and the other one is ours until it lifts, or it would slide the tab pager or scroll the grid
                    if (!ended) { ended = true; end(scale, speed) }
                    event.changes.forEach { it.consume() }
                    continue
                }
                if (!pinching) { pinching = true; scale = start() }
                val before = scale
                scale *= event.calculateZoom()
                val now = event.changes[0].uptimeMillis
                if (last != 0L && now > last) speed = 0.5f * speed + 0.5f * (scale - before) / ((now - last) / 1000f)
                last = now
                val c = event.calculateCentroid()
                scaled(scale, Offset(c.x / size.width, c.y / size.height))
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            if (pinching && !ended) end(scale, speed)
        }
    }
}

/**
 * The zoomed-out Photos (mockup "Photos, months" and "Photos, years"): one full-width tile per month under a sticky
 * year heading, or one per year. A one-column grid, so [MonthHeading] and its pinned pill work as in the days grid.
 */
@Composable
fun PeriodsGrid(
    periods: List<Period>,
    years: Boolean,
    state: LazyGridState,
    top: Dp,
    bottom: Dp,
    wordmark: @Composable () -> Unit,
    onOpen: (Period, Tile?) -> Unit, // the photo tapped in a month's collage; null: a year's tile
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        GridCells.Fixed(1), modifier.testTag(if (years) "yearsGrid" else "monthsGrid"), state,
        contentPadding = PaddingValues(top = top, bottom = bottom),
    ) {
        item(key = "wordmark", contentType = "wordmark") { wordmark() }
        val lastOfYear = periods.indices.filter { i -> periods.getOrNull(i + 1)?.year != periods[i].year }.toSet()
        periods.forEachIndexed { i, p ->
            if (!years && periods.getOrNull(i - 1)?.year != p.year) {
                stickyHeader(key = "y${p.year}", contentType = "month") { MonthHeading(p.year.toString(), "y${p.year}", state, below = 2.dp) }
            }
            item(key = p.key, span = { GridItemSpan(maxLineSpan) }, contentType = "period") {
                // 8 dp above, 24 under the last tile of a year (mockup `.places.all`)
                PeriodTile(
                    p, layout = i, year = years, onClick = if (years) ({ onOpen(p, null) }) else null, onPhoto = if (years) null else { t -> onOpen(p, t) },
                    modifier = Modifier.testTag("period-${p.key}").padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (years || i in lastOfYear) 24.dp else 0.dp),
                )
            }
        }
    }
}

/**
 * A month or year tile (mockup `.place.collage`): a collage of its covers, 3:2, the name and the count on it over a dark fade,
 * like a place cover. The collage [layout] turns every tile (4 layouts), so neighbors differ; the best photo is always the big one.
 */
@Composable
fun PeriodTile(p: Period, layout: Int, year: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, onPhoto: ((Tile) -> Unit)? = null) {
    val label = "${p.name}${if (year) "" else " ${p.year}"}, ${p.count} photos"
    Box(modifier.fillMaxWidth().aspectRatio(3f / 2f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        // one label for the tile, whatever its parts say; a month's photos keep theirs, since they take the taps
        Box(Modifier.fillMaxSize().then(if (onPhoto == null) Modifier.clearAndSetSemantics { contentDescription = label } else Modifier.semantics { contentDescription = label })) {
            Collage(p.covers, layout, onPhoto)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
            val shadow = with(LocalDensity.current) { TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1.dp.toPx()), 2.dp.toPx())) }
            // the gradient and the name take no taps, so the photos under them do
            Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                Text(
                    p.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = (if (year) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge).merge(shadow),
                )
                Text(p.count.toString(), color = Color.White.copy(alpha = 0.9f), maxLines = 1, style = MaterialTheme.typography.bodySmall.merge(shadow))
            }
        }
    }
}

/** A month's opener in the days grid (mockup "Photos with month openers"): its best photo, 3:2 (two tile rows), top corners round, the name and the count over a dark fade. */
@Composable
fun MonthOpener(text: String, best: Tile, count: Int, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().aspectRatio(3f / 2f).clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).testTag("monthOpener").semantics { contentDescription = "$text, $count photos" }) {
        Thumb(best.copy(duration = null, motion = false, stack = emptyList()), Modifier.fillMaxSize(), big = true) // no badge on an opener
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.33f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text.substringBeforeLast(' '), color = Color.White, maxLines = 1, style = MaterialTheme.typography.headlineMedium)
            Text(
                "${text.substringAfterLast(' ')} · $count photos", color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** The covers in a 2 dp grid: 3 photos in one of 4 layouts, 2 side by side, 1 whole. */
@Composable
private fun Collage(covers: List<Tile>, layout: Int, onPhoto: ((Tile) -> Unit)?) {
    val gap = Arrangement.spacedBy(2.dp)
    // the best photo is the big cell, and so are the 1 or 2 of a small month: a grid tile's picture would be soft there
    @Composable
    fun cell(i: Int, m: Modifier) = Thumb( // no badge on a cover
        covers[i].copy(duration = null, motion = false),
        m.testTag("cover-${covers[i].id}").then(if (onPhoto != null) Modifier.clickable { onPhoto(covers[i]) } else Modifier),
        big = i == 0 || covers.size < 3,
    )
    when {
        covers.isEmpty() -> {}
        covers.size == 1 -> cell(0, Modifier.fillMaxSize())
        covers.size == 2 -> Row(Modifier.fillMaxSize(), gap) {
            cell(0, Modifier.weight(1f).fillMaxHeight())
            cell(1, Modifier.weight(1f).fillMaxHeight())
        }
        else -> when (layout % 4) {
            0 -> Row(Modifier.fillMaxSize(), gap) { // big left, two stacked right
                cell(0, Modifier.weight(2f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), gap) {
                    cell(1, Modifier.weight(1f).fillMaxWidth())
                    cell(2, Modifier.weight(1f).fillMaxWidth())
                }
            }
            1 -> Row(Modifier.fillMaxSize(), gap) { // two stacked left, big right
                Column(Modifier.weight(1f).fillMaxHeight(), gap) {
                    cell(1, Modifier.weight(1f).fillMaxWidth())
                    cell(2, Modifier.weight(1f).fillMaxWidth())
                }
                cell(0, Modifier.weight(2f).fillMaxHeight())
            }
            2 -> Column(Modifier.fillMaxSize(), gap) { // big top, two below
                cell(0, Modifier.weight(3f).fillMaxWidth())
                Row(Modifier.weight(2f).fillMaxWidth(), gap) {
                    cell(1, Modifier.weight(1f).fillMaxHeight())
                    cell(2, Modifier.weight(1f).fillMaxHeight())
                }
            }
            else -> Column(Modifier.fillMaxSize(), gap) { // two on top, big below
                Row(Modifier.weight(2f).fillMaxWidth(), gap) {
                    cell(1, Modifier.weight(1f).fillMaxHeight())
                    cell(2, Modifier.weight(1f).fillMaxHeight())
                }
                cell(0, Modifier.weight(3f).fillMaxWidth())
            }
        }
    }
}

/**
 * The Zoom option of the Photos view menu (mockup "Photos, view menu"): a label, then Days, Months and
 * Years as icons with their names under them; only the highlight is drawn, no fill behind the three. The squares get fewer and bigger as the level zooms out.
 * The highlight slides to the pick; the menu stays open, so you can step between levels.
 */
@Composable
fun ZoomPicker(level: ZoomLevel, onLevel: (ZoomLevel) -> Unit, modifier: Modifier = Modifier) {
    val at by animateFloatAsState(level.ordinal.toFloat(), MotionSpec.move(), label = "zoomPicker")
    Column(modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Zoom", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // no fill behind the three: only the highlight shows
        Box(Modifier.fillMaxWidth().height(68.dp).padding(4.dp).selectableGroup()) {
            Box(
                Modifier.fillMaxWidth(1f / 3).fillMaxHeight()
                    // one segment wide; the pill moves by the animated position. The tag and the background come after the move, or they stay behind
                    .layout { m, c -> m.measure(c).let { p -> layout(p.width, p.height) { p.place((at * p.width).roundToInt(), 0) } } }
                    .testTag("zoomHighlight")
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            )
            Row(Modifier.fillMaxSize()) {
                for ((to, icon, name) in listOf(
                    Triple(ZoomLevel.Days, R.drawable.ic_level_days, "Days"),
                    Triple(ZoomLevel.Months, R.drawable.ic_level_months, "Months"),
                    Triple(ZoomLevel.Years, R.drawable.ic_level_years, "Years"),
                )) {
                    val on = to == level
                    val tint = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(on, role = Role.RadioButton) { onLevel(to) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tint)
                        // the same weight on and off, so the label never changes width
                        Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = tint)
                    }
                }
            }
        }
    }
}

/** The view menu's Layout (mockup "Photos, view menu"): Classic or Immersive, two wide buttons with a small picture of each grid, under Zoom. */
@Composable
fun LayoutPicker(immersive: Boolean, onImmersive: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val at by animateFloatAsState(if (immersive) 1f else 0f, MotionSpec.move(), label = "layoutPicker")
    Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Layout", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(4.dp).selectableGroup()) {
            // one button wide, moved like Zoom's highlight
            Box(
                Modifier.fillMaxWidth(0.5f).fillMaxHeight()
                    .layout { m, c -> m.measure(c).let { p -> layout(p.width, p.height) { p.place((at * p.width).roundToInt(), 0) } } }
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp)),
            )
            Row(Modifier.fillMaxWidth()) {
                for ((value, name) in listOf(false to "Classic", true to "Immersive")) {
                    val on = value == immersive
                    val tint = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).selectable(on, role = Role.RadioButton) { onImmersive(value) }
                            .padding(top = 12.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LayoutMini(value, tint)
                        Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = tint)
                    }
                }
            }
        }
    }
}

/** A 64 x 56 picture of a Days grid in [color]: Classic is heading, row, heading, row; Immersive is a month opener over a row. Cut at the bottom. */
@Composable
private fun LayoutMini(immersive: Boolean, color: Color) {
    @Composable
    fun row() = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(3) { Box(Modifier.weight(1f).aspectRatio(1f).background(color.copy(alpha = 0.35f), RoundedCornerShape(2.dp))) }
    }
    @Composable
    fun heading() = Box(Modifier.padding(vertical = 2.dp).fillMaxWidth(0.5f).height(4.dp).background(color.copy(alpha = 0.7f), RoundedCornerShape(2.dp)))
    Box(Modifier.size(64.dp, 56.dp).clipToBounds()) {
        Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (immersive) {
                Box(Modifier.fillMaxWidth().aspectRatio(3f / 2f).background(color.copy(alpha = 0.55f), RoundedCornerShape(8.dp, 8.dp, 2.dp, 2.dp)))
                row()
            } else {
                heading(); row(); heading(); row()
            }
        }
    }
}
