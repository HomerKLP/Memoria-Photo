package app.memoria.ui.people

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.data.FaceVec
import app.memoria.data.PeopleRepository
import app.memoria.data.Person
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Help recognize: the unsure faces to ask about, one by one, and the answers. [personId]: only that person's faces. */
class RecognizeViewModel(app: Application, personId: Long?) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    private var queue by mutableStateOf<List<Pair<FaceVec, Person>>?>(null)

    /** Everyone "Who is this?" knows, with the people made here. Pets too: a New person's name must not be a pet's. */
    var people by mutableStateOf(emptyList<Person>())
        private set
    var at by mutableIntStateOf(0)
        private set
    var skipped by mutableIntStateOf(0)
        private set
    private val settled = mutableSetOf<Long>() // look-alikes of a face answered Yes: settled with it, not asked

    /** Null while loading. */
    val total get() = queue?.size
    val current get() = queue?.getOrNull(at)

    init {
        // loaded once: answers do not reload it, [at] just moves on
        viewModelScope.launch {
            people = PeopleRepository.allWithVectors(context)
            queue = people.filter { if (personId == null) !it.hidden else it.id == personId }
                // one person at a time, so the faces to compare stay put; clearest faces first
                .flatMap { p -> p.shownFaces.filter { !it.sure }.sortedByDescending { it.quality }.map { it to p } }
        }
    }

    fun skip(face: FaceVec) { if (next(face)) skipped++ }

    fun yes(face: FaceVec, person: Person) {
        val twins = person.twinsOf(face)
        settled += twins.map { it.id }
        answer(face) {
            PeopleRepository.confirm(context, face, person, twins)
            AppLog.i("recognize: yes, face ${face.id} is ${person.id}, ${twins.size} look-alikes settled")
        }
    }

    fun no(face: FaceVec, person: Person) = answer(face) {
        PeopleRepository.remove(context, face, person)
        AppLog.i("recognize: no, face ${face.id} is not ${person.id}")
    }

    fun notFace(face: FaceVec) = answer(face) {
        PeopleRepository.notFace(context, face)
        AppLog.i("recognize: face ${face.id} is not a face")
    }

    fun move(face: FaceVec, from: Person, to: Person) = answer(face) {
        PeopleRepository.move(context, face, from, to)
        AppLog.i("recognize: face ${face.id} moved from ${from.id} to ${to.id}")
    }

    fun newPerson(face: FaceVec, from: Person, name: String) = answer(face) {
        val id = PeopleRepository.startPerson(context, face, from, name)
        AppLog.i("recognize: face ${face.id} became new person $id")
        people = people + Person(listOf(face), face, id, name) // so the next face can pick them
    }

    // NonCancellable: Back right after an answer closes this screen, and the answer must still land
    private fun answer(face: FaceVec, write: suspend () -> Unit) {
        if (next(face)) viewModelScope.launch { withContext(NonCancellable) { write() } }
    }

    /** On to the next face not settled yet. False if [face] was already answered: a fast double tap must not answer or skip twice. */
    private fun next(face: FaceVec): Boolean {
        val q = queue ?: return false
        if (current?.first?.id != face.id) return false
        at = (at + 1 until q.size).firstOrNull { q[it].first.id !in settled } ?: q.size
        return true
    }
}
