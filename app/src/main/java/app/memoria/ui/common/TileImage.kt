package app.memoria.ui.common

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import app.memoria.R
import app.memoria.data.Tile
import app.memoria.data.VaultStore
import app.memoria.data.bigKey
import app.memoria.data.coverPx
import app.memoria.data.group
import app.memoria.data.makeTile
import app.memoria.data.readThumb
import app.memoria.data.thumbFile
import app.memoria.data.thumbKey
import app.memoria.data.thumbs
import app.memoria.data.tilePx
import app.memoria.data.writeThumb
import app.memoria.ui.photos.fastScrolling
import app.memoria.ui.photos.landing
import app.memoria.ui.photos.tileSpots
import app.memoria.ui.photos.viewerTile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
