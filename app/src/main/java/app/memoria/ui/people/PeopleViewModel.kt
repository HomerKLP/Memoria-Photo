package app.memoria.ui.people

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.data.MergeRow
import app.memoria.data.PeopleData
import app.memoria.data.PeopleRepository
import app.memoria.data.Person
import app.memoria.data.Tile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** People & pets, one person, and Hidden people: what they show and what the user does there. */
class PeopleViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    val data: StateFlow<PeopleData?> get() = PeopleRepository.data
    var merges by mutableStateOf(emptyList<MergeRow>())
        private set
    var unmerging by mutableStateOf(false) // a full regroup takes a few seconds
        private set
    var error by mutableStateOf<String?>(null) // a merge that failed, until the screen has shown it
        private set
    val photos: StateFlow<Map<Long, List<Tile>>> get() = PeopleRepository.photos
    private var loading: Job? = null
    private var loadingPhotos: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            launch { merges = PeopleRepository.merges(context) }
            PeopleRepository.load(context)
        }
    }

    /** The open person's photos. */
    fun loadPhotos(id: Long, photoIds: List<Long>) {
        loadingPhotos?.cancel()
        loadingPhotos = viewModelScope.launch { PeopleRepository.loadPhotos(context, id, photoIds) }
    }

    fun errorShown() { error = null }

    suspend fun meanFaces() = PeopleRepository.meanFaces(context)

    suspend fun withVectors(p: Person) = PeopleRepository.withVectors(context, p)

    fun rename(p: Person, name: String) = change("${if (name.isBlank()) "cleared the name of" else "named"} person ${p.id}") {
        PeopleRepository.setName(context, p.id, name.trim().ifEmpty { null })
    }

    fun setHidden(people: List<Person>, hidden: Boolean) =
        change("${if (hidden) "hid" else "unhid"} ${people.singleOrNull()?.let { "person ${it.id}" } ?: "${people.size} people"}") {
            PeopleRepository.setHidden(context, people.map { it.id }, hidden)
        }

    fun setCover(p: Person, faceId: Long) = change("cover of ${p.id} set to face $faceId") { PeopleRepository.setCover(context, p.id, faceId) }

    fun reorder(ids: List<Long>) = change("reordered ${ids.size} people") { PeopleRepository.reorder(context, ids) }

    fun merge(p: Person, other: Person) = merging("${other.id} into ${p.id}") { PeopleRepository.merge(context, p, other) }

    fun mergeAll(picked: List<Person>) = merging("${picked.size} people into one") { PeopleRepository.mergeAll(context, picked) }

    /** [onDone] when the split is saved; the save itself makes the screen load again. */
    fun unmerge(p: Person, faces: List<Long>, onDone: () -> Unit) {
        unmerging = true
        viewModelScope.launch {
            PeopleRepository.unmerge(context, p, faces)
            AppLog.i("people: split ${faces.size} parts off ${p.id}")
            unmerging = false
            onDone()
        }
    }

    private fun change(done: String, write: suspend () -> Unit) {
        viewModelScope.launch {
            write()
            AppLog.i("people: $done")
            load()
        }
    }

    private fun merging(what: String, write: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            write().onSuccess { AppLog.i("people: merged $what") }
                .onFailure { AppLog.w("people: merge of $what failed", it); error = it.message }
            load()
        }
    }
}
