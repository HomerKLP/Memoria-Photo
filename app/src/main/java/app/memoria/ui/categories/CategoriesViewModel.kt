package app.memoria.ui.categories

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.data.Category
import app.memoria.data.LibraryData
import app.memoria.data.LibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class CategoriesViewModel(app: Application) : AndroidViewModel(app) {
    val data: StateFlow<LibraryData?> get() = LibraryRepository.data

    /** Library's own keys, so its snapshot is shared instead of loaded again. */
    fun load(saved: Int, reload: Int) { viewModelScope.launch { LibraryRepository.load(getApplication(), saved, reload) } }

    fun reorder(list: List<Category>) { viewModelScope.launch { LibraryRepository.reorderCategories(getApplication(), list) } }
}

/** One category's page. It opens on Library's copy, so the grid is there on the first frame. */
class CategoryViewModel(app: Application, private val id: String) : AndroidViewModel(app) {
    /** Null while loading, and when it is [gone]. */
    var category by mutableStateOf(LibraryRepository.data.value?.categories?.firstOrNull { it.id == id })
        private set
    var gone by mutableStateOf(false) // a load found nothing in it
        private set
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            category = LibraryRepository.loadCategory(getApplication(), id)
            gone = category == null
        }
    }
}
