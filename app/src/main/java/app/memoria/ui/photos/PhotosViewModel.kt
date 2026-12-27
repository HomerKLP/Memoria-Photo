package app.memoria.ui.photos

import android.app.Application
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.data.PhotoClusterRow
import app.memoria.data.PhotosRepository
import app.memoria.data.TimelineItem
import app.memoria.data.clustersSaved
import app.memoria.data.groupClusters
import app.memoria.data.traced
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Photos grid shows. [items]: every photo, null while loading. [grouped]: the Days grid with clusters, null when [groupSimilar] is off. */
data class PhotosUiState(val items: List<TimelineItem>?, val grouped: List<TimelineItem>?, val groupSimilar: Boolean) {
    /** The grid waits for the saved clusters, so a tile never swaps for its cluster after the first frame. */
    val waiting get() = groupSimilar && grouped == null
}

private fun uiState(items: List<TimelineItem>?, clusters: List<PhotoClusterRow>?, groupSimilar: Boolean) =
    PhotosUiState(items, if (groupSimilar && items != null && clusters != null) traced("groupClusters") { groupClusters(items, clusters) } else null, groupSimilar)

/** Goes up when photos or videos changed on the phone. 300 ms: enough to swallow a burst, short enough that a single new photo shows at once. */
@OptIn(FlowPreview::class)
fun AndroidViewModel.mediaChanges(): StateFlow<Int> = callbackFlow {
    val resolver = getApplication<Application>().contentResolver
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { trySend(Unit) }
    }
    resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
    resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
    awaitClose { resolver.unregisterContentObserver(observer) }
}.debounce(300).runningFold(0) { n, _ -> n + 1 }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

class PhotosViewModel(app: Application) : AndroidViewModel(app) {
    private val view = app.getSharedPreferences("view", Context.MODE_PRIVATE)
    private val groupSimilar = MutableStateFlow(view.getBoolean("groupSimilar", true))

    /** The view menu's Layout: Classic unless picked. */
    var immersive by mutableStateOf(view.getBoolean("immersive", false))
        private set

    val state: StateFlow<PhotosUiState> = combine(PhotosRepository.timeline, PhotosRepository.clusters, groupSimilar, ::uiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState(PhotosRepository.timeline.value, PhotosRepository.clusters.value, groupSimilar.value))
    val covers get() = PhotosRepository.covers

    val mediaChanges = mediaChanges()
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch { PhotosRepository.load(getApplication<Application>()) }
    }

    /** Reads the clusters now and after each index run that saved new ones. */
    suspend fun watchClusters() = clustersSaved.collectLatest { PhotosRepository.loadClusters(getApplication()) }

    /** The scores load alongside the photo list, for the month covers. The vectors load at any zoom, so the first zoom to months has them and its covers do not swap. */
    suspend fun watchCovers() {
        PhotosRepository.loadScores(getApplication())
        PhotosRepository.timeline.filterNotNull().collectLatest { PhotosRepository.loadCovers(getApplication(), it) }
    }

    fun changeGroupSimilar(on: Boolean) {
        groupSimilar.value = on
        view.edit { putBoolean("groupSimilar", on) }
        AppLog.i("photos: group similar ${if (on) "on" else "off"}")
    }

    fun changeImmersive(on: Boolean) {
        immersive = on
        view.edit { putBoolean("immersive", on) }
        AppLog.i("photos: layout ${if (on) "immersive" else "classic"}")
    }
}
