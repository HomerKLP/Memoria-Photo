package app.memoria.data

import android.content.Context
import app.memoria.AppLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Everything the Library tab shows but the people (see [PeopleRepository]), loaded in one pass. */
data class LibraryData(
    val albums: List<Album>,        // device folders, in the user's order, then biggest first
    val favorites: Int,
    val videos: Int,
    val trash: Int,
    val places: List<Place> = emptyList(), // towns, in the user's order, then most photos first
    val categories: List<Category> = emptyList(), // tags, in the user's order, then most photos first
    val home: Int? = null, // the town of [homeOf], found on a full load only: it reads every placed photo
) {
    /** Places' top card, null when there is none. */
    val latest: Visit? by lazy { latestVisit(places, home) }
}

/** The tiles Library's rows and the Albums, Places and Categories lists draw as covers: the first ones the warm-up makes. */
fun LibraryData.covers(): List<Tile> =
    albums.mapNotNull { it.tiles.firstOrNull() } + places.mapNotNull { it.cover } + categories.map { it.cover }

/** Each step's ms goes to the log, for `bench/perf.py`. */
suspend fun libraryData(context: Context): LibraryData = withContext(Dispatchers.IO) {
    val dao = Db.get(context).index()
    val start = System.nanoTime()
    val steps = mutableListOf<String>()
    suspend fun <T> timed(name: String, block: suspend () -> T): T {
        val t = System.nanoTime()
        return block().also { steps += "$name ${(System.nanoTime() - t) / 1_000_000}" }
    }
    val albums = timed("albums") { albumsInOrder(context) }
    val all = albums.flatMap { it.tiles }
    // one tag pass for both rows below: each scored the same vectors again before
    val scored = timed("tags") { scoredTags(context) }
    val towns = timed("places") { places(dao.placed(), all, niceScores(scored.second)).byItemOrder(dao.itemOrder("places")) { "${it.id}" } }
    val result = LibraryData(
        albums = albums,
        favorites = all.count { it.favorite },
        videos = all.count { it.duration != null },
        trash = timed("trash") { runCatching { trash(context).size }.getOrDefault(0) },
        places = towns,
        categories = timed("categories") { loadCategories(context, all, scored).byItemOrder(dao.itemOrder("categories")) { it.id } },
        home = timed("home") { homeOf(towns) },
    )
    AppLog.i("library load: ${steps.joinToString(", ")}, total ${(System.nanoTime() - start) / 1_000_000}")
    result
}

/**
 * The one owner of the albums, places, categories and counts, for as long as the app process lives (a ViewModel dies with its
 * activity, and Library would open on grey placeholders again). [data] shows at once, [load] refreshes it, [change] takes what a
 * screen just changed.
 */
object LibraryRepository {
    val data = MutableStateFlow<LibraryData?>(null)
    @Volatile private var asked: List<Any?>? = null

    /**
     * [libraryData] for its keys, shared: Search, Places and Categories show the same snapshot instead of scanning MediaStore
     * and scoring tags again. [PhotosRepository.edits] too: Places opened again after a delete in a town must not show the old copy.
     */
    suspend fun load(context: Context, saved: Int, reload: Int): LibraryData =
        load(listOf(saved, reload, PhotosRepository.edits.value)) { libraryData(context) }

    internal suspend fun load(stamp: List<Any?>, read: suspend () -> LibraryData): LibraryData {
        asked = stamp
        // an older load that ends late must not replace a newer one; but a screen must not wait forever on an empty store
        return sharedValue("library", stamp) { read().also { if (asked == stamp) data.value = it } }.also { data.compareAndSet(null, it) }
    }

    /** Albums alone, scanned again: a folder list must not wait for the rest of the load. */
    suspend fun loadAlbums(context: Context): List<Album> = albumsInOrder(context).also { list -> data.update { it?.copy(albums = list) } }

    /** One album scanned again, null when it is empty now. Albums and Library take it at once, so their first frame has the new count. */
    suspend fun loadAlbum(context: Context, id: Long): Album? {
        val fresh = withContext(Dispatchers.IO) { albums(context, id).firstOrNull() }
        change { d ->
            d.copy(albums = when {
                fresh == null -> d.albums.filter { it.id != id }
                d.albums.none { it.id == id } -> d.albums + fresh
                else -> d.albums.map { if (it.id == id) fresh else it }
            })
        }
        return fresh
    }

    suspend fun reorderAlbums(context: Context, list: List<Album>) {
        change { it.copy(albums = list) }
        saveItemOrder(context, "albums", list.map { "${it.id}" })
    }

    /** One town read again, its photos and tags only; null when it is empty now. Places and Library take it at once, like [loadAlbum]. */
    suspend fun loadPlace(context: Context, id: Int): Place? {
        val fresh = withContext(Dispatchers.IO) {
            val dao = Db.get(context).index()
            Tag.load(context) // sets Tag.stamp
            dao.photosIn(id).let { rows -> places(rows, photosByIds(context, rows.map { it.id }), niceScores(dao.tagsInTown(id, Tag.stamp))) }.firstOrNull()
        }
        change { d ->
            d.copy(places = when {
                fresh == null -> d.places.filter { it.id != id }
                d.places.none { it.id == id } -> d.places + fresh
                else -> d.places.map { if (it.id == id) fresh else it }
            })
        }
        return fresh
    }

    suspend fun reorderPlaces(context: Context, list: List<Place>) {
        change { it.copy(places = list) }
        saveItemOrder(context, "places", list.map { "${it.id}" })
    }

    /** One category read again; null when it is empty now. Categories and Library take it at once, like [loadAlbum]. */
    suspend fun loadCategory(context: Context, id: String): Category? {
        val fresh = categoryOf(context, id)
        change { d ->
            d.copy(categories = when {
                fresh == null -> d.categories.filter { it.id != id }
                d.categories.none { it.id == id } -> d.categories + fresh
                else -> d.categories.map { if (it.id == id) fresh else it }
            })
        }
        return fresh
    }

    suspend fun reorderCategories(context: Context, list: List<Category>) {
        change { it.copy(categories = list) }
        saveItemOrder(context, "categories", list.map { it.id })
    }

    /** Never empty: the Videos screen closes on an empty load, and must not close on an old one. */
    val videos = MutableStateFlow<Videos?>(null)

    /** The albums scanned again, not a full [load]: cheap, and an edit in Videos must not score the tags again. */
    suspend fun loadVideos(context: Context): Videos =
        videosIn(context, loadAlbums(context)).also { videos.value = it.takeIf { v -> v.all.isNotEmpty() } }

    /** The folders the Move to album sheet lists, kept so it opens on the last ones. */
    val targets = MutableStateFlow<List<MoveTarget>?>(null)

    /** Every folder but [except], the one the photos are in. */
    suspend fun loadTargets(context: Context, except: Long) {
        targets.value = withContext(Dispatchers.IO) { moveTargets(context, except) }
    }

    /** The next screen shows the change on its first frame, before any load. */
    fun change(transform: (LibraryData) -> LibraryData) {
        asked = null // a load still running read the data from before this change, so it must not write
        data.update { it?.let(transform) }
        updateShared("library", LibraryData::class.java, transform) // the copy the same keys get again
    }
}

/** Loads Library once at app start: its first open has no data, so it would show grey skeletons. */
suspend fun preloadLibrary(context: Context) {
    if (LibraryRepository.data.value != null) return
    // a failed warm-up is dropped, not thrown: at app start a missing permission would crash the launch
    runCatching { LibraryRepository.load(context, peopleSaved.value, 0) }
}

/**
 * Values several screens show (Library, Search, Places, Categories), built once and shared, with the keys each was built for.
 * A different stamp means the copy is old: Library rebuilt for another [peopleSaved] or after a screen
 * went back to it, so its data changed and the next screen must not show the old one.
 * Each entry is the load itself, so a screen that asks while it runs waits for it instead of loading again.
 */
private val shared = mutableMapOf<String, Any?>()
private val sharedStamps = mutableMapOf<String, List<Any?>>()
// not a screen's scope: a screen that closes mid-load must not cancel the load another screen waits for
private val sharedScope = CoroutineScope(SupervisorJob())

/** The shared value built for exactly this [stamp], or null: a copy built for other keys is out of date. */
internal fun sharedHit(values: Map<String, Any?>, stamps: Map<String, List<Any?>>, key: String, stamp: List<Any?>): Any? =
    if (stamps[key] == stamp) values[key] else null

/** [load] once per [stamp], shared by every screen that asks (see [shared]). */
suspend fun <T : Any> sharedValue(key: String, stamp: List<Any?>, load: suspend () -> T): T {
    val job = synchronized(shared) {
        // a failed load counts as cancelled, so the next ask tries again
        (sharedHit(shared, sharedStamps, key, stamp) as Deferred<*>?)?.takeUnless { it.isCancelled }
            ?: sharedScope.async { load() }.also { shared[key] = it; sharedStamps[key] = stamp }
    }
    @Suppress("UNCHECKED_CAST")
    return job.await() as T
}

/** Replaces a finished [sharedValue] in place; a load still running is left alone. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T : Any> updateShared(key: String, type: Class<T>, transform: (T) -> T) {
    synchronized(shared) {
        val done = (shared[key] as Deferred<*>?)?.takeIf { it.isCompleted && !it.isCancelled }?.getCompleted()
        if (type.isInstance(done)) shared[key] = CompletableDeferred(transform(type.cast(done)!!))
    }
}
