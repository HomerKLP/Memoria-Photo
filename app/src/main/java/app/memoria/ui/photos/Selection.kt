package app.memoria.ui.photos

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import app.memoria.AppLog
import app.memoria.data.PhotosRepository
import app.memoria.data.Tile
import app.memoria.data.group
import app.memoria.ui.common.rememberMediaConfirm
import app.memoria.ui.common.trashQuestion
import app.memoria.ui.vault.rememberVaultLock
import kotlinx.coroutines.launch

/**
 * The Photos tab's select mode (mockup "Photos, selecting"): the picked tiles, live so the app can swap
 * the bottom bar and act on the whole set. Long press starts it, a tap toggles, a long press then drag
 * adds the tiles it passes (a plain drag scrolls the list), a day's circle picks the whole day, Back or
 * the X leaves. Purely state, so it is unit-testable.
 */
@Stable
class PhotoSelection {
    var tiles by mutableStateOf<Map<Long, Tile>>(emptyMap())
        private set

    val ids: Set<Long> get() = tiles.keys
    val active: Boolean get() = tiles.isNotEmpty()
    /** True when there is a selection and every picked tile is already a favorite. */
    val allFavorite: Boolean get() = tiles.isNotEmpty() && tiles.values.all { it.favorite }

    fun start(t: Tile) { tiles = mapOf(t.id to t) }
    fun start(ts: Collection<Tile>) { tiles = ts.associateBy { it.id } }
    fun toggle(t: Tile) { tiles = if (t.id in tiles) tiles - t.id else tiles + (t.id to t) }
    /** A cluster tile: all its photos on, or all off when they already are. */
    fun toggleAll(ts: Collection<Tile>) { tiles = if (ts.all { it.id in tiles }) tiles - ts.map { it.id }.toSet() else tiles + ts.associateBy { it.id } }
    fun add(t: Tile) { if (t.id !in tiles) tiles = tiles + (t.id to t) }
    fun addAll(ts: Collection<Tile>) { tiles = tiles + ts.associateBy { it.id } }
    fun remove(ids: Collection<Long>) { tiles = tiles - ids.toSet() }
    fun clear() { tiles = emptyMap() }
}

/**
 * Select mode on a grid. Plain values, so tests build one by hand; [rememberPick] makes the real one from [PickViewModel]. Screens reload when [changes] goes up.
 */
class Pick(
    val ids: Set<Long>?, // null: not selecting; empty: More > Select with nothing picked yet
    val size: Long = 0L,
    val changes: Int = 0,
    val set: (Set<Long>?) -> Unit = {},
    val share: (List<Tile>) -> Unit = {},
    val favorite: (List<Tile>) -> Unit = {},
    val delete: (List<Tile>) -> Unit = {},
    val lock: (List<Tile>) -> Unit = {},
    val move: (List<Tile>, String) -> Unit = { _, _ -> }, // into the folder at this MediaStore path
    val selection: PhotoSelection = PhotoSelection(), // the Photos tab's picks, which carry their tiles
)

@Composable
fun rememberPick(): Pick {
    val context = LocalContext.current
    val model = viewModel { PickViewModel(context.applicationContext as Application) }
    val changes by PhotosRepository.edits.collectAsState()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { model.answered(it.resultCode == Activity.RESULT_OK) }
    LaunchedEffect(model.request) { model.request?.let { ask.launch(IntentSenderRequest.Builder(it.intentSender).build()); model.asked() } }
    val lockTiles = rememberVaultLock { locked -> PhotosRepository.forget(locked.map { it.id }.toSet()); model.done() }
    val mediaConfirm = rememberMediaConfirm()
    return Pick(
        model.ids, model.size, changes, set = model::select,
        share = { picked ->
            if (picked.isNotEmpty()) {
                val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(picked.map { it.uri }))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, null))
                AppLog.i("share: ${picked.size} items")
            }
        },
        favorite = model::favorite,
        delete = { picked -> if (picked.isNotEmpty()) mediaConfirm(trashQuestion(picked)) { model.trash(picked) } },
        lock = lockTiles,
        move = model::move,
        selection = model.selection,
    )
}

/** "18.4 MB" for the select top bar (mockup). SI units (1000), like Android's own file sizes. One decimal above KB. */
fun formatBytes(bytes: Long): String {
    if (bytes < 1000) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var unit = -1
    while (v >= 1000 && unit < units.lastIndex) { v /= 1000; unit++ }
    return "%.1f %s".format(v, units[unit])
}

/** "1.2 of 4.8 GB" for Locking (mockup): both in the total's unit, MB under 1 GB. */
fun bytesOf(done: Long, total: Long): String {
    val (d, unit) = if (total >= 1_000_000_000) 1e9 to "GB" else 1e6 to "MB"
    return "%.1f of %.1f %s".format(done / d, total / d, unit)
}

/**
 * Drag-select for the timeline (mockup "Photos, selecting"): a long press starts it and the drag adds
 * the tiles it passes. It sits on the tile, not on the grid: the tile is deeper than the grid's
 * scrollable, so the drag it consumes never reaches the scroll, while a plain drag is left alone and
 * scrolls the list. Only the tab has it (the other grids have no selection holder).
 */
internal fun Modifier.selectDrag(grid: LazyGridState, self: Tile, tilesById: Map<Long, Tile>, selection: PhotoSelection): Modifier =
    pointerInput(self.id, tilesById) {
        detectDragGesturesAfterLongPress(
            onDragStart = { selection.start(self.group) },
            onDrag = { change, _ ->
                // the finger is in this tile's space: move it into the grid's content, where the item offsets are
                val me = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == self.id }
                val item = me?.let {
                    val x = change.position.x + it.offset.x
                    val y = change.position.y + it.offset.y - grid.layoutInfo.beforeContentPadding
                    grid.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                        x >= info.offset.x && x < info.offset.x + info.size.width &&
                            y >= info.offset.y && y < info.offset.y + info.size.height
                    }
                }
                (item?.key as? Long)?.let { id -> tilesById[id]?.let { selection.addAll(it.group) } }
            },
        )
    }
