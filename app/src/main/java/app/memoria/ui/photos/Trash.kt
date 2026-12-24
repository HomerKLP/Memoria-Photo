package app.memoria.ui.photos

import android.app.Activity
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.memoria.AppLog
import app.memoria.R
import app.memoria.data.Tile
import app.memoria.data.TileImage
import app.memoria.data.Trashed
import app.memoria.data.trash
import app.memoria.data.withClips
import app.memoria.ui.common.ActionBar
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.Note
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.deleteQuestion
import app.memoria.ui.common.rememberMediaConfirm
import app.memoria.ui.common.restoreQuestion
import app.memoria.ui.search.count
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The phone's own trash (MediaStore, 30 days). Restore and Delete go through Android's own
 * requests, so the system asks the user to confirm and nothing is copied into our own trash.
 */
@Composable
fun TrashScreen(onBack: () -> Unit, onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<Trashed>?>(null) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var reload by remember { mutableIntStateOf(0) }
    // viewerEdits: a restore or a delete for good in the viewer, reloaded when it closes
    LaunchedEffect(reload, viewerEdits) { items = withContext(Dispatchers.IO) { runCatching { trash(context) }.onFailure { AppLog.w("trash: list failed", it) }.getOrDefault(emptyList()) } }
    var asked by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        AppLog.i(if (result.resultCode == Activity.RESULT_OK) asked else "trash: Android said no")
        if (result.resultCode == Activity.RESULT_OK) { selected = emptySet(); reload++ }
    }
    val mediaConfirm = rememberMediaConfirm()
    // [all]: Empty
    fun ask(picked: List<Trashed>, restore: Boolean, all: Boolean = false) {
        if (picked.isEmpty()) return
        val tiles = picked.map { it.tile }
        mediaConfirm(if (restore) restoreQuestion(tiles) else deleteQuestion(tiles, all)) {
            val uris = withClips(context, tiles, trashed = true)
            val request = if (restore) MediaStore.createTrashRequest(context.contentResolver, uris, false)
            else MediaStore.createDeleteRequest(context.contentResolver, uris)
            asked = if (restore) "trash: restored ${tiles.size} items" else if (all) "trash: emptied, ${tiles.size} items deleted for good" else "trash: deleted ${tiles.size} items for good"
            launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        }
    }
    TrashContent(
        items = items.orEmpty(),
        loading = items == null,
        selected = selected,
        onBack = onBack,
        onToggle = { id -> selected = if (id in selected) selected - id else selected + id },
        onCancelSelect = { selected = emptySet() },
        onSelectAll = { selected = items.orEmpty().map { it.tile.id }.toSet() },
        onRestore = { ask(items.orEmpty().filter { it.tile.id in selected }, restore = true) },
        onDelete = { ask(items.orEmpty().filter { it.tile.id in selected }, restore = false) },
        onEmpty = { ask(items.orEmpty(), restore = false, all = true) },
        onOpen = { t -> onOpen(items.orEmpty().map { it.tile }, t.tile) },
    )
}

/** Trash layout per docs/design.html: list, select mode and empty state. */
@Composable
fun TrashContent(
    items: List<Trashed>,
    loading: Boolean = false,
    selected: Set<Long> = emptySet(),
    onBack: () -> Unit = {},
    onToggle: (Long) -> Unit = {},
    onCancelSelect: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    onRestore: () -> Unit = {},
    onDelete: () -> Unit = {},
    onEmpty: () -> Unit = {},
    onOpen: (Trashed) -> Unit = {},
) {
    val selecting = selected.isNotEmpty()
    // only while selecting: the app's own Back closes the screen, with the back swipe preview
    BackHandler(selecting) { onCancelSelect() }
    // a swipe in the viewer scrolls this grid under it, so closing lands in the tile, like the Photos tab
    val grid = rememberLazyGridState()
    FollowViewer(grid, items.map { it.tile })
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(
            title = if (selecting) "${selected.size} selected" else "Trash",
            subtitle = if (items.isEmpty() && loading) null else count(items.size, "item"),
            onBack = if (selecting) onCancelSelect else onBack,
            backIcon = if (selecting) R.drawable.ic_close else R.drawable.ic_back,
            backLabel = if (selecting) "Cancel" else "Back",
        ) {
            when {
                selecting && selected.size < items.size -> TextButton(onSelectAll) { Text("Select all") }
                !selecting && items.isNotEmpty() -> TextButton(onEmpty) {
                    Text("Empty trash", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
                }
                else -> {}
            }
        }
        // stays in both modes: hiding it would shift the whole grid up
        if (items.isNotEmpty()) Note(
            R.drawable.ic_info, "Items are deleted for good after 30 days",
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        when {
            items.isEmpty() -> if (!loading) EmptyState(
                R.drawable.ic_trash, "Trash is empty",
                "Deleted items stay here 30 days",
            )
            else -> LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.weight(1f), state = grid,
                horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                items(items, key = { it.tile.id }) { t ->
                    TrashTile(
                        t, selecting, t.tile.id in selected, Modifier.animateItem(fadeInSpec = null).testTag("tile-${t.tile.id}"), // no fade in: a first load shows at once
                        onClick = { if (selecting) onToggle(t.tile.id) else onOpen(t) },
                        onLongClick = { onToggle(t.tile.id) },
                    )
                }
            }
        }
        if (selecting) ActionBar(
            "Delete", R.drawable.ic_trash_line, onDelete,
            "Restore", R.drawable.ic_restore, onRestore,
        )
    }
}

/** One trashed tile: picture, days left, and the select circle while selecting. */
@Composable
fun TrashTile(
    t: Trashed,
    selecting: Boolean,
    on: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = onClick,
) {
    Box(modifier.aspectRatio(1f).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        // TileImage, not Thumb: it records the tile's spot, so the viewer grows out of it and shrinks back
        TileImage(t.tile, Modifier.fillMaxSize(), selecting = selecting, selected = on, heart = false)
        val shadow = MaterialTheme.typography.labelSmall.copy(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), 2f))
        Text("${t.daysLeft} days", Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 4.dp), style = shadow)
    }
}
