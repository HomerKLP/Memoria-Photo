package app.memoria.data

import android.content.Context
import app.memoria.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** What the covers of months and years are picked from: photo id to its tag scores, and to its tagger vector. */
class Covers(val scores: Map<Long, Map<String, Float>> = emptyMap(), val vectors: Map<Long, FloatArray> = emptyMap())

/**
 * The one owner of the Photos timeline, its clusters, its covers and Favorites, for as long as the app process lives.
 * They show at once when the screen opens again, then a load refreshes them. Main thread only.
 */
object PhotosRepository {
    val timeline = MutableStateFlow<List<TimelineItem>?>(null)
    val clusters = MutableStateFlow<List<PhotoClusterRow>?>(null)

    /** Null until the saved scores are read (see [loadScores]). */
    val covers = MutableStateFlow<Covers?>(null)
    val favorites = MutableStateFlow<List<TimelineItem>?>(null)

    /** Goes up on every photo edit (the viewer, select mode, the Locked folder), so the screens showing photos reload. */
    val edits = MutableStateFlow(0)

    /** How many photos and videos a run goes through (see [libraryCount]). */
    val count = MutableStateFlow<Int?>(null)
    private var asked = 0
    private var kept = 0 // loads up to this one must not write: a newer one already did, or a change made them old
    private var askedFavorites = 0 // the same two for [favorites]
    private var keptFavorites = 0

    suspend fun load(context: Context) = load { withContext(Dispatchers.IO) { timeline(context) } }

    internal suspend fun load(read: suspend () -> List<TimelineItem>): List<TimelineItem> {
        val mine = ++asked
        return read().also { if (mine > kept) { kept = mine; timeline.value = it } }
    }

    suspend fun loadFavorites(context: Context) = loadFavorites { withContext(Dispatchers.IO) { timeline(context, favoritesOnly = true) } }

    internal suspend fun loadFavorites(read: suspend () -> List<TimelineItem>) {
        val mine = ++askedFavorites
        read().let { if (mine > keptFavorites) { keptFavorites = mine; favorites.value = it } }
    }

    suspend fun loadClusters(context: Context) {
        clusters.value = withContext(Dispatchers.IO) { Db.get(context).index().clusters() }
    }

    /** The first read of the saved scores: all a month cover needs, so it does not wait for the photo list or the vectors. */
    suspend fun loadScores(context: Context) {
        if (covers.value == null) covers.value = withContext(Dispatchers.Default) { Covers(savedScores(context)) }
    }

    private suspend fun savedScores(context: Context) = scoredTags(context).second.let { rows -> traced("tagScores") { tagScores(rows) } }

    suspend fun loadCovers(context: Context, items: List<TimelineItem>) {
        // off the main thread: tagScores and coverPoolIds took 9 and 20 ms of it at start-up
        covers.value = withContext(Dispatchers.Default) {
            val scores = savedScores(context)
            val pool = traced("coverPoolIds") { coverPoolIds(items, scores) }
            Covers(scores, coverVectors(context, pool))
        }
    }

    suspend fun loadCount(context: Context) {
        count.value = withContext(Dispatchers.IO) { libraryCount(context) }
    }

    /** Everything in the phone's own trash. */
    suspend fun loadTrash(context: Context): List<Trashed> =
        withContext(Dispatchers.IO) { runCatching { trash(context) }.onFailure { AppLog.w("trash: list failed", it) }.getOrDefault(emptyList()) }

    /** The cluster [photo] is in, from what the grid shows; null when it is not there. */
    fun cluster(photo: Long): ClusterView? {
        val saved = clusters.value.orEmpty().filter { it.stamp == clusterStamp() }
        val id = saved.firstOrNull { it.photoId == photo }?.clusterId ?: return null
        val rows = saved.filter { it.clusterId == id }
        val ids = rows.mapTo(HashSet()) { it.photoId }
        return clusterView(photo, rows, timeline.value.orEmpty().filterIsInstance<Tile>().filter { it.id in ids })?.takeIf { it.others.isNotEmpty() }
    }

    /** The same from the saved rows and MediaStore; null when [photo] is gone from the phone too. */
    suspend fun loadCluster(context: Context, photo: Long): ClusterView? = withContext(Dispatchers.IO) {
        val rows = Db.get(context).index().clusterOf(photo).filter { it.stamp == clusterStamp() }
        clusterView(photo, rows, photosByIds(context, rows.map { it.photoId }.ifEmpty { listOf(photo) }))
    }

    /** Total bytes of [ids], for the select top bar. */
    suspend fun sizeOf(context: Context, ids: Collection<Long>): Long = withContext(Dispatchers.IO) { selectedSize(context, ids) }

    /** Writes the favorite flag of each. Returns the ones Android must ask about first. Off the main thread: a few hundred take seconds. */
    suspend fun favorite(context: Context, tiles: List<Tile>, on: Boolean): List<Tile> {
        val foreign = withContext(Dispatchers.IO) { tiles.filter { runCatching { writeFavorite(context, it, on) }.isFailure } }
        setFavorite((tiles - foreign.toSet()).map { it.id }.toSet(), on)
        return foreign
    }

    /** Photos that left the gallery: gone from the grid before the reload. */
    fun forget(ids: Set<Long>) = change { list -> list.filterNot { it is Tile && it.id in ids } }

    /** The hearts change before the reload. */
    fun setFavorite(ids: Set<Long>, on: Boolean) = change { list -> list.map { if (it is Tile && it.id in ids) it.copy(favorite = on) else it } }

    private fun change(transform: (List<TimelineItem>) -> List<TimelineItem>) {
        favorites.value?.let { keptFavorites = askedFavorites; favorites.value = transform(it) }
        val now = timeline.value ?: return // nothing shown yet: the first load must still write
        kept = asked
        timeline.value = transform(now)
    }
}
