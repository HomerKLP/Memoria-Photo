package app.memoria.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.memoria.R
import app.memoria.ml.plainSource
import app.memoria.ml.turnedBy
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.photos.fastScrolling
import app.memoria.ui.photos.landing
import app.memoria.ui.photos.tileSpots
import app.memoria.ui.photos.viewerTile
import app.memoria.ui.viewer.videoPoster
import app.memoria.ui.viewer.viewerSample
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A tile's cache key, in memory and on disk: an edited file has a new modified time, so it gets a new picture. */
val Tile.thumbKey: String get() = "$id-$modified"

/** The big picture's key in memory (a cover cell, [coverPx]); it starts with the id like [thumbKey], so [dropThumbs] finds it. */
private val Tile.bigKey: String get() = "$thumbKey-big"

// Bitmap pixels live outside the Java heap, so half its limit (128 MB here, ~100 tiles) is safe.
val thumbs = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 2).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

@Composable
fun TileImage(tile: Tile, modifier: Modifier, selecting: Boolean = false, selected: Boolean = false, heart: Boolean = true, onTop: () -> Boolean = { true }, ratio: Float = 1f, big: Boolean = false) {
    // The Photos tab stays composed under an opened screen: its copy of a tile must not take the spot the viewer lands in
    val top = onTop()
    val spot = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val ids = remember(tile.id, tile.stack) { tile.group.map { it.id } } // a group tile is the spot of every photo in it
    DisposableEffect(ids, top) {
        if (top) spot[0]?.let { s -> ids.forEach { tileSpots[it] = s } }
        onDispose { spot[0]?.let { s -> ids.forEach { tileSpots.remove(it, s) } } }
    }
    // selected: the photo shrinks to 86% with 12 dp corners, the tile keeps its size (mockup "Tile")
    val shrink by animateFloatAsState(if (selected) 1f else 0f, MotionSpec.swap(), label = "selected")
    // The viewer landed a photo here at a speed: the tile goes on with the same spring, a little smaller and back
    val bounce = remember { Animatable(0f) }
    LaunchedEffect(ids) {
        snapshotFlow { landing }.collect { l ->
            if (l != null && l.id in ids && System.currentTimeMillis() - l.at < 500) {
                bounce.snapTo(0f)
                bounce.animateTo(0f, MotionSpec.landing(), l.velocity)
            }
        }
    }
    Box(
        modifier.aspectRatio(ratio)
            .onPlaced { s -> spot[0] = s; if (top) ids.forEach { tileSpots[it] = s } }
            .graphicsLayer { scaleX = 1f + bounce.value; scaleY = scaleX }
            .drawWithContent { if (viewerTile !in ids) drawContent() },
    ) {
        Thumb(
            tile,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1 - 0.14f * shrink
                scaleY = scaleX
                shape = RoundedCornerShape((14 * shrink).dp)
                clip = shrink > 0f
            },
            big = big,
        )
        if (selecting) {
            // the circle covers the heart while selecting (mockup "Tile")
            Box(
                Modifier.align(Alignment.TopStart).padding(8.dp).size(22.dp).clip(CircleShape)
                    .then(
                        if (selected) Modifier.background(MaterialTheme.colorScheme.primary)
                        else Modifier.border(2.dp, Color.White, CircleShape),
                    ),
                contentAlignment = Alignment.Center,
            ) { if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary) }
        } else if (heart && tile.favorite) {
            Box(
                Modifier.align(Alignment.TopStart).padding(4.dp).size(16.dp).background(Color.Black.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_favorite), "Favorite", Modifier.size(10.dp), tint = Color.White) }
        }
    }
}

// At most 4 thumbnail loads at once, so a fling can't bury the tiles on screen.
private val thumbLoads = Dispatchers.IO.limitedParallelism(4)

/**
 * Thumbnail picture with the video length badge, or the motion icon. Callers stack their own overlay on top.
 * [big] (a cover cell much larger than a grid tile): the tile picture shows at once, then a [coverPx] one made on the first look, saved and kept.
 */
@Composable
fun Thumb(tile: Tile, modifier: Modifier, big: Boolean = false) {
    val context = LocalContext.current
    // keyed: a slot that gets another tile (Library rows reorder during a scroll), or an edited file, must not keep the old photo
    val image by key(tile.thumbKey, big) { produceState((if (big) thumbs.get(tile.bigKey) else null) ?: thumbs.get(tile.thumbKey), tile.thumbKey, big) {
        if (value != null && !(big && thumbs.get(tile.bigKey) == null)) return@produceState
        // A tab-tap scroll to the top: a tile only flying by waits instead of decoding, so the fly-by
        // does not load (or drop frames on) photos you will scroll past anyway.
        if (fastScrolling) snapshotFlow { fastScrolling }.first { !it }
        if (tile.vault) {
            launch(thumbLoads) {
                val bmp = VaultStore.thumb(context, tile.id) ?: return@launch
                thumbs.put(tile.thumbKey, bmp)
                value = bmp
            }
            return@produceState
        }
        val px = tilePx(context)
        if (value == null) {
            // MediaStore's own picture is the camera's small preview, so it is only the way out for a file we cannot decode (bugs.md)
            val bmp = withContext(thumbLoads) {
                val file = thumbFile(context, tile, px)
                readThumb(file)
                    ?: makeTile(context, tile, px)?.also { writeThumb(context, file, it) }
                    ?: runCatching { context.contentResolver.loadThumbnail(tile.uri, Size(px, px), null) }.getOrNull()
            }
            if (bmp != null) {
                thumbs.put(tile.thumbKey, bmp)
                value = bmp
            }
        }
        if (!big) return@produceState
        val bigPx = coverPx(context)
        val sharp = withContext(thumbLoads) {
            val file = thumbFile(context, tile, bigPx)
            readThumb(file) ?: makeTile(context, tile, bigPx)?.also { writeThumb(context, file, it) }
        }
        if (sharp != null) {
            thumbs.put(tile.bigKey, sharp)
            value = sharp
        }
    } }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        tile.duration?.let { ms ->
            val s = ms / 1000
            val shadow = MaterialTheme.typography.labelSmall.copy(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), 2f))
            Row(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("%d:%02d".format(s / 60, s % 60), style = shadow)
                Icon(painterResource(R.drawable.ic_play), null, Modifier.size(14.dp), tint = Color.White)
            }
        }
        // a cluster of photos (no video is in one): its count where a video shows its length, and no motion icon in the same corner
        if (tile.stack.size > 1) {
            val shadow = MaterialTheme.typography.labelSmall.copy(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), 2f))
            Row(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${tile.stack.size}", style = shadow)
                Icon(painterResource(R.drawable.ic_stack), null, Modifier.size(14.dp), tint = Color.White)
            }
        }
        if (tile.motion && tile.stack.isEmpty()) Icon(painterResource(R.drawable.ic_motion), "Motion photo", Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).size(14.dp), tint = Color.White)
    }
}

/** A tile is a third of the screen's shorter side, so a rotated viewer never saves bigger tiles under the same name. */
internal fun tilePx(context: Context): Int = context.resources.displayMetrics.let { min(it.widthPixels, it.heightPixels) } / 3

/** A cover cell's picture: the short side of a 4:3 photo that fills a month tile's width (the screen minus 2 x 16 dp). */
internal fun coverPx(context: Context): Int = context.resources.displayMetrics.let { ((min(it.widthPixels, it.heightPixels) - 32 * it.density) * 0.75f).toInt() }

/**
 * The grid tile's own decode, when MediaStore's picture is too small or wrongly shaped: about a third of
 * the screen, halving only (an exact size makes Skia keep every n-th pixel, which looks pixelated).
 */
internal fun tileBitmap(context: Context, tile: Tile, px: Int = tilePx(context)): Bitmap {
    val (source, turn) = plainSource(context.contentResolver, tile.uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.setTargetSampleSize(viewerSample(info.size.width, info.size.height, px))
    }.turnedBy(turn)
}

// Grid tiles on disk: one WebP per file in the app's cache folder, named by [Tile.thumbKey] and the tile size.
// Android may clear the folder at any time; the next scroll makes the tiles again.
private const val THUMB_DIR = "thumbs-v1" // bump when the tile decode changes: old files keep the picture they were made with
private const val THUMB_LIMIT = 1L shl 30
private val thumbWrites = AtomicInteger()

/**
 * Photos locked since the app started. A tile load that was decoding the photo when it was locked ends after [dropThumbs]
 * (the decode survives the gallery delete), and its write would keep a plain picture of a private photo.
 */
private val lockedIds = ConcurrentHashMap.newKeySet<Long>()

internal fun thumbFile(context: Context, tile: Tile, px: Int) = File(context.cacheDir, "$THUMB_DIR/${tile.thumbKey}-$px.webp")

/** The saved tile, or null. A read counts as a use: the longest unused files go first when the folder is full. */
internal fun readThumb(file: File): Bitmap? =
    if (file.exists()) BitmapFactory.decodeFile(file.path)?.also { file.setLastModified(System.currentTimeMillis()) } else null

internal fun writeThumb(context: Context, file: File, bitmap: Bitmap) {
    file.parentFile?.mkdirs()
    runCatching { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 80, it) } }.onFailure { file.delete() }
    // the check comes after the write: a lock that lands any time before it is seen here, one after it finds the file in dropThumbs
    file.name.substringBefore('-').toLongOrNull()?.let { if (it in lockedIds) file.delete() }
    if (thumbWrites.getAndIncrement() % 500 == 0) trimThumbs(context)
}

/** Deletes every saved tile of these photos, on disk and in memory: a locked photo must leave no plain picture of itself outside the vault. */
internal fun dropThumbs(context: Context, ids: Collection<Long>) {
    lockedIds += ids
    val own = ids.mapTo(HashSet()) { it.toString() }
    File(context.cacheDir, THUMB_DIR).listFiles { f -> f.name.substringBefore('-') in own }?.forEach { it.delete() }
    thumbs.snapshot().keys.filter { it.substringBefore('-') in own }.forEach { thumbs.remove(it) }
}

/** Deletes the folders of older versions, then the longest unused tiles until the folder is under 90% of [limit]. */
internal fun trimThumbs(context: Context, limit: Long = THUMB_LIMIT) {
    context.cacheDir.listFiles { f -> f.name.startsWith("thumbs-") && f.name != THUMB_DIR }?.forEach { it.deleteRecursively() }
    val files = File(context.cacheDir, THUMB_DIR).listFiles() ?: return
    var total = files.sumOf { it.length() }
    if (total <= limit) return
    for (f in files.sortedBy { it.lastModified() }) {
        if (total <= limit * 9 / 10) break
        total -= f.length()
        f.delete()
    }
}

/**
 * The tile's own picture, [px] on the short side: a video's first frame (the viewer's poster), or the photo halved
 * and smoothed down to size. Null when the file cannot be decoded.
 */
internal fun makeTile(context: Context, tile: Tile, px: Int): Bitmap? = runCatching {
    val big = if (tile.duration != null) videoPoster(context, tile, px * 2) else tileBitmap(context, tile, px)
    big?.let {
        val soft = if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
        val k = px.toFloat() / min(soft.width, soft.height)
        if (k >= 1f) soft else Bitmap.createScaledBitmap(soft, (soft.width * k).roundToInt(), (soft.height * k).roundToInt(), true)
    }
}.getOrNull()

/** How many tiles the background warm-up makes at once: one keeps the phone cool and the scrolling smooth. */
internal const val WARM_THREADS = 1

/**
 * Makes the missing tiles of [tiles], in order, on its own low-priority threads, and returns how many it made.
 * It ends at [budget] bytes in the folder: past [THUMB_LIMIT] the trim would delete the newest tiles it just made
 * and the next run would make them again. The warm-up never goes on by itself: each run ends when the list does.
 */
internal suspend fun warmThumbs(context: Context, tiles: List<Tile>, px: Int, budget: Long = THUMB_LIMIT / 10 * 8, threads: Int = WARM_THREADS): Int {
    val size = AtomicLong(File(context.cacheDir, THUMB_DIR).listFiles()?.sumOf { it.length() } ?: 0L)
    val made = AtomicInteger()
    val pool = Executors.newFixedThreadPool(threads) { r -> Thread { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() } }
    try {
        val dispatcher = pool.asCoroutineDispatcher()
        for (batch in tiles.filter { !it.vault }.chunked(threads)) {
            currentCoroutineContext().ensureActive()
            if (size.get() >= budget) break
            coroutineScope {
                batch.map { tile ->
                    async(dispatcher) {
                        val file = thumbFile(context, tile, px)
                        if (file.exists()) return@async
                        val bitmap = makeTile(context, tile, px) ?: return@async
                        writeThumb(context, file, bitmap)
                        size.addAndGet(file.length())
                        made.incrementAndGet()
                    }
                }.awaitAll()
            }
        }
    } finally {
        pool.shutdown()
    }
    return made.get()
}
