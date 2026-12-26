package app.memoria.ui.photos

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
import app.memoria.data.Trashed
import app.memoria.data.withClips
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The Trash. Restore and delete return Android's confirm to show; its answer comes to [answered]. */
class TrashViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()

    /** Null while loading. */
    var items by mutableStateOf<List<Trashed>?>(null)
        private set
    private var loading: Job? = null
    private var asked = "" // the log line for a yes

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch { items = PhotosRepository.loadTrash(context) }
    }

    fun restore(tiles: List<Tile>): PendingIntent {
        asked = "trash: restored ${tiles.size} items"
        return MediaStore.createTrashRequest(context.contentResolver, withClips(context, tiles, trashed = true), false)
    }

    /** [all]: Empty trash. */
    fun delete(tiles: List<Tile>, all: Boolean): PendingIntent {
        asked = if (all) "trash: emptied, ${tiles.size} items deleted for good" else "trash: deleted ${tiles.size} items for good"
        return MediaStore.createDeleteRequest(context.contentResolver, withClips(context, tiles, trashed = true))
    }

    fun answered(ok: Boolean) {
        AppLog.i(if (ok) asked else "trash: Android said no")
        if (ok) load()
    }
}
