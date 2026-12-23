package app.memoria

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.lerp

/**
 * Shared screen parts, one implementation each. The mockup has the same list under
 * "Shared parts" (`docs/design.html`): check it before building a new screen.
 */

private val cache = mutableMapOf<String, Any?>()

/**
 * Values several screens show (Library, Search, Places, Categories), built once and shared, with the keys each was built for.
 * A different stamp means the copy is old: Library rebuilt for another [peopleSaved] or after a screen
 * went back to it, so its data changed and the next screen must not show the old one.
 * Each entry is the load itself, so a screen that asks while it runs waits for it instead of loading again.
 */
private val shared = mutableMapOf<String, Any?>()
private val sharedStamps = mutableMapOf<String, List<Any?>>()
// not a screen's scope: a screen that closes mid-load must not cancel the load another screen waits for
private val sharedScope = CoroutineScope(SupervisorJob())

/** The shared value built for exactly this [stamp], or null: a copy built for other keys is out of date. */
internal fun sharedHit(values: Map<String, Any?>, stamps: Map<String, List<Any?>>, key: String, stamp: List<Any?>): Any? =
    if (stamps[key] == stamp) values[key] else null

/** [load] once per [stamp], shared by every screen that asks (see [shared]). */
suspend fun <T : Any> sharedValue(key: String, stamp: List<Any?>, load: suspend () -> T): T {
    val job = synchronized(shared) {
        // a failed load counts as cancelled, so the next ask tries again
        (sharedHit(shared, sharedStamps, key, stamp) as Deferred<*>?)?.takeUnless { it.isCancelled }
            ?: sharedScope.async { load() }.also { shared[key] = it; sharedStamps[key] = stamp }
    }
    @Suppress("UNCHECKED_CAST")
    return job.await() as T
}

/**
 * Like produceState, but starts from what this key had last time and remembers the fresh value.
 * A screen that starts empty is short for a frame, and a list's restored scroll clamps to that.
 * An empty result is never remembered: it is as short as no cache, and a screen that closes when its
 * set runs empty (see [CloseWhenEmpty]) must not close on a stale empty value.
 */
@Composable
fun <T : Any> cachedProduceState(
    key: String,
    vararg keys: Any?,
    isEmpty: (T) -> Boolean = { it is Collection<*> && it.isEmpty() },
    load: suspend () -> T,
): State<T?> =
    produceState(cache[key] as T?, key, *keys) {
        // a reload first shows what [updateCached] changed meanwhile (a new order), then loads
        (cache[key] as T?)?.let { if (value?.let(isEmpty) == false) value = it }
        val fresh = load()
        if (!isEmpty(fresh)) cache[key] = fresh
        value = fresh
    }

/**
 * Fills a screen's cache before it opens, so its first open shows data instead of placeholders.
 * Does nothing when the screen already loaded it. A failed warm-up is dropped, not thrown: it runs
 * at app start, where a missing permission would otherwise crash the launch.
 */
suspend fun <T : Any> preloadCached(key: String, load: suspend () -> T) {
    if (cache.containsKey(key)) return
    runCatching { load() }.getOrNull()?.let { cache[key] = it }
}

/** Reads [read] once, then every [everyMs] ms while [watch] says so: the models card and cooling polls. */
internal suspend fun <T> pollWhile(
    everyMs: Long = 1000L,
    watch: (T) -> Boolean,
    read: suspend () -> T,
    onValue: (T) -> Unit,
) {
    while (true) {
        val value = read()
        onValue(value)
        if (!watch(value)) break
        delay(everyMs)
    }
}

/**
 * Replaces one cached value in place. A screen that is off composition starts from this cache, so a small
 * change like a new order shows on its first frame instead of the stale value. Does nothing when the key is not
 * cached or holds another type.
 */
fun <T : Any> updateCached(key: String, type: Class<T>, transform: (T) -> T) = updateInCache(cache, key, type, transform)

/** The same for a [sharedValue]; a load still running is left alone. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T : Any> updateShared(key: String, type: Class<T>, transform: (T) -> T) {
    synchronized(shared) {
        val done = (shared[key] as Deferred<*>?)?.takeIf { it.isCompleted && !it.isCancelled }?.getCompleted()
        if (type.isInstance(done)) shared[key] = CompletableDeferred(transform(type.cast(done)!!))
    }
}

/** The map part of [updateCached], split out so it can be unit-tested without a composition. */
internal fun <T : Any> updateInCache(map: MutableMap<String, Any?>, key: String, type: Class<T>, transform: (T) -> T) {
    val current = map[key]
    if (current == null || !type.isInstance(current)) return
    @Suppress("UNCHECKED_CAST")
    map[key] = transform(current as T)
}

/**
 * Calls [onClose] once a load has finished and found nothing. A page whose whole set ran empty (the
 * last photo of an album, a place or the videos) closes instead of sitting there blank. [value] null
 * means the screen is still loading, so nothing happens yet.
 */
@Composable
fun <T> CloseWhenEmpty(value: T?, empty: Boolean, onClose: () -> Unit) {
    LaunchedEffect(value, empty) { if (value != null && empty) onClose() }
}

/**
 * One title, one subtitle line, one trailing button. The subtitle keeps its line even when it is
 * empty, so the bar is the same height in every mode and the list under it never shifts.
 * A screen that never has a subtitle (Settings) passes "": no line, the title centers on Back.
 * [leading] sits between Back and the title (the Person screen puts the face there).
 * [onTitle] makes the title tappable (Person: rename).
 */
@Composable
fun TopBar(
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)? = null,
    backIcon: Int = R.drawable.ic_back,
    backLabel: String = "Back",
    leading: @Composable () -> Unit = {},
    onTitle: (() -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
    tabularSubtitle: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(Modifier.testTag("topBar").fillMaxWidth().padding(start = 4.dp, end = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(painterResource(backIcon), backLabel) }
        leading()
        Column(Modifier.weight(1f).then(if (onTitle != null) Modifier.clickable(onClick = onTitle) else Modifier)) {
            // the selection count is live: tabular digits, so "selected" does not move as the number changes
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = if (title.endsWith(" selected")) "tnum" else null), color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // "\u00A0" and not "": an empty string may measure to nothing and the line would collapse
            if (subtitle != "") Text(subtitle ?: "\u00A0", style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = if (tabularSubtitle) "tnum" else null), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** Quiet hint above a list. Keep it in every mode of the screen, or the list under it moves. */
@Composable
fun Note(icon: Int, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Two buttons at the bottom: the danger one outlined, the safe one filled with the accent. [danger] false: grey
 * outline (Help recognize's No, the New album picker's Cancel). [dangerIcon] null draws no icon (New album's Cancel
 * has none in the mockup). [primaryEnabled] false greys the safe button out (Move here until a photo is picked), [dangerEnabled] the other one.
 */
@Composable
fun ActionBar(
    dangerLabel: String,
    dangerIcon: Int?,
    onDanger: () -> Unit,
    primaryLabel: String,
    primaryIcon: Int,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = true,
    primaryEnabled: Boolean = true,
    dangerEnabled: Boolean = true,
) {
    val outline = if (!dangerEnabled) MaterialTheme.colorScheme.outlineVariant else if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val content = if (!dangerEnabled) MaterialTheme.colorScheme.onSurfaceVariant else if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val primaryBg = if (primaryEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val primaryContent = if (primaryEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.weight(1f).height(52.dp).clip(CircleShape).border(1.dp, outline, CircleShape).clickable(enabled = dangerEnabled, onClick = onDanger),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            dangerIcon?.let { Icon(painterResource(it), null, Modifier.size(20.dp), tint = content) }
            Text(dangerLabel, color = content, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
        }
        Row(
            Modifier.weight(1f).height(52.dp).clip(CircleShape).background(primaryBg).clickable(enabled = primaryEnabled, onClick = onPrimary),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(primaryIcon), null, Modifier.size(20.dp), tint = primaryContent)
            Text(primaryLabel, color = primaryContent, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/**
 * The floating pill under [Tabs] and [SelectBar] (mockup "Tabs"): no bar behind it, so photos show on
 * both sides. It keeps clear of the gesture bar itself; the list under it ends with room to clear it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FloatingBar(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        // The bar height even while the system bars are hidden: the viewer hides them on a tap, and the pill
        // must not slide down for it (it shows in the grid behind a closing viewer)
        modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(bottom = 8.dp)
            .shadow(6.dp, CircleShape, spotColor = pillShadow)
            .background(MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.94f), CircleShape)
            // a tap between the buttons must not reach the photo under the pill
            .pointerInput(Unit) {}
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * Photos and Library (mockup "Tabs"): text only, a fixed width each, so the bold tab never moves the pill.
 * [position] is the tab pager's: 0 Photos, 1 Library, in between mid-swipe. The highlight and the label
 * colours follow it, and bold moves over at halfway. A lambda, so only the pill redraws per frame.
 */
@Composable
fun Tabs(position: () -> Float, onPhotos: () -> Unit, onLibrary: () -> Unit, modifier: Modifier = Modifier) {
    val p = position().coerceIn(0f, 1f)
    FloatingBar(modifier) {
        Box {
            Box(
                Modifier.offset { IntOffset((p * 96.dp.toPx()).roundToInt(), 0) }.size(96.dp, 40.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            )
            Row {
                TabButton("Photos", 1 - p, p < 0.5f, onPhotos)
                TabButton("Library", p, p >= 0.5f, onLibrary)
            }
        }
    }
}

@Composable
private fun TabButton(label: String, on: Float, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.width(96.dp).height(40.dp).clip(CircleShape).selectable(selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = lerp(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.onSurface, on),
        )
    }
}

/**
 * The floating pill while selecting (mockup "Select bar"): it takes the tabs' spot on a tab screen and
 * floats in over the grid elsewhere, so nothing moves. A fixed width per action, so Unfavorite never
 * moves the pill. [favorite] true: everything picked is already a favorite. [onMove] adds Move (albums
 * only); four actions put the label under the icon, or they do not fit at 360 dp. Delete goes last, in red.
 */
@Composable
fun SelectBar(
    favorite: Boolean,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onMove: (() -> Unit)? = null,
    onLock: (() -> Unit)? = null,
) {
    val four = onMove != null || onLock != null
    FloatingBar(modifier) {
        SelectAction(R.drawable.ic_share, "Share", four, onShare)
        SelectAction(R.drawable.ic_favorite_border, if (favorite) "Unfavorite" else "Favorite", four, onFavorite)
        if (onMove != null) SelectAction(R.drawable.ic_move, "Move", four, onMove)
        if (onLock != null) SelectAction(R.drawable.ic_lock, "Lock", four, onLock)
        SelectAction(R.drawable.ic_trash_line, "Delete", four, onDelete, danger = true)
    }
}

/** The tabs or the Select bar at the bottom of a tab screen. They fade into each other. */
@Composable
fun BottomBar(selecting: Boolean, selectBar: @Composable () -> Unit, tabs: @Composable () -> Unit, modifier: Modifier = Modifier) {
    AnimatedContent(
        selecting, modifier.fillMaxWidth(),
        // The box snaps to the new bar's height and both sit on its bottom edge, so the shorter bar never moves.
        transitionSpec = { fadeIn(MotionSpec.swap()) togetherWith fadeOut(MotionSpec.swap()) using SizeTransform(clip = false) { _, _ -> snap() } },
        contentAlignment = Alignment.BottomCenter,
        label = "bottomBar",
    ) { on ->
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { if (on) selectBar() else tabs() }
    }
}

/** A card picked up for a drag: it grows and, with a [shape], casts a shadow. Both run on the layer (mockup Motion). */
@Composable
fun Modifier.lift(lifted: Boolean, shape: Shape? = null): Modifier {
    val lift by animateFloatAsState(if (lifted) 1f else 0f, MotionSpec.quick(), label = "lift")
    return graphicsLayer {
        scaleX = 1f + 0.08f * lift
        scaleY = scaleX
        if (shape != null) {
            this.shape = shape
            shadowElevation = 8.dp.toPx() * lift
        }
    }
}

@Composable
internal fun SelectAction(icon: Int, label: String, four: Boolean, onClick: () -> Unit, danger: Boolean = false) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val button = Modifier.width(if (four) 76.dp else 104.dp).height(if (four) 52.dp else 40.dp).clip(CircleShape).clickable(onClick = onClick)
    if (four) Column(button, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = color)
        Text(label, color = color, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1)
    }
    else Row(button, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = color)
        Text(label, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Icon, one line, one sentence. For a list that is really empty, never for a list that is still loading. */@Composable
fun EmptyState(icon: Int, title: String, text: String, modifier: Modifier = Modifier, button: String? = null, onButton: () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
        Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (button != null) PillButton(button, onButton, modifier = Modifier.padding(top = 12.dp))
    }
}

/** The slider strip: this much of the right edge catches drags (mockup: `.slider` width 28px). */
private val sliderWidth = 28.dp

/** The rail keeps this gap at the top and the bottom of the slider box (mockup: `.rail` top and bottom 10px). */
private val sliderPad = 12.dp

/** The slider box ends this far above the grid's bottom, clear of the bar (mockup: 33px above it). */
private val sliderBottom = 33.dp

/** The slider box starts this far under the pinned month heading (mockup: 3px). */
private val sliderTopGap = 3.dp

/** Height of a pinned month heading: `titleLarge` with 20 dp above it and [below] under it. */
@Composable
fun monthHeadingHeight(below: Dp): Dp =
    20.dp + with(LocalDensity.current) { MaterialTheme.typography.titleLarge.lineHeight.toDp() } + below

/**
 * A month heading in a `stickyHeader` (mockup "Sticky month header"): plain in the list, a small floating
 * pill once pinned, in a box of the same height, so nothing moves. [key] is the header's item key; give
 * every month header `contentType = "month"` so the next one can push this one up. Both read the live
 * layout by key, never a remembered index.
 */
@Composable
fun MonthHeading(text: String, key: Any, grid: LazyGridState, below: Dp) {
    val pinned by remember(grid, key) {
        derivedStateOf {
            val me = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            me != null && (grid.firstVisibleItemIndex > me.index || grid.firstVisibleItemIndex == me.index && grid.firstVisibleItemScrollOffset > 0)
        }
    }
    Box(
        // over the tiles: the pill can sit lower than the header's own slot (below)
        Modifier.zIndex(1f).fillMaxWidth().height(monthHeadingHeight(below)).testTag("monthHeading").graphicsLayer {
            // Compose pins at the grid's edge, inside its top padding (the status bar on the Photos tab);
            // the pill goes where the content starts instead, and the next month pushes it up from there.
            // Only a header above the content start moves, so one further down never shifts.
            val items = grid.layoutInfo.visibleItemsInfo
            val me = items.firstOrNull { it.key == key } ?: return@graphicsLayer
            if (me.offset.y >= 0) return@graphicsLayer
            val next = items.firstOrNull { it.index > me.index && it.contentType == "month" }
            translationY = (minOf(0, next?.let { it.offset.y - me.size.height } ?: 0) - me.offset.y).toFloat()
        },
        contentAlignment = Alignment.BottomStart,
    ) {
        if (pinned) Text(
            text,
            Modifier.padding(start = 8.dp, bottom = (below - 6.dp).coerceAtLeast(0.dp))
                .shadow(6.dp, CircleShape, spotColor = pillShadow)
                .background(MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.94f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
        )
        else Text(text, Modifier.padding(start = 16.dp, bottom = below), style = MaterialTheme.typography.titleLarge)
    }
}

/** Where the month at [index] of the rail sits. The months run from [pad] to height - [pad]. */
internal fun trackY(months: Int, index: Int, height: Dp, pad: Dp): Dp {
    val track = (height - pad * 2).coerceAtLeast(0.dp)
    return pad + track * (if (months < 2) 0.5f else index.toFloat() / (months - 1))
}

/** Which month the finger at [y] points at, the same rounding the knob is placed with. */
internal fun monthAt(y: Float, height: Int, pad: Float, months: Int): Int {
    if (months < 2) return 0
    val track = (height - pad * 2).coerceAtLeast(1f)
    return (((y - pad) / track).coerceIn(0f, 1f) * (months - 1)).roundToInt()
}

/**
 * Timeline month slider (mockup: "Timeline month slider"). [content] is the timeline; the slider
 * sits over its right edge: a thin rail, a knob on the month on screen, and a bubble with the
 * month while [dragging] (the month index under the finger, null when not dragging), else [label] by the knob.
 * Show it only while scrolling: [visible] fades it in and out, the caller owns the timing. [top] is
 * the pinned month heading's height: the slider starts just under it and ends clear of the bottom bar.
 *
 * The drag is caught on the Initial pass and only after touch slop, so the grid never scrolls away
 * under it and a plain tap on a photo behind the strip still reaches its tile.
 */
@Composable
fun MonthSlider(
    months: List<String>,
    current: Int,
    dragging: Int?,
    visible: Boolean,
    onDragging: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    onJump: (Int) -> Unit,
    enabled: Boolean = true,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    val on = enabled && (visible || dragging != null)
    val alpha = animateFloatAsState(if (on) 1f else 0f, MotionSpec.move(), label = "monthSlider")
    val shown by remember { derivedStateOf { alpha.value > 0.01f } } // the fade redraws; only on/off recomposes
    Box(
        modifier.fillMaxSize().monthSliderDrag(
            months = if (enabled) months.size else 0,
            top = top + sliderTopGap,
            bottom = sliderBottom + bottom,
            onDragging = onDragging,
            onMonth = { onJump(it); haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
        )
    ) {
        content()
        // keep it composed while it fades out, and leave it out entirely when the slider is off
        // the fade layer spans the whole box: inside the padding, its offscreen copy cut the bubble poking above the rail
        if (shown) BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }.padding(top = top + sliderTopGap, bottom = sliderBottom + bottom)) {
            val now = dragging ?: current
            // rail
            Box(
                Modifier.align(Alignment.TopEnd).offset(y = sliderPad).padding(end = 12.dp)
                    .width(3.dp).height((maxHeight - sliderPad * 2).coerceAtLeast(0.dp))
                    .testTag("monthRail")
                    .background(line, RoundedCornerShape(2.dp))
            )
            // knob: an 18 dp accent dot in a 3 dp ring (white, black in dark) (24 dp total), per the mockup
            Box(
                Modifier.align(Alignment.TopEnd)
                    .offset(y = trackY(months.size, now, maxHeight, sliderPad) - 12.dp)
                    .padding(end = 1.dp).size(24.dp).testTag("monthKnob")
                    .shadow(2.dp, CircleShape, clip = false, spotColor = pillShadow)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f), CircleShape)
                    .padding(3.dp).background(accent, CircleShape)
            )
            (dragging?.let { months.getOrNull(it) } ?: label)?.let { text ->
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .offset(y = trackY(months.size, now, maxHeight, sliderPad) - 16.dp)
                        .padding(end = 30.dp).height(32.dp)
                        .clip(RoundedCornerShape(16.dp)).background(accent).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/**
 * Wraps a date-grouped grid in a [MonthSlider]: [months] is one (grid item index, name) per month
 * heading. The slider fades in while scrolling and out 2 s after the last step, stays hidden at the
 * top, and a drag jumps the grid to that month's heading. Shared by the timeline and Place.
 * With fewer than three months there is nothing worth jumping to, so it never shows.
 * [top] is the pinned heading's height, see [monthHeadingHeight]; [bottom] is extra room under the slider.
 * [date] gives the label for the top grid item, shown by the knob while the slider is up.
 */
@Composable
fun MonthSliderBox(
    grid: androidx.compose.foundation.lazy.grid.LazyGridState,
    months: List<Pair<Int, String>>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    date: ((Int) -> String?)? = null,
    content: @Composable () -> Unit,
) {
    val dateNow by rememberUpdatedState(date)
    val label by remember(grid) { derivedStateOf { dateNow?.invoke(grid.firstVisibleItemIndex) } }
    val starts = remember(months) { months.map { it.first } }
    val startsNow by rememberUpdatedState(starts)
    val names = remember(months) { months.map { it.second } }
    val current by remember(grid, starts) {
        derivedStateOf {
            // at the end the last months may be shorter than the screen, so the knob goes to the rail's end
            if (grid.canScrollBackward && !grid.canScrollForward) starts.lastIndex.coerceAtLeast(0)
            else starts.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceAtLeast(0)
        }
    }
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(false) } // fades in while scrolling, out two seconds later
    var tick by remember { mutableIntStateOf(0) } // bumped on scroll activity, restarts the hide timer
    var drag by remember { mutableStateOf<Int?>(null) }
    // the top is where the first month starts: Person has a header above its months, the others start at 0
    val first = starts.firstOrNull() ?: 0
    LaunchedEffect(grid, first) {
        snapshotFlow { grid.firstVisibleItemIndex to grid.isScrollInProgress }.collect { (index, scrolling) ->
            if (drag != null) return@collect
            if (index <= first && !scrolling) on = false // hidden at the top, where there is nothing to jump to
            else if (scrolling || index > first) { on = true; tick++ }
        }
    }
    LaunchedEffect(tick) {
        if (tick > 0) { delay(2000); if (drag == null) on = false }
    }
    MonthSlider(
        months = names, current = current, dragging = drag, visible = on, label = label,
        onDragging = { dragging ->
            if (dragging) on = true
            else {
                drag = null
                // a drag that ended at the first month hides it, like a scroll that reached the top
                if (grid.firstVisibleItemIndex > first) { on = true; tick++ } else on = false
            }
        },
        // the drag handler keeps its first onJump while the month count stays, so read the starts of the latest load
        onJump = { i -> drag = i; scope.launch { grid.scrollToItem(startsNow.getOrElse(i) { 0 }) } },
        modifier = modifier, enabled = enabled && starts.size >= 3, top = top, bottom = bottom, content = content,
    )
}

/** Drags that start on the right [sliderWidth] strip jump to a month; all other touches go to the content. */
private fun Modifier.monthSliderDrag(months: Int, top: Dp, bottom: Dp, onDragging: (Boolean) -> Unit, onMonth: (Int) -> Unit): Modifier =
    pointerInput(months, top, bottom) {
        if (months < 1) return@pointerInput
        val strip = sliderWidth.toPx()
        val pad = sliderPad.toPx()
        val above = top.toPx()
        val below = bottom.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.x < size.width - strip) return@awaitEachGesture
            var month = -1
            var own = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.lastOrNull { it.id == down.id } ?: break
                if (!own) {
                    // A plain tap under the strip belongs to the tile, so wait for real movement first
                    if (change.changedToUpIgnoreConsumed()) break
                    if ((change.position - down.position).getDistance() < viewConfiguration.touchSlop) continue
                    own = true
                    onDragging(true)
                }
                if (change.changedToUpIgnoreConsumed()) break
                // the rail lives in the slider box, so measure from its top and over its height
                val m = monthAt(change.position.y - above, (size.height - above - below).toInt(), pad, months)
                if (m != month) {
                    month = m
                    onMonth(m)
                }
                change.consume()
            }
            if (own) onDragging(false)
        }
    }

/** One line in a [Menu]: an icon, a label, an action. [dividerBefore] draws a line above it (groups). [checked] shows the accent check. [enabled] false greys the line out and takes no taps (a screen not built yet). */
class MenuItem(val icon: Int, val label: String, val dividerBefore: Boolean = false, val checked: Boolean = false, val enabled: Boolean = true, val onClick: () -> Unit)

/**
 * The shared Menu part (mockup "Menu"): drops under a top bar's More, over the screen, no dim. One
 * line per item with an icon; [dividerBefore] splits groups. Tap outside or Back closes it, so
 * [modifier] should fill the screen (the dismiss layer is the whole screen). The menu is part of the
 * composition, not a Popup, so the layout tests and previews can render it. [end] is the distance from
 * the right edge: 8 dp under More, 56 dp under the Filter icon (one 48 dp button further in).
 */
@Composable
fun Menu(
    expanded: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, items: List<MenuItem> = emptyList(), end: Dp = 8.dp, top: Dp = 88.dp,
    extra: @Composable ColumnScope.() -> Unit = {}, // own content under the items (the Photos view menu's zoom pill)
) {
    // Starts at the state it is first drawn in, so a preview or a layout test shows it at rest
    val shown = remember { MutableTransitionState(expanded) }
    shown.targetState = expanded
    // a preview has no back dispatcher; guard so a plain render does not crash
    if (expanded && LocalOnBackPressedDispatcherOwner.current != null) BackHandler(onBack = onDismiss)
    AnimatedVisibility(
        shown,
        enter = fadeIn(MotionSpec.swap()) + scaleIn(MotionSpec.swap(), initialScale = 0.96f, transformOrigin = MenuOrigin),
        exit = fadeOut(MotionSpec.swap()) + scaleOut(MotionSpec.swap(), targetScale = 0.96f, transformOrigin = MenuOrigin),
    ) {
        Box(
            modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss,
            ),
        ) {
            Column(
                Modifier.align(Alignment.TopEnd).padding(top = top, end = end)
                    .widthIn(min = 248.dp).width(IntrinsicSize.Max) // a long label stays on one line
                    .shadow(12.dp, RoundedCornerShape(16.dp), spotColor = pillShadow)
                    .background(MaterialTheme.colorScheme.surfaceBright, RoundedCornerShape(16.dp))
                    .padding(vertical = 8.dp)
                    // a tap on the menu itself must not reach the dismiss layer behind it
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            ) {
                items.forEachIndexed { i, item ->
                    if (item.dividerBefore && i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().height(48.dp)
                            .clickable(enabled = item.enabled, onClick = item.onClick)
                            .alpha(if (item.enabled) 1f else 0.38f)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Icon(painterResource(item.icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        if (item.checked) Icon(painterResource(R.drawable.ic_check), "On", Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                extra()
            }
        }
    }
}

/** The menu grows from the top right, where More sits (mockup Motion: it says where it came from). */
private val MenuOrigin = TransformOrigin(1f, 0f)


/** What a grid shows inside an album, a place, a person or a pet (mockup "Filter"). */
enum class Filter(val label: String) { All("All"), Photos("Photos"), Videos("Videos") }

/** Does [t] pass this filter? A video is a tile with a length, as everywhere in the app. */
fun Filter.keeps(t: Tile) = when (this) {
    Filter.All -> true
    Filter.Photos -> t.duration == null
    Filter.Videos -> t.duration != null
}

/** The Filter icon for a top bar, left of More, with the dot that says a pick other than All is on. */
@Composable
fun FilterButton(filter: Filter, onClick: () -> Unit) {
    IconButton(onClick) {
        Box(Modifier.size(24.dp)) {
            Icon(painterResource(R.drawable.ic_filter), "Filter")
            if (filter != Filter.All) Box(
                // the dot with its ring, top right of the icon, like the mockup
                Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-3).dp).size(13.dp)
                    .background(MaterialTheme.colorScheme.background, CircleShape),
            ) {
                Box(Modifier.align(Alignment.Center).size(9.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            }
        }
    }
}

/** The Filter menu's three lines, the pick checked. Feed it to [Menu] with `end = 56.dp`. */
fun filterItems(filter: Filter, onPick: (Filter) -> Unit) = Filter.entries.map { f ->
    MenuItem(
        when (f) {
            Filter.All -> R.drawable.ic_library
            Filter.Photos -> R.drawable.ic_photo
            Filter.Videos -> R.drawable.ic_video
        },
        f.label, checked = f == filter,
    ) { onPick(f) }
}

/** Nothing matches the filter: the mockup's two lines, with the screen's own noun ("This album"). */
@Composable
fun FilterEmpty(filter: Filter, noun: String, modifier: Modifier = Modifier) {
    val videos = filter == Filter.Videos
    EmptyState(
        if (videos) R.drawable.ic_video else R.drawable.ic_photo,
        if (videos) "No videos here" else "No photos here",
        "$noun has only ${if (videos) "photos" else "videos"}",
        modifier,
    )
}
