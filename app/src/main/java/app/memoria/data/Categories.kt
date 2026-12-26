package app.memoria.data

import android.content.Context
import app.memoria.ml.Models
import app.memoria.ml.Tagger
import app.memoria.ml.dot
import app.memoria.ml.objectsFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A photo tag from `assets/tags.json` (`bench/tags.py export`): a photo has it when dot(its vector, [vector]) > [cutoff]. */
class Tag(val id: String, val name: String, val words: List<String>, val cutoff: Float, val vector: FloatArray) {
    companion object {
        /** No tags when the file was made for another tagger model. */
        fun parse(json: String): List<Tag> {
            val o = JSONObject(json)
            if (o.getInt("model") != Tagger.VERSION) return emptyList()
            val tags = o.getJSONArray("tags")
            return List(tags.length()) { i ->
                val t = tags.getJSONObject(i)
                val words = t.getJSONArray("words")
                val v = t.getJSONArray("vector")
                Tag(t.getString("id"), t.getString("name"), List(words.length()) { words.getString(it) }, t.getDouble("cutoff").toFloat(), FloatArray(v.length()) { v.getDouble(it).toFloat() })
            }
        }

        @Volatile private var loaded: List<Tag>? = null

        /** Hash of `tags.json`, set by [load]: stored tags from another file are stale. */
        @Volatile var stamp = 0
            private set

        /** Parsed once per process. */
        fun load(context: Context) = loaded ?: synchronized(this) {
            loaded ?: context.assets.open("tags.json").bufferedReader().readText().let { stamp = it.hashCode(); parse(it) }.also { loaded = it }
        }
    }
}

/** The cover tag from `tags.json`: not a category, only the prompt that picks a Place cover. */
const val COVER_TAG = "nice"

/** The junk lines from `tags.json` (an empty shot, a screen, a paper, a label): not a category, a photo that hits one is a cover only when there is nothing better. */
const val JUNK_TAG = "junk"

/** Tags from `tags.json` that only pick covers. The last four are the collage's themes with no category of their own (`docs/tagger.md`, "Cover lines"). */
private val notCategories = setOf(COVER_TAG, JUNK_TAG, "city", "nature", "friends", "portrait")

/** A tag and its photos, newest first. [cover] is the photo the tagger is surest of. */
class Category(val id: String, val name: String, val words: List<String>, val cover: Tile, val tiles: List<Tile>)

/**
 * A photo's tags for [PhotoTagRow.tags]: each tag its [vector] scores above the cutoff, with the score. A [JUNK_TAG] photo gets no
 * [COVER_TAG] score, so every cover pick puts it last. A change here needs a new [Tag.stamp].
 */
fun photoTags(tags: List<Tag>, vector: FloatArray): String {
    val hits = tags.mapNotNull { t -> dot(vector, t.vector).takeIf { it > t.cutoff }?.let { t.id to it } }
    val junk = hits.any { it.first == JUNK_TAG }
    return hits.filterNot { junk && it.first == COVER_TAG }.joinToString(";") { (id, score) -> "$id $score" }
}

/**
 * Tags that have photos, most photos first. [tiles] drops photos gone from the phone. Photos only: videos have no vector.
 * [pets]: photos with a cat or dog box and its score, while the object models are here; then they make the pet tag (`docs/objects.md`).
 */
fun categories(tags: List<Tag>, rows: List<PhotoTagRow>, tiles: List<Tile>, pets: Map<Long, Float>? = null): List<Category> {
    val byId = tiles.associateBy { it.id }
    val tagged = HashMap<String, MutableList<Pair<Tile, Float>>>()
    for (r in rows) {
        val tile = byId[r.photoId] ?: continue
        if (r.tags.isNotEmpty()) for (hit in r.tags.split(';')) hit.split(' ').let { (id, score) -> tagged.getOrPut(id) { mutableListOf() } += tile to score.toFloat() }
    }
    return tags.mapNotNull { tag ->
        if (tag.id in notCategories) return@mapNotNull null
        val hits = if (tag.id == "pet" && pets != null) pets.mapNotNull { (id, score) -> byId[id]?.let { it to score } } else tagged[tag.id].orEmpty()
        if (hits.isEmpty()) null
        else Category(tag.id, tag.name, tag.words, hits.maxBy { it.second }.first, hits.map { it.first }.sortedByDescending { it.date })
    }.sortedByDescending { it.tiles.size }
}

/**
 * Scores only the vectors with no tags yet (new photos; all of them after a new `tags.json`), then reads the stored tags.
 * Scoring all 4.4k vectors on each open took ~150 ms of Library's ~280 on the test phone's release build (`bugs.md`).
 */
suspend fun scoredTags(context: Context): Pair<List<Tag>, List<PhotoTagRow>> = withContext(Dispatchers.IO) {
    val tags = Tag.load(context)
    if (tags.isEmpty()) return@withContext tags to emptyList()
    scoreNew(context, tags)
    tags to Db.get(context).index().photoTags(Tag.stamp)
}

// 500 vectors fit one Android read window: a bigger result can lose rows midway (a crash), and a transaction would wait for the index run
private suspend fun scoreNew(context: Context, tags: List<Tag>) {
    val dao = Db.get(context).index()
    dao.untaggedIds(Tagger.VERSION, Tag.stamp).chunked(500).forEach { ids ->
        dao.insertTags(dao.vectorsOf(Tagger.VERSION, ids).map { PhotoTagRow(it.photoId, Tag.stamp, photoTags(tags, it.vector)) })
    }
}

suspend fun loadCategories(context: Context, tiles: List<Tile>, scored: Pair<List<Tag>, List<PhotoTagRow>>? = null): List<Category> = withContext(Dispatchers.IO) {
    val (tags, rows) = scored ?: scoredTags(context)
    if (tags.isEmpty()) emptyList()
    else categories(tags, rows, tiles, if (objectsFiles(context).all { Models.present(it) }) Db.get(context).index().petPhotos() else null)
}

/** The [COVER_TAG] score per photo: how much the photo looks like a nice place (higher = nicer). */
fun niceScores(rows: List<PhotoTagRow>): Map<Long, Float> =
    rows.mapNotNull { r ->
        r.tags.split(';').firstNotNullOfOrNull { hit ->
            hit.split(' ').takeIf { it.size == 2 && it[0] == COVER_TAG }?.let { r.photoId to it[1].toFloat() }
        }
    }.toMap()

/** Every tag a photo hit with its score, "nice" included: photo id to tag id to score. */
fun tagScores(rows: List<PhotoTagRow>): Map<Long, Map<String, Float>> =
    rows.associate { r ->
        r.photoId to r.tags.split(';').mapNotNull { hit -> hit.split(' ').takeIf { it.size == 2 }?.let { it[0] to it[1].toFloat() } }.toMap()
    }

/** One tag on just its photos, for the Category screen: no MediaStore scan of the whole library. */
suspend fun categoryOf(context: Context, id: String): Category? = withContext(Dispatchers.IO) {
    val tags = Tag.load(context)
    val tag = tags.firstOrNull { it.id == id } ?: return@withContext null
    scoreNew(context, tags)
    val dao = Db.get(context).index()
    val rows = dao.photoTags(Tag.stamp)
    val pets = if (id == "pet" && objectsFiles(context).all { Models.present(it) }) dao.petPhotos() else null
    val ids = pets?.keys?.toList() ?: rows.filter { r -> r.tags.split(';').any { it.substringBefore(' ') == id } }.map { it.photoId }
    categories(listOf(tag), rows, photosByIds(context, ids), pets).firstOrNull()
}
