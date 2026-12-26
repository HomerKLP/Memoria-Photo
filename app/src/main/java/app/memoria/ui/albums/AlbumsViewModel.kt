package app.memoria.ui.albums

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.data.Album
import app.memoria.data.IndexControl
import app.memoria.data.IndexProgress
import app.memoria.data.LibraryRepository
import app.memoria.data.MoveTarget
import app.memoria.data.TileAlbum
import app.memoria.data.Videos
import app.memoria.data.albumNames
import app.memoria.data.albumOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Albums and Folders to skip: Library's albums, scanned again on each open. */
class AlbumsViewModel(app: Application) : AndroidViewModel(app) {
    private val scanned = MutableStateFlow<List<Album>?>(null) // Library itself may not have loaded yet

    /** Null: still loading. */
    val albums: StateFlow<List<Album>?> = combine(LibraryRepository.data, scanned) { d, s -> d?.albums ?: s }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LibraryRepository.data.value?.albums)

    /** Folders to skip: the albums the index leaves out. */
    var skipped by mutableStateOf(IndexProgress.skipped(app))
        private set

    /** The next index run drops this album's photos, or searches them again. */
    fun skip(id: Long, on: Boolean) {
        IndexControl.skip(getApplication(), id, on)
        skipped = IndexProgress.skipped(getApplication())
    }

    fun load() { viewModelScope.launch { scanned.value = LibraryRepository.loadAlbums(getApplication()) } }

    /** Every folder's name, for New album's "this name is taken" check. */
    suspend fun names(): Set<String> = withContext(Dispatchers.IO) { albumNames(getApplication()) }

    fun reorder(list: List<Album>) { viewModelScope.launch { LibraryRepository.reorderAlbums(getApplication(), list) } }
}

/** One album's page. It opens on Library's copy, so the grid is there on the first frame. */
class AlbumViewModel(app: Application, private val id: Long) : AndroidViewModel(app) {
    /** Null while loading, and when it is [gone]. */
    var album by mutableStateOf(LibraryRepository.data.value?.albums?.firstOrNull { it.id == id })
        private set
    var gone by mutableStateOf(false) // a load found nothing in it
        private set
    var ignored by mutableStateOf(id in IndexProgress.skipped(app))
        private set
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            album = LibraryRepository.loadAlbum(getApplication(), id)
            gone = album == null
        }
    }

    /** The next index run drops this album's photos, or searches them again. */
    fun ignore(on: Boolean) {
        IndexControl.skip(getApplication(), id, on)
        ignored = on
    }
}

class VideosViewModel(app: Application) : AndroidViewModel(app) {
    val videos: StateFlow<Videos?> get() = LibraryRepository.videos
    var gone by mutableStateOf(false) // a load found none
        private set
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch { gone = LibraryRepository.loadVideos(getApplication()).all.isEmpty() }
    }
}

/** The Move to album sheet for a photo and the ones picked with it. */
class MoveViewModel(app: Application, private val photo: Long) : AndroidViewModel(app) {
    var current by mutableStateOf<TileAlbum?>(null) // the photo's album now
        private set
    val targets: StateFlow<List<MoveTarget>?> get() = LibraryRepository.targets

    fun load() {
        viewModelScope.launch {
            current = withContext(Dispatchers.IO) { albumOf(getApplication(), photo) }
            LibraryRepository.loadTargets(getApplication(), current?.id ?: -1L)
        }
    }
}
