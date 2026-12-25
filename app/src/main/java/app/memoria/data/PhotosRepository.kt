package app.memoria.data

import android.content.Context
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
    val covers = MutableStateFlow(Covers())
    val favorites = MutableStateFlow<List<TimelineItem>?>(null)
    private var asked = 0
    private var kept = 0 // loads up to this one must not write: a newer one already did, or a change made them old

    suspend fun load(context: Context) = load { withContext(Dispatchers.IO) { timeline(context) } }

    internal suspend fun load(read: suspend () -> List<TimelineItem>): List<TimelineItem> {
        val mine = ++asked
        return read().also { if (mine > kept) { kept = mine; timeline.value = it } }
    }

    suspend fun loadFavorites(context: Context) {
        favorites.value = withContext(Dispatchers.IO) { timeline(context, favoritesOnly = true) }
    }

    suspend fun loadClusters(context: Context) {
        clusters.value = withContext(Dispatchers.IO) { Db.get(context).index().clusters() }
    }

    suspend fun loadCovers(context: Context, items: List<TimelineItem>) {
        // off the main thread: tagScores and coverPoolIds took 9 and 20 ms of it at start-up
        covers.value = withContext(Dispatchers.Default) {
            val rows = scoredTags(context).second
            val scores = traced("tagScores") { tagScores(rows) }
            val pool = traced("coverPoolIds") { coverPoolIds(items, scores) }
            Covers(scores, coverVectors(context, pool))
        }
    }

    /** Photos that left the gallery: gone from the grid before the reload. */
    fun forget(ids: Set<Long>) = change { list -> list.filterNot { it is Tile && it.id in ids } }

    /** The hearts change before the reload. */
    fun setFavorite(ids: Set<Long>, on: Boolean) = change { list -> list.map { if (it is Tile && it.id in ids) it.copy(favorite = on) else it } }

    private fun change(transform: (List<TimelineItem>) -> List<TimelineItem>) {
        favorites.value = favorites.value?.let(transform)
        val now = timeline.value ?: return // nothing shown yet: the first load must still write
        kept = asked
        timeline.value = transform(now)
    }
}
