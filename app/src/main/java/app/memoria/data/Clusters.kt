package app.memoria.data

import android.content.Context
import app.memoria.ml.Tagger
import app.memoria.ml.dot
import kotlin.math.roundToInt

/** Two neighbors in a day are alike at this cosine of their tagger vectors (the same 0.9 as [pickCovers]' twins). A new value clusters again on the next run. */
const val CLUSTER_ALIKE = 0.9f

/** Bump when the rule changes (not the number above): the next run clusters again. */
private const val CLUSTER_RULE = 1

fun clusterStamp() = CLUSTER_RULE * 1000 + (CLUSTER_ALIKE * 1000).roundToInt()

/** [ids]: the photos, oldest first. [best]: the one with the sharpest face, else the oldest. */
class Cluster(val ids: List<Long>, val best: Long)

/**
 * The alike runs of one day. [day] is newest first, as the timeline has it. A photo joins the run when it is [alike] to the one before it;
 * a photo with no vector (a video, an unread photo) ends the run. [quality]: photo id to its sharpest face. A run of one is no cluster.
 */
fun findClusters(day: List<Tile>, vectors: Map<Long, FloatArray>, quality: Map<Long, Float>, alike: Float = CLUSTER_ALIKE): List<Cluster> {
    val out = mutableListOf<Cluster>()
    var run = mutableListOf<Long>()
    fun end() {
        if (run.size > 1) out += Cluster(run, run.maxByOrNull { quality[it] ?: -1f }!!) // the first of equals: the oldest
        run = mutableListOf()
    }
    for (t in day.asReversed()) {
        val v = vectors[t.id]?.takeIf { it.isNotEmpty() } // empty: the tagger could not read it
        if (v == null) { end(); continue }
        val before = run.lastOrNull()?.let { vectors[it] }
        if (before == null || dot(v, before) < alike) end()
        run += t.id
    }
    end()
    return out
}

/** "Today", "Yesterday" or "Sat, 11 Oct": the day label the timeline uses. */
fun dayLabel(date: Long, today: java.time.LocalDate = java.time.LocalDate.now()): String {
    val day = java.time.Instant.ofEpochMilli(date).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    return if (day == today) "Today" else if (day == today.minusDays(1)) "Yesterday" else java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM").format(day)
}

/** The photos a tile stands for: its whole cluster, or itself. */
val Tile.group: List<Tile> get() = stack.ifEmpty { listOf(this) }

/**
 * The Days grid with each cluster as one tile: its best photo, where that photo sits, with the cluster in [Tile.stack]. The others leave the grid.
 * A cluster with one photo left on the phone is a plain photo, and so is every photo of a row with an old stamp. A photo whose day changed since
 * (its date, or the phone's time zone) is not in the stack: it shows alone in its new day.
 */
fun groupClusters(items: List<TimelineItem>, rows: List<PhotoClusterRow>): List<TimelineItem> {
    val stamp = clusterStamp()
    val byPhoto = rows.filter { it.stamp == stamp }.associate { it.photoId to it.clusterId }
    val tiles = items.filterIsInstance<Tile>().associateBy { it.id }
    val dayOf = HashMap<Long, String>()
    var day = ""
    for (x in items) if (x is Header) { if (!x.month) day = x.key } else if (x is Tile) dayOf[x.id] = day
    val coverOf = HashMap<Long, Tile>() // photo id to its cluster's tile, for the clusters with 2 photos or more in one day here
    for ((cluster, ids) in byPhoto.entries.groupBy({ it.value }, { it.key })) {
        val all = ids.mapNotNull { tiles[it] }.sortedWith(compareBy({ it.date }, { it.id }))
        val head = tiles[cluster] ?: all.firstOrNull() ?: continue
        val stack = all.filter { dayOf[it.id] == dayOf[head.id] }
        if (stack.size > 1) head.copy(stack = stack).let { c -> stack.forEach { coverOf[it.id] = c } }
    }
    return items.mapNotNull { x ->
        val cover = if (x is Tile) coverOf[x.id] else null
        if (cover == null) x else if (cover.id == (x as Tile).id) cover else null
    }
}

/** One cluster, opened: its [best] photo and the [others], oldest first. */
class ClusterView(val best: Tile, val others: List<Tile>)

/** The cluster of [photo] from its [rows] and the [tiles] still on the phone; null when none is. */
fun clusterView(photo: Long, rows: List<PhotoClusterRow>, tiles: List<Tile>): ClusterView? {
    val all = tiles.sortedWith(compareBy({ it.date }, { it.id }))
    val best = all.firstOrNull { it.id == rows.firstOrNull()?.clusterId } ?: all.firstOrNull { it.id == photo } ?: all.firstOrNull() ?: return null
    return ClusterView(best, all - best)
}

/** What a pass must do: cluster these [days] again, and forget the rows of the [gone] photos. */
class ClusterWork(val days: List<List<Tile>>, val gone: List<Long>)

/**
 * The days (newest first, each newest first) that need clustering: a day with a photo that has a vector but no row of this [stamp], or with a
 * cluster that lost a photo. The other days keep their rows. [tagged]: the photos with a vector row. A video is never a reason.
 */
fun clusterWork(days: List<List<Tile>>, rows: List<PhotoClusterRow>, tagged: Set<Long>, stamp: Int): ClusterWork {
    val checked = rows.filter { it.stamp == stamp }.mapTo(HashSet()) { it.photoId }
    val present = days.flatMapTo(HashSet()) { d -> d.map { it.id } }
    val gone = rows.filter { it.photoId !in present }
    val lostClusters = gone.mapTo(HashSet()) { it.clusterId }
    val lostMate = rows.filter { it.clusterId in lostClusters }.mapTo(HashSet()) { it.photoId } // the photos left in a cluster that lost one
    val dirty = days.filter { d -> d.any { (it.duration == null && it.id in tagged && it.id !in checked) || it.id in lostMate } }
    return ClusterWork(dirty, gone.map { it.photoId })
}

/** Clusters the days that need it ([clusterWork]) and saves the result. A day at a time, so only its vectors are in memory. */
suspend fun saveClusters(context: Context): Boolean {
    val dao = Db.get(context).index()
    val stamp = clusterStamp()
    val tagged = dao.taggedIds(Tagger.VERSION).toHashSet() // an empty vector row is an unreadable photo: checked, alone
    val days = mutableListOf<List<Tile>>()
    var day = mutableListOf<Tile>()
    for (x in timeline(context)) when (x) {
        is Header -> { if (day.isNotEmpty()) days += day; day = mutableListOf() }
        is Tile -> day += x
    }
    if (day.isNotEmpty()) days += day
    val work = clusterWork(days, dao.clusters(), tagged, stamp)
    if (work.days.isEmpty() && work.gone.isEmpty()) return false
    val quality = dao.faceQuality()
    val fresh = mutableListOf<PhotoClusterRow>()
    for (d in work.days) {
        val vectors = d.map { it.id }.chunked(500).flatMap { dao.vectorsOf(Tagger.VERSION, it) }.associate { it.photoId to it.vector }
        val bestOf = HashMap<Long, Long>()
        for (c in findClusters(d, vectors, quality)) c.ids.forEach { bestOf[it] = c.best }
        d.filter { it.id in tagged }.mapTo(fresh) { PhotoClusterRow(it.id, bestOf[it.id] ?: it.id, stamp) }
    }
    dao.replaceClusters(work.gone, fresh)
    return true
}

/** The photos were clustered by an older rule or threshold (or never): the library is indexed already, so a run is needed to fill the table. */
fun clustersStale(context: Context) = context.getSharedPreferences("index", Context.MODE_PRIVATE).getInt("clusters", 0) != clusterStamp()

/** After an index run: always, when [force] (photos came or went); else only when [clusterStamp] changed since the last run. A run that finds nothing new does nothing. */
suspend fun updateClusters(context: Context, force: Boolean) {
    val prefs = context.getSharedPreferences("index", Context.MODE_PRIVATE)
    if (!force && prefs.getInt("clusters", 0) == clusterStamp()) return
    if (saveClusters(context)) clustersSaved.value++ // the Photos grid reads them again
    prefs.edit().putInt("clusters", clusterStamp()).apply()
}
