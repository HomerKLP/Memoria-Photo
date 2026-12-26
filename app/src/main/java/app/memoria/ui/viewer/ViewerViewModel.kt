package app.memoria.ui.viewer

import android.app.Application
import android.app.PendingIntent
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.R
import app.memoria.data.PhotosRepository
import app.memoria.data.Tile
import app.memoria.data.VaultStore
import app.memoria.data.answered
import app.memoria.data.movePhoto
import app.memoria.data.trash
import app.memoria.data.withClips
import app.memoria.data.writeFavorite
import app.memoria.ui.vault.VaultJob
import app.memoria.ui.vault.countWord
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The ViewModels of one opening of the viewer. The viewer is an overlay, not a screen in the stack, so Navigation 3 gives it no
 * lifetime of its own. This sits in the activity's store: an activity made again finds them, and [Viewer] clears them on close.
 */
class ViewerModels : ViewModel(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    override fun onCleared() = viewModelStore.clear()
}

/** The viewer's photo list and file actions. An action that needs Android's dialog returns what to ask. */
class ViewerViewModel(app: Application, tiles: List<Tile>) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    var list by mutableStateOf(tiles) // shrinks when a photo goes to the trash
        private set
    var movingOut by mutableStateOf<VaultJob?>(null) // a locked item on its way back to the gallery
        private set
    // Our override wins over the timeline, MediaStore is the source of truth on the next open
    private val favorites = mutableStateMapOf<Long, Boolean>()
    private var pending: ((Boolean) -> Unit)? = null // what to do when Android answers; one dialog at a time

    fun answered(ok: Boolean) {
        pending?.invoke(ok)
        pending = null
    }

    /** Drops an item that left this folder for good: trashed, restored, deleted or moved out of the locked folder. */
    private fun gone(id: Long) {
        list = list.filterNot { it.id == id }
        PhotosRepository.forget(setOf(id))
        PhotosRepository.edits.value++
    }

    // Move out and delete go on if the viewer closes, and the gallery still learns of them
    private fun finish(block: suspend () -> Unit) { viewModelScope.launch { withContext(NonCancellable) { block() } } }

    /** Move out of the locked folder. */
    fun moveOut(tile: Tile) {
        val job = VaultJob("Moving ${countWord(1, if (tile.duration != null) 1 else 0)} out", R.drawable.ic_upload)
        movingOut = job
        finish {
            val item = VaultStore.item(context, tile.id)
            val done = if (item == null) 0 else runCatching {
                VaultStore.moveOut(context, listOf(item), progress = { d, t -> job.done = d; job.total = t }, cancelled = { job.cancelled })
            }.onFailure { AppLog.i(if (job.cancelled) "vault: move out cancelled" else "vault: move out failed: $it") }.getOrDefault(0)
            if (movingOut === job) movingOut = null
            if (done > 0) gone(tile.id)
        }
    }

    fun cancelMoveOut() {
        movingOut?.cancelled = true
        movingOut = null
    }

    fun deleteLocked(id: Long) {
        finish {
            val item = VaultStore.item(context, id) ?: return@finish
            runCatching { VaultStore.delete(context, listOf(item)) }.onFailure { AppLog.w("vault: delete failed", it) }
            gone(id)
        }
    }

    fun favorite(tile: Tile): Boolean = favorites[tile.id] ?: tile.favorite

    fun changeFavorite(tile: Tile, on: Boolean): PendingIntent? {
        val done = "favorites: ${if (on) "on" else "off"} for 1 item"
        try {
            writeFavorite(context, tile, on) // our own photos need no dialog
            favorites[tile.id] = on
            PhotosRepository.setFavorite(setOf(tile.id), on)
            PhotosRepository.edits.value++
            AppLog.i(done)
            return null
        } catch (e: SecurityException) {
            // someone else's photo: Android asks the user once, then remembers
            pending = { ok ->
                if (ok) { favorites[tile.id] = on; PhotosRepository.setFavorite(setOf(tile.id), on); PhotosRepository.edits.value++; AppLog.i(done) }
                else AppLog.i("favorites: Android said no")
            }
            return MediaStore.createFavoriteRequest(context.contentResolver, listOf(tile.uri), on)
        }
    }

    fun trash(tile: Tile): PendingIntent {
        leaveOnOk(tile.id, "trash: moved 1 item")
        return MediaStore.createTrashRequest(context.contentResolver, withClips(context, listOf(tile)), true)
    }

    fun restore(tile: Tile): PendingIntent {
        leaveOnOk(tile.id, "trash: restored 1 item")
        return MediaStore.createTrashRequest(context.contentResolver, withClips(context, listOf(tile), trashed = true), false)
    }

    fun delete(tile: Tile): PendingIntent {
        leaveOnOk(tile.id, "trash: deleted 1 item for good")
        return MediaStore.createDeleteRequest(context.contentResolver, withClips(context, listOf(tile), trashed = true))
    }

    private fun leaveOnOk(id: Long, done: String) {
        pending = { ok -> if (ok) { gone(id); AppLog.i(done) } else AppLog.i("viewer: Android said no") }
    }

    /** [showInAlbum] false: the viewer was opened from an album, so a moved photo leaves it. */
    fun move(id: Long, path: String, showInAlbum: Boolean): PendingIntent? {
        val tile = list.firstOrNull { it.id == id } ?: return null
        if (runCatching { movePhoto(context, tile, path) }.isSuccess) {
            moved(id, showInAlbum)
            return null
        }
        pending = { ok ->
            if (ok) list.firstOrNull { it.id == id }?.let {
                runCatching { movePhoto(context, it, path) }.onSuccess { moved(id, showInAlbum) }.onFailure { AppLog.w("albums: move failed", it) }
            } else AppLog.i("albums: Android said no to the move")
        }
        return MediaStore.createWriteRequest(context.contentResolver, withClips(context, listOf(tile)))
    }

    private fun moved(id: Long, showInAlbum: Boolean) {
        if (!showInAlbum) list = list.filterNot { it.id == id }
        PhotosRepository.edits.value++
        AppLog.i("albums: moved 1 item")
    }
}
