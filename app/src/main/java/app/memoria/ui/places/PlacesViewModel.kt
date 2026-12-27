package app.memoria.ui.places

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.data.LibraryData
import app.memoria.data.LibraryRepository
import app.memoria.data.PeopleData
import app.memoria.data.PeopleRepository
import app.memoria.data.Place
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PlacesViewModel(app: Application) : AndroidViewModel(app) {
    val data: StateFlow<LibraryData?> get() = LibraryRepository.data

    /** Library's own keys, so its snapshot is shared instead of loaded again. */
    fun load(saved: Int, reload: Int) { viewModelScope.launch { LibraryRepository.load(getApplication(), saved, reload) } }

    fun reorder(list: List<Place>) { viewModelScope.launch { LibraryRepository.reorderPlaces(getApplication(), list) } }
}

/** One town's page. It opens on Library's copy, so the grid is there on the first frame. */
class PlaceViewModel(app: Application, private val id: Int) : AndroidViewModel(app) {
    val people: StateFlow<PeopleData?> get() = PeopleRepository.data

    /** Null while loading, and when it is [gone]. */
    var place by mutableStateOf(LibraryRepository.data.value?.places?.firstOrNull { it.id == id })
        private set
    var gone by mutableStateOf(false) // a load found nothing in it
        private set
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            place = LibraryRepository.loadPlace(getApplication(), id)
            gone = place == null
        }
    }
}
