package app.memoria.ui.photos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.data.PhotosRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FavoritesViewModel(app: Application) : AndroidViewModel(app) {
    /** Starts on the last copy, so the grid is there on the first frame. */
    val favorites: StateFlow<Favorites?> = PhotosRepository.favorites.map { it?.let(::groupFavorites) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PhotosRepository.favorites.value?.let(::groupFavorites))
    val mediaChanges = mediaChanges()
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch { PhotosRepository.loadFavorites(getApplication<Application>()) }
    }
}
