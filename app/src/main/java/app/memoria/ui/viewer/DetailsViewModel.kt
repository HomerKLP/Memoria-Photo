package app.memoria.ui.viewer

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.data.Db
import app.memoria.data.FaceVec
import app.memoria.data.PeopleRepository
import app.memoria.data.Person
import app.memoria.data.Tag
import app.memoria.data.Tile
import app.memoria.data.moveFace
import app.memoria.data.newPerson
import app.memoria.data.removeTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Details panel of one photo: its facts, its faces and the fixes to them. */
class DetailsViewModel(app: Application, private val tile: Tile) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    var info by mutableStateOf<PhotoInfo?>(null)
        private set
    var faces by mutableStateOf(emptyList<FaceVec>())
        private set
    var names by mutableStateOf(emptyMap<Long, String?>())
        private set
    val debuggable = app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    var debug by mutableStateOf<List<Pair<String, String>>?>(null)
        private set

    /** The tapped face, and every saved person for its sheet, read only then. */
    var fixing by mutableStateOf<FaceVec?>(null)
        private set
    var people by mutableStateOf<List<Person>?>(null)
        private set
    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            val dao = Db.get(context).index()
            val row = withContext(Dispatchers.IO) { dao.photoRow(tile.id) }
            withContext(Dispatchers.IO) {
                // the town the index saved; parsing the 139k-town list here stalled the first open. Not indexed: no Place.
                val info = runCatching { loadInfo(context, tile, row?.town, row?.townId) }.onFailure { AppLog.w("details: info of ${tile.id} failed", it) }.getOrNull()
                // only this photo's faces and the people's names: no whole-library read
                // people left to right, like the photo, then pets
                val photoFaces = if (tile.duration != null) emptyList() else dao.viewerFaces(tile.id).sortedWith(compareBy({ it.pet }, { it.box[0] }))
                val names = if (photoFaces.isEmpty()) emptyMap() else dao.people().associate { it.id to it.name }
                Triple(info, photoFaces, names)
            }.let { (i, f, n) -> info = i; faces = f; names = n }
            if (debuggable) debug = withContext(Dispatchers.IO) {
                val tags = Tag.load(context)
                debugRows(
                    tile.id, info, row, faces, dao.vectorBytes(tile.id), dao.tagsOf(tile.id, Tag.stamp),
                    tags.associate { it.id to it.name }, dao.boxesOf(tile.id),
                )
            }
        }
    }

    fun fix(face: FaceVec) {
        fixing = face
        viewModelScope.launch { PeopleRepository.namedFirst(context).let { if (fixing === face) people = it } }
    }

    /** Drops the people too: every photo seen keeps its model until the viewer closes. */
    fun cancelFix() {
        fixing = null
        people = null
    }

    fun name(person: Person, name: String) = save {
        it.index().setName(person.id, name.trim().ifEmpty { null })
        AppLog.i("people: ${if (name.isBlank()) "cleared the name of" else "named"} person ${person.id}")
    }

    fun move(face: FaceVec, from: Person?, to: Person) = save { moveFace(it, face, from, to); AppLog.i("people: moved face ${face.id} from ${from?.id} to ${to.id}") }

    fun remove(face: FaceVec, from: Person) = save { removeTag(it, face, from); AppLog.i("people: removed face ${face.id} from ${from.id}") }

    fun startPerson(face: FaceVec, from: Person?, name: String) = save { AppLog.i("people: face ${face.id} became new person ${newPerson(it, face, from, name)}") }

    /** Closes the sheet at once, then writes and reads the row again. */
    private fun save(write: suspend (Db) -> Unit) {
        cancelFix()
        viewModelScope.launch { PeopleRepository.fix(context, write); load() }
    }
}
