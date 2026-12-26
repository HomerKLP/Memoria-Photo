package app.memoria.ui.photos

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.data.PhotosRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The Similar photos page. It opens on the timeline's copy, so the grid is there on the first frame. */
class ClusterViewModel(app: Application, private val photo: Long) : AndroidViewModel(app) {
    var cluster by mutableStateOf(PhotosRepository.cluster(photo))
        private set
    var gone by mutableStateOf(false) // a load found one photo or none
        private set
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            val fresh = PhotosRepository.loadCluster(getApplication(), photo)
            if (fresh != null) cluster = fresh
            gone = fresh == null || fresh.others.isEmpty()
        }
    }
}
