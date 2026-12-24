package app.memoria.ui.library

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.memoria.data.FaceVec
import app.memoria.data.LibraryData
import app.memoria.data.LibraryRepository
import app.memoria.data.PeopleData
import app.memoria.data.PeopleRepository
import app.memoria.data.Person
import app.memoria.ml.Models
import app.memoria.ui.common.pollWhile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What Library shows: the shown people in the People screen's order, the unsure faces for the "Help recognize" card, and the rest. */
data class LibraryUiState(val people: List<Person>, val unsure: List<FaceVec>, val library: LibraryData)

/** Null until both are there: the rows arrive together. */
private fun uiState(people: PeopleData?, library: LibraryData?) =
    if (people == null || library == null) null else LibraryUiState(people.people.filter { !it.hidden }, people.unsure, library)

/** The Library tab: [PeopleRepository]'s people and [LibraryRepository]'s rows as one state, so a change to either shows at once. */
class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()

    // Eagerly: the tab is not drawn while a screen covers it, and its first frame back must have the change made there
    val state: StateFlow<LibraryUiState?> = combine(PeopleRepository.data, LibraryRepository.data, ::uiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, uiState(PeopleRepository.data.value, LibraryRepository.data.value))

    val indexing = WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow("index").map { work -> work.any { it.state == WorkInfo.State.RUNNING } }

    /** The models card: its state and the bytes downloaded. */
    var models by mutableStateOf(Models.status(app))
        private set

    private var peopleFor: Pair<Int, Int>? = null

    fun load(saved: Int, reload: Int) {
        viewModelScope.launch { LibraryRepository.load(context, saved, reload) }
        // the tab opened again with nothing new: the people are fresh
        if (peopleFor == saved to reload) return
        peopleFor = saved to reload
        viewModelScope.launch { PeopleRepository.load(context) }
    }

    /** Reads the models card again, and once a second while a download runs. */
    suspend fun watchModels() = pollWhile(
        watch = { it.first == Models.Status.Downloading },
        read = { withContext(Dispatchers.IO) { Models.status(context) } },
    ) { models = it }
}
