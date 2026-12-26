package app.memoria.ui.albums

import android.app.Application
import android.app.PendingIntent
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.data.PhotosRepository
import app.memoria.data.Tile
import app.memoria.data.albumOf
import app.memoria.data.movePhotos
import app.memoria.data.withClips
import app.memoria.ui.photos.PhotoSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The New album picker: what is picked, and the move into `Pictures/<name>/`. */
class NewAlbumViewModel(app: Application, name: String) : AndroidViewModel(app) {
    /** The move is over; [album] is the new folder's bucket id, null when no photo is in it. */
    class Done(val album: Long?)

    private val context get() = getApplication<Application>()
    private val path = "Pictures/${name.trim()}/"
    val timeline get() = PhotosRepository.timeline
    val selection = PhotoSelection()

    /** Android's confirm for photos another app owns, to show now. */
    var request by mutableStateOf<PendingIntent?>(null)
        private set
    var done by mutableStateOf<Done?>(null)
        private set
    private var onOk: (suspend () -> Unit)? = null

    fun load() { viewModelScope.launch { PhotosRepository.load(context) } }

    fun move() {
        val list = selection.tiles.values.toList()
        if (list.isEmpty()) return
        viewModelScope.launch {
            val foreign = movePhotos(context, list, path)
            if (foreign.isEmpty()) { AppLog.i("albums: created album with ${list.size} items"); finish(list) }
            else {
                onOk = {
                    val failed = movePhotos(context, foreign, path).size
                    AppLog.i("albums: created album with ${list.size - failed} items${if (failed > 0) ", $failed failed" else ""}")
                    finish(list)
                }
                request = MediaStore.createWriteRequest(context.contentResolver, withClips(context, foreign))
            }
        }
    }

    fun asked() { request = null }

    fun answered(ok: Boolean) {
        val then = onOk
        onOk = null
        if (ok) viewModelScope.launch { then?.invoke() } else AppLog.i("albums: Android said no to the new album")
    }

    private suspend fun finish(moved: List<Tile>) {
        done = Done(withContext(Dispatchers.IO) { albumOf(context, moved.first().id)?.id })
    }
}
