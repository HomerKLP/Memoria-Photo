package app.memoria.data

import android.content.Context
import android.os.Trace
import app.memoria.ml.Tagger
import app.memoria.ml.dot
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One month or year tile: its name, how many photos it holds, and the 3 photos that stand for it. */
class Period(val key: String, val year: Int, val name: String, val count: Int, val covers: List<Tile>)

// a document, a meme or junk ([JUNK_TAG]) is a poor face for a month, and so is a file that is not a [Tile.real] photo; a video comes after the photos. They cover a month only when it has nothing better
private val notCovers = setOf("document", "meme", JUNK_TAG)

// two photos this alike (cosine of the tagger's vectors) are twins: a burst or a retake. 0.96 for a pair 9 s apart, 0.5 to 0.86 for the others of that month.
private const val TWIN = 0.9f

// a month or a year picks its covers from its best 24, so only 24 vectors are read per group. With 12, a third fewer months get 3 different subjects.
private const val COVER_POOL = 24

private fun Tile.tier(scores: Map<Long, Map<String, Float>>) =
    (if (!real || scores[id].orEmpty().keys.any { it in notCovers }) 2 else 0) + (if (duration != null) 1 else 0)

/** A group's best [COVER_POOL] photos, tier by tier: real photos, real videos, then the rest (photos, then videos). Inside a tier: favorite, `nice` score, newest. */
fun coverPool(tiles: List<Tile>, scores: Map<Long, Map<String, Float>>): List<Tile> =
    tiles.sortedWith(
        compareByDescending<Tile> { it.favorite }
            .thenByDescending { scores[it.id]?.get(COVER_TAG) ?: Float.NEGATIVE_INFINITY } // a photo with no score after every scored one
            .thenByDescending { it.date },
    ).sortedBy { it.tier(scores) }.take(COVER_POOL) // stable: the rank stays inside each tier

/**
 * The 3 covers, from the [coverPool]. The best is the first; each next one is the best left that shares no subject tag (selfie, food,
 * city...) with the covers so far, so a month is not 3 shots of one thing. A photo with no subject tag waits for the ones that have
 * one, unless it is a favorite. A lower tier is used only when the ones above run out, and a
 * photo that is a twin of a cover ([vectors]: photo id to tagger vector) never is, so a month of twins has fewer covers.
 * [scores]: photo id to tag id to score.
 */
fun pickCovers(tiles: List<Tile>, scores: Map<Long, Map<String, Float>>, vectors: Map<Long, FloatArray> = emptyMap()): List<Tile> {
    val picked = mutableListOf<Tile>()
    val used = mutableSetOf<String>()
    fun twin(t: Tile): Boolean {
        val v = vectors[t.id] ?: return false
        return picked.any { p -> vectors[p.id]?.let { dot(v, it) >= TWIN } == true }
    }
    for (tier in coverPool(tiles, scores).groupBy { it.tier(scores) }.values) {
        for (untagged in listOf(false, true)) for (t in tier) {
            val tags = scores[t.id].orEmpty().keys - COVER_TAG
            if (picked.size == 3 || t in picked || tags.isEmpty() && !untagged && !t.favorite && picked.isNotEmpty()) continue
            val subject = tags.ifEmpty { setOf("") } // a photo with no tag is its own subject
            if (subject.none { it in used } && !twin(t)) { picked += t; used += subject }
        }
        for (t in tier) if (picked.size < 3 && t !in picked && !twin(t)) picked += t
    }
    return picked
}

private val monthOnly = DateTimeFormatter.ofPattern("LLLL")

/** The timeline's tiles by month: the header key, the month, the tiles. Newest first. */
private fun monthGroups(items: List<TimelineItem>): List<Triple<String, YearMonth, List<Tile>>> {
    val byMonth = LinkedHashMap<String, MutableList<Tile>>()
    var current: MutableList<Tile>? = null
    for (x in items) when (x) {
        is Header -> if (x.month) current = byMonth.getOrPut(x.key) { mutableListOf() }
        is Tile -> current?.add(x)
    }
    // the month of a group is the month of its first photo, in the zone the timeline groups by
    val zone = ZoneId.systemDefault()
    return byMonth.filterValues { it.isNotEmpty() }.map { (key, tiles) -> Triple(key, YearMonth.from(Instant.ofEpochMilli(tiles.first().date).atZone(zone)), tiles) }
}

/** The timeline as month tiles, or as year tiles when [years] is set. Newest first, like the timeline. */
fun periods(items: List<TimelineItem>, scores: Map<Long, Map<String, Float>>, years: Boolean, vectors: Map<Long, FloatArray> = emptyMap()): List<Period> = traced("periods") {
    val months = monthGroups(items)
    if (years) months.groupBy({ it.second.year }, { it.third }).map { (y, groups) ->
        val tiles = groups.flatten()
        Period("y$y", y, y.toString(), tiles.size, pickCovers(tiles, scores, vectors))
    } else months.map { (key, ym, tiles) ->
        Period(key, ym.year, monthOnly.format(ym), tiles.size, pickCovers(tiles, scores, vectors))
    }
}

/** Names [block] in a Perfetto trace (`bench/perf.py --trace`). */
inline fun <T> traced(name: String, block: () -> T): T {
    Trace.beginSection(name)
    try {
        return block()
    } finally {
        Trace.endSection()
    }
}

/** The photos whose vectors [pickCovers] may need: the cover pool of every month and every year. */
fun coverPoolIds(items: List<TimelineItem>, scores: Map<Long, Map<String, Float>>): Set<Long> {
    val months = monthGroups(items)
    val years = months.groupBy({ it.second.year }, { it.third }).values.map { it.flatten() }
    return (months.map { it.third } + years).flatMapTo(HashSet()) { tiles -> coverPool(tiles, scores).map { it.id } }
}

/** The tagger vectors of [ids], for [pickCovers]' twin check. A photo with none (not read yet, or unreadable) is never a twin. */
suspend fun coverVectors(context: Context, ids: Set<Long>): Map<Long, FloatArray> = withContext(Dispatchers.IO) {
    traced("coverVectors") {
        val dao = Db.get(context).index()
        ids.chunked(500).flatMap { dao.vectorsOf(Tagger.VERSION, it) }.associate { it.photoId to it.vector }
    }
}
