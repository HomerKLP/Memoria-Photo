package app.memoria.ui.photos

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.memoria.R
import app.memoria.data.Db
import app.memoria.data.Tile
import app.memoria.data.TileImage
import app.memoria.data.clusterStamp
import app.memoria.data.dayLabel
import app.memoria.data.photosAndVideos
import app.memoria.data.photosByIds
import app.memoria.ui.common.CloseWhenEmpty
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.SelectBar
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.cachedProduceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One cluster, opened: its [best] photo and the [others], oldest first. */
class ClusterView(val best: Tile, val others: List<Tile>)

/** The cluster [photo] is in, from the saved rows and MediaStore. Photos gone from the phone are left out. */
@Composable
fun ClusterScreen(photo: Long, onBack: () -> Unit, onOpen: (List<Tile>, Tile) -> Unit) {
    val context = LocalContext.current
    val pick = rememberPick()
    val cluster by cachedProduceState("cluster$photo", pick.changes, isEmpty = { it.others.isEmpty() }) {
        withContext(Dispatchers.IO) {
            val rows = Db.get(context).index().clusterOf(photo).filter { it.stamp == clusterStamp() }
            val tiles = photosByIds(context, rows.map { it.photoId }.ifEmpty { listOf(photo) }).sortedWith(compareBy({ it.date }, { it.id }))
            val best = tiles.firstOrNull { it.id == rows.firstOrNull()?.clusterId } ?: tiles.firstOrNull { it.id == photo } ?: tiles.firstOrNull()
            if (best == null) ClusterView(Tile(photo, android.net.Uri.EMPTY, 0L, null), emptyList()) else ClusterView(best, tiles - best)
        }
    }
    // one photo left (or none): there is no cluster any more, so close instead of a page of one
    CloseWhenEmpty(cluster, cluster?.others?.isEmpty() == true, onBack)
    ClusterContent(cluster, onBack, onOpen, pick)
}

/** Cluster layout per docs/design.html "Cluster": the best photo big on top, the others below in the grid. No MediaStore, so previews and tests render it. */
@Composable
fun ClusterContent(cluster: ClusterView?, onBack: () -> Unit = {}, onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> }, pick: Pick = Pick(null)) {
    val c = cluster
    val sel = pick.ids
    if (sel != null) BackHandler { pick.set(null) }
    val all = remember(c) { c?.let { listOf(it.best) + it.others }.orEmpty() }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Crossfade(sel != null, Modifier.fillMaxWidth(), animationSpec = MotionSpec.swap(), label = "topBar") { on ->
            if (on) TopBar(
                "${sel.orEmpty().size} selected", "Similar photos · ${formatBytes(pick.size)}",
                onBack = { pick.set(null) }, backIcon = R.drawable.ic_close, backLabel = "Cancel",
            ) {
                if (c != null && sel.orEmpty().size < all.size) TextButton({ pick.set(all.map { it.id }.toSet()) }) { Text("Select all") }
            }
            else TopBar("Similar photos", c?.let { "${photosAndVideos(all.size, 0)} · ${dayLabel(it.best.date)}" }, onBack = onBack)
        }
        val grid = rememberLazyGridState()
        FollowViewer(grid, all)
        // the Select bar floats over the grid, so nothing moves when it comes in
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.testTag("clusterGrid"), state = grid,
                contentPadding = PaddingValues(bottom = if (sel != null) 72.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                if (c != null) {
                    item(key = c.best.id, span = { GridItemSpan(maxLineSpan) }) {
                        val on = sel != null && c.best.id in sel
                        BestPhoto(
                            c.best, selecting = sel != null, selected = on,
                            Modifier.combinedClickable(
                                onClick = { if (sel == null) onOpen(all, c.best) else pick.set(if (on) sel - c.best.id else sel + c.best.id) },
                                onLongClick = { pick.set(sel.orEmpty() + c.best.id) },
                            ),
                        )
                    }
                    items(c.others, key = { it.id }) { t ->
                        val on = sel != null && t.id in sel
                        TileImage(
                            t,
                            Modifier.combinedClickable(
                                onClick = { if (sel == null) onOpen(all, t) else pick.set(if (on) sel - t.id else sel + t.id) },
                                onLongClick = { pick.set(sel.orEmpty() + t.id) },
                            ).testTag("tile-${t.id}").animateItem(fadeInSpec = null), // no fade in: a first load shows at once
                            selecting = sel != null, selected = on,
                        )
                    }
                }
            }
            if (sel != null) {
                val picked = all.filter { it.id in sel }
                SelectBar(picked.isNotEmpty() && picked.all { it.favorite }, { pick.share(picked) }, { pick.favorite(picked) }, { pick.delete(picked) }, onLock = { pick.lock(picked) }, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/** The cluster's best photo, full width at 4:3, with its "Best" label on the photo. Selected, the photo shrinks like a tile, and the label goes in with it. */
@Composable
private fun BestPhoto(best: Tile, selecting: Boolean, selected: Boolean, modifier: Modifier) {
    val shrink by animateFloatAsState(if (selected) 1f else 0f, MotionSpec.swap(), label = "best")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        TileImage(best, modifier.fillMaxWidth().testTag("tile-${best.id}"), selecting = selecting, selected = selected, ratio = 4f / 3f, big = true)
        // a tile shrinks to 86% about its center: 7% of the width and of the height on each side
        Text(
            "Best",
            Modifier.align(Alignment.BottomStart)
                .padding(start = 8.dp + maxWidth * 0.07f * shrink, bottom = 8.dp + maxWidth * 0.75f * 0.07f * shrink)
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
        )
    }
}
