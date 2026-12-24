package app.memoria.data

import android.content.Context
import androidx.room.withTransaction
import app.memoria.ml.canMerge
import app.memoria.ml.mean
import app.memoria.ui.library.LibraryStore
import app.memoria.ui.library.withCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * The one owner of People's data, for as long as the app process lives, like [LibraryStore]. [data] shows at once,
 * [load] refreshes it, [change] takes what a screen just changed. Main thread only.
 */
object PeopleRepository {
    val data = MutableStateFlow<PeopleData?>(null)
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

    suspend fun setName(context: Context, id: Long, name: String?) = write(context) { it.index().setName(id, name) }

    suspend fun setHidden(context: Context, ids: List<Long>, hidden: Boolean) =
        write(context) { db -> db.withTransaction { ids.forEach { db.index().setHidden(it, hidden) } } }

    /** Library and People take the new cover at once, or their first frame would show the old one, then flip. */
    suspend fun setCover(context: Context, id: Long, faceId: Long) {
        write(context) { it.index().setCover(id, faceId) }
        LibraryStore.change { it.withCover(id, faceId) }
        change { it.withCover(id, faceId) }
    }

    /** The named people in the user's order. Library's row takes it at once, for its first frame on Back. */
    suspend fun reorder(context: Context, ids: List<Long>) {
        write(context) { db -> db.withTransaction { ids.forEachIndexed { i, id -> db.index().setPos(id, i) } } }
        LibraryStore.change { d -> d.copy(faces = d.faces.sortedBy { ids.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }) }
    }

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
    val people = dao.people().mapNotNull { p -> personOf(p, byPerson[p.id].orEmpty().map { it.toVec() }) }
        .sortedWith(compareBy({ it.name.isNullOrBlank() }, { it.pos ?: Int.MAX_VALUE }, { -it.photos })) // named first, moved ones in their order, then by photo count
    // hidden people stay in the list, so one opened from Hidden people still shows
    val shown = people.filter { !it.hidden }
    val unsure = shown.flatMap { p -> p.shownFaces.filter { !it.sure } }.sortedBy { it.quality }
    PeopleData(peopleAndPets(shown), people, unsure)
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
