package app.memoria.ui.photos

import android.app.Application
import android.app.PendingIntent
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.data.PhotosRepository
import app.memoria.data.Tile
import app.memoria.data.movePhotos
import app.memoria.data.withClips
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Select mode on one screen: what is picked, and what happens to it. Android's confirm goes out in [request]; its answer comes to [answered]. */
class PickViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()

    /** Null: not selecting. */
    var ids by mutableStateOf<Set<Long>?>(null)
        private set
    var size by mutableLongStateOf(0L)
        private set
    val selection = PhotoSelection() // the Photos tab's

    /** Android's confirm for photos another app owns, to show now. */
    var request by mutableStateOf<PendingIntent?>(null)
        private set
    private var onOk: (suspend () -> Unit)? = null
    private var sizing: Job? = null

    fun select(picked: Set<Long>?) {
        ids = picked
        sizing?.cancel()
        sizing = viewModelScope.launch { size = PhotosRepository.sizeOf(context, picked.orEmpty()) }
    }

    fun asked() { request = null }

    fun answered(ok: Boolean) {
        val then = onOk
        onOk = null
        viewModelScope.launch {
            if (ok) { then?.invoke(); leave() } else AppLog.i("select: Android said no")
            PhotosRepository.edits.value++ // our own photos changed before the confirm, even on Cancel
        }
    }

    fun done() {
        leave()
        PhotosRepository.edits.value++
    }

    private fun leave() {
        select(null)
        selection.clear()
    }

    private fun ask(confirm: PendingIntent, then: suspend () -> Unit) {
        onOk = then
        request = confirm
    }

    /** All off when every one is a favorite already, else all on. */
    fun favorite(picked: List<Tile>) {
        if (picked.isEmpty()) return
        val on = !picked.all { it.favorite }
        val log = "favorites: ${if (on) "on" else "off"} for ${picked.size} items"
        viewModelScope.launch {
            val foreign = PhotosRepository.favorite(context, picked, on)
            if (foreign.isEmpty()) { done(); AppLog.i(log) }
            else ask(MediaStore.createFavoriteRequest(context.contentResolver, foreign.map { it.uri }, on)) {
                PhotosRepository.setFavorite(foreign.map { it.id }.toSet(), on)
                AppLog.i(log)
            }
        }
    }

    fun trash(picked: List<Tile>) = ask(MediaStore.createTrashRequest(context.contentResolver, withClips(context, picked), true)) {
        PhotosRepository.forget(picked.map { it.id }.toSet())
        AppLog.i("trash: moved ${picked.size} items")
    }

    /** Into the folder at [path], a MediaStore RELATIVE_PATH. */
    fun move(picked: List<Tile>, path: String) {
        viewModelScope.launch {
            val foreign = movePhotos(context, picked, path)
            if (foreign.isEmpty()) { done(); AppLog.i("albums: moved ${picked.size} items") }
            else ask(MediaStore.createWriteRequest(context.contentResolver, withClips(context, foreign))) {
                val failed = movePhotos(context, foreign, path).size
                AppLog.i("albums: moved ${picked.size - failed} items${if (failed > 0) ", $failed failed" else ""}")
            }
        }
    }
}
