package app.memoria.data

import android.content.Context
import androidx.room.withTransaction
import app.memoria.ml.canMerge
import app.memoria.ml.mean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * The one owner of people's data, for as long as the app process lives: People, Library and Search all show [data].
 * It shows at once, [load] refreshes it, [change] takes what a screen just changed. Main thread only.
 */
object PeopleRepository {
    val data = MutableStateFlow<PeopleData?>(null)

    /** The open persons' photos and videos by person id, kept so their page opens on them. No key: not loaded, or none left. */
    val photos = MutableStateFlow<Map<Long, List<Tile>>>(emptyMap())

    /** Settings' Hidden people row. */
    val hiddenCount = MutableStateFlow<Int?>(null)
    private var asked = 0
    private var kept = 0 // loads up to this one must not write: a newer one already did, or a change made them old

    suspend fun load(context: Context) = load { peopleData(Db.get(context).index()) }

    suspend fun load(read: suspend () -> PeopleData): PeopleData {
        val mine = ++asked
        return read().also { if (mine > kept) { kept = mine; data.value = it } }
    }

    /** The next screen shows the change on its first frame, before any load. */
    fun change(transform: (PeopleData) -> PeopleData) {
        kept = asked
        data.update { it?.let(transform) }
    }

    suspend fun loadPhotos(context: Context, id: Long, photoIds: List<Long>) {
        val tiles = withContext(Dispatchers.IO) { runCatching { photosByIds(context, photoIds) }.getOrDefault(emptyList()) }
        photos.update { if (tiles.isEmpty()) it - id else it + (id to tiles) }
    }

    suspend fun loadHiddenCount(context: Context) {
        hiddenCount.value = withContext(Dispatchers.IO) { Db.get(context).index().people().count { it.hidden } }
    }

    suspend fun merges(context: Context): List<MergeRow> = withContext(Dispatchers.IO) { Db.get(context).index().merges() }

    /** Each person's average face, for "most alike first": [data] carries no vectors. */
    suspend fun meanFaces(context: Context): Map<Long, FloatArray> =
        withContext(Dispatchers.IO) { Db.get(context).index().personFaceVecs().groupBy { it.personId!! }.mapValues { mean(it.value) } }

    /** [person] with the vectors [data] leaves out. */
    suspend fun withVectors(context: Context, person: Person): Person {
        val faces = withContext(Dispatchers.IO) { Db.get(context).index().personFaceVecs(person.id) }
        return if (faces.isEmpty()) person else Person(
            faces, faces.firstOrNull { it.id == person.main.id } ?: faces.maxBy { it.quality },
            person.id, person.name, person.hidden, person.coverFaceId, person.pos,
        )
    }

    // NonCancellable: Back right after a tap ends the caller, and the write must still land
    private suspend fun <T> write(context: Context, block: suspend (Db) -> T): T = withContext(Dispatchers.IO + NonCancellable) { block(Db.get(context)) }

    /** [block] saves, then every screen shows [then] at once, or its first frame would show the old state, then flip. */
    private suspend fun write(context: Context, then: (PeopleData) -> PeopleData, block: suspend (Db) -> Unit) =
        withContext(NonCancellable) { write(context, block); change(then) }

    suspend fun setName(context: Context, id: Long, name: String?) =
        write(context, { d -> peopleDataOf(d.people.map { if (it.id == id) it.with(name = name) else it }) }) { it.index().setName(id, name) }

    suspend fun setHidden(context: Context, ids: List<Long>, hidden: Boolean) =
        write(context, { d -> peopleDataOf(d.people.map { if (it.id in ids) it.with(hidden = hidden) else it }) }) { db ->
            db.withTransaction { ids.forEach { db.index().setHidden(it, hidden) } }
        }

    suspend fun setCover(context: Context, id: Long, faceId: Long) =
        write(context, { it.withCover(id, faceId) }) { it.index().setCover(id, faceId) }

    /** The named people in the user's order. */
    suspend fun reorder(context: Context, ids: List<Long>) =
        write(context, { d -> peopleDataOf(d.people.map { p -> ids.indexOf(p.id).let { if (it < 0) p else p.with(pos = it) } }) }) { db ->
            db.withTransaction { ids.forEachIndexed { i, id -> db.index().setPos(id, i) } }
        }

    /** Every person with the vectors [data] leaves out, in the People screen's order. */
    suspend fun allWithVectors(context: Context): List<Person> = withContext(Dispatchers.IO) {
        val dao = Db.get(context).index()
        val byPerson = dao.personFaceVecs().groupBy { it.personId!! }
        peopleDataOf(dao.people().mapNotNull { p -> personOf(p, byPerson[p.id].orEmpty()) }).people
    }

    /** Every person for the viewer's fix sheets: the named first, then most photos first. */
    suspend fun namedFirst(context: Context): List<Person> = withContext(Dispatchers.IO) {
        val dao = Db.get(context).index()
        val byPerson = dao.taggedFaces().groupBy { it.personId }
        dao.people().mapNotNull { p -> personOf(p, byPerson[p.id].orEmpty().map { it.toVec() }) }
            .sortedWith(compareBy({ it.name.isNullOrBlank() }, { -it.photos }))
    }

    /** A fix from the viewer. The Person or Pet screen under it reloads too, and closes if its last face left. */
    suspend fun fix(context: Context, block: suspend (Db) -> Unit) = write(context) { block(it); peopleSaved.value++ }

    /** [face] is [person], and so are its look-alikes [twins]. */
    suspend fun confirm(context: Context, face: FaceVec, person: Person, twins: List<FaceVec>) =
        write(context, { d -> d.answered(twins.associate { it.id to it.withNearSure(true) } + (face.id to face.withYes())) }) { db ->
            db.index().answer(AnswerRow(face.id, person.main.id, true))
            if (twins.isNotEmpty()) db.index().setNearSure(twins.map { it.id })
        }

    suspend fun remove(context: Context, face: FaceVec, from: Person) = write(context, gone(face)) { removeTag(it, face, from) }

    suspend fun notFace(context: Context, face: FaceVec) = write(context, gone(face)) { it.index().notFace(face.id) }

    suspend fun move(context: Context, face: FaceVec, from: Person, to: Person) = write(context, gone(face)) { moveFace(it, face, from, to) }

    /** Returns the new person's id. */
    suspend fun startPerson(context: Context, face: FaceVec, from: Person, name: String): Long {
        var id = 0L
        write(context, gone(face)) { id = newPerson(it, face, from, name) }
        return id
    }

    /** [face] left its person; the next load puts it where it belongs now. */
    private fun gone(face: FaceVec) = { d: PeopleData -> d.answered(mapOf(face.id to null)) }

    // the error is caught inside the write, so a screen that closes meanwhile is not taken for a failed merge
    suspend fun merge(context: Context, into: Person, other: Person) = write(context) { runCatching { mergePeople(it, into, other) } }

    suspend fun mergeAll(context: Context, picked: List<Person>) = write(context) { runCatching { mergeAll(it, picked) } }

    suspend fun unmerge(context: Context, p: Person, faces: List<Long>) = write(context) { unmergePeople(it, p, faces) }
}

/** Everything the People screen shows, in one pass, also warmed at app start (see `preloadPeople`). */
suspend fun peopleData(dao: IndexDao): PeopleData = withContext(Dispatchers.IO) {
    // Faces without vectors: the grid only shows pictures. Merge with ranks by distance, so it loads them itself.
    val faces = dao.taggedFaces()
    val byPerson = faces.groupBy { it.personId }
    // getValue would crash on a person with no faces (stopped index, manual edit); skip it
    peopleDataOf(dao.people().mapNotNull { p -> personOf(p, byPerson[p.id].orEmpty().map { it.toVec() }) })
}

/** Merge with: [other]'s faces join [into]. [into] keeps its name, or takes [other]'s if it has none. */
suspend fun mergePeople(db: Db, into: Person, other: Person) = db.withTransaction {
    require(canMerge(into, other)) { "A person and a pet can't be merged" }
    val dao = db.index()
    val rows = dao.merges()
    // roots, not main faces: the main face of a merged person can be any part's, and Unmerge must split off only what was picked
    dao.merge(MergeRow(mergeRoot(other, rows), mergeRoot(into, rows)))
    dao.movePerson(other.id, into.id)
    if (into.name.isNullOrBlank() && !other.name.isNullOrBlank()) dao.setName(into.id, other.name)
    dao.deletePerson(other.id)
}

/** The merge rows inside [p]: both faces are [p]'s. */
private fun mergesIn(p: Person, rows: List<MergeRow>): List<MergeRow> {
    val ids = p.faces.map { it.id }.toSet()
    return rows.filter { it.face in ids && it.personFace in ids }
}

/** The face all of [p]'s merges lead to: the main face of the first person, before anyone joined. [p]'s main face with no merge. */
fun mergeRoot(p: Person, rows: List<MergeRow>): Long {
    val inside = mergesIn(p, rows)
    return inside.map { it.personFace }.firstOrNull { f -> inside.none { it.face == f } } ?: p.main.id
}

/** Unmerge's list: one face per part merged into [p], the newest merge first. */
fun mergedParts(p: Person, rows: List<MergeRow>): List<FaceVec> =
    mergesIn(p, rows).reversed().map { it.face }.distinct().mapNotNull { f -> p.faces.firstOrNull { it.id == f } }

/** People select > Merge: all join the first one picked with a name, or the first picked. One transaction, so a mix of people and pets changes nothing. */
suspend fun mergeAll(db: Db, picked: List<Person>) = db.withTransaction {
    val into = picked.firstOrNull { !it.name.isNullOrBlank() } ?: picked.first()
    picked.filter { it.id != into.id }.forEach { mergePeople(db, into, it) }
}

/** Unmerge: the parts starting at [faces] leave [p] as people with no name; [p] keeps its id and name (see [carry]'s pins). */
suspend fun unmergePeople(db: Db, p: Person, faces: List<Long>) {
    db.withTransaction {
        val root = mergeRoot(p, db.index().merges())
        db.index().unmerge(faces)
        regroup(db, mapOf(p.id to root))
    }
    peopleSaved.value++
}

/** "Who is this?" > a person: [face] is not [from] (if it had one) but [to]. */
suspend fun moveFace(db: Db, face: FaceVec, from: Person?, to: Person) = db.withTransaction { retag(db.index(), face, from, to.main.id, to.id) }

/** "Who is this?" > New person: a person that starts from [face], its main face. Returns the new person's id. */
suspend fun newPerson(db: Db, face: FaceVec, from: Person?, name: String): Long = db.withTransaction {
    val dao = db.index()
    val id = dao.nextPersonId()
    dao.insertPerson(PersonRow(id, face.id, name))
    retag(dao, face, from, face.id, id)
    id
}

/** "Who is this?" > Remove tag: like No, the next index run may put the face with someone else. */
suspend fun removeTag(db: Db, face: FaceVec, from: Person) = db.withTransaction {
    val dao = db.index()
    dao.dropYes(face.id)
    dao.answer(AnswerRow(face.id, from.main.id, false))
    dao.leavePerson(face.id)
}

/** [face] is not [from] but the person whose main face is [toFace]. One yes per face, so an older yes goes. */
private suspend fun retag(dao: IndexDao, face: FaceVec, from: Person?, toFace: Long, to: Long) {
    dao.dropYes(face.id)
    if (from != null) dao.answer(AnswerRow(face.id, from.main.id, false))
    dao.answer(AnswerRow(face.id, toFace, true))
    dao.setPerson(listOf(face.id), to)
}
