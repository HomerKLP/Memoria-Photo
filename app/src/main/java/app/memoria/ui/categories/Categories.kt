package app.memoria.ui.categories

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.memoria.data.Db
import app.memoria.data.LibraryRepository
import app.memoria.data.PhotoTagRow
import app.memoria.data.Tile
import app.memoria.data.peopleSaved
import app.memoria.data.photosByIds
import app.memoria.data.saveItemOrder
import app.memoria.ml.Models
import app.memoria.ml.Tagger
import app.memoria.ml.dot
import app.memoria.ml.objectsFiles
import app.memoria.ui.common.CloseWhenEmpty
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.cachedProduceState
import app.memoria.ui.common.lift
import app.memoria.ui.library.CoverTile
import app.memoria.ui.library.RowEnd
import app.memoria.ui.library.SectionHead
import app.memoria.ui.library.keepDrag
import app.memoria.ui.photos.rememberPick
import app.memoria.ui.places.Place
import app.memoria.ui.places.PlaceContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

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
private suspend fun loadCategory(context: Context, id: String): Category? = withContext(Dispatchers.IO) {
    val tags = Tag.load(context)
    val tag = tags.firstOrNull { it.id == id } ?: return@withContext null
    scoreNew(context, tags)
    val dao = Db.get(context).index()
    val rows = dao.photoTags(Tag.stamp)
    val pets = if (id == "pet" && objectsFiles(context).all { Models.present(it) }) dao.petPhotos() else null
    val ids = pets?.keys?.toList() ?: rows.filter { r -> r.tags.split(';').any { it.substringBefore(' ') == id } }.map { it.photoId }
    categories(listOf(tag), rows, photosByIds(context, ids), pets).firstOrNull()
}

/** Library's Categories row: up to 12, most photos first, as 96 x 115 dp tiles (5:6), then the round arrow. null (loading) or none yet: grey tiles hold the space, like [PlaceRow]. */
@Composable
fun CategoryRow(categories: List<Category>?, onOpen: (String) -> Unit, onSeeAll: () -> Unit) {
    val shown: List<Category?> = categories?.take(12)?.takeIf { it.isNotEmpty() } ?: List(3) { null }
    LazyRow(
        Modifier.testTag("categoryRow").nestedScroll(keepDrag).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(shown) { c ->
            if (c == null) CoverTile(null, "", "", Modifier.width(96.dp), ratio = 5 / 6f)
            else CoverTile(c.cover, c.name, "${c.tiles.size}", Modifier.width(96.dp).clickable { onOpen(c.id) }, ratio = 5 / 6f)
        }
        if (categories.orEmpty().isNotEmpty()) item { RowEnd(onSeeAll) }
    }
}

/** Every category with photos in the user's order (a drag), then most photos first. Layout per docs/design.html "Categories", like Places. Reuses Library's snapshot. */
@Composable
fun CategoriesScreen(onBack: () -> Unit, onOpenCategory: (String) -> Unit, reload: Int = 0) {
    val context = LocalContext.current
    val saved by peopleSaved.collectAsState()
    LaunchedEffect(saved, reload) { LibraryRepository.load(context, saved, reload) }
    val data by LibraryRepository.data.collectAsState()
    val categories = data?.categories
    val scope = rememberCoroutineScope()
    CategoriesContent(categories, onBack, onOpenCategory, onReorder = { list ->
        // Categories and Library start from the new order on their next frame, before any load
        LibraryRepository.change { it.copy(categories = list) }
        scope.launch { saveItemOrder(context, "categories", list.map { it.id }) }
    })
}

@Composable
fun CategoriesContent(categories: List<Category>?, onBack: () -> Unit = {}, onOpenCategory: (String) -> Unit = {}, onReorder: (List<Category>) -> Unit = {}) {
    // the order while dragging; the next load starts it over from the saved one. [saved]: the last order given to onReorder
    var order by remember(categories) { mutableStateOf(categories.orEmpty()) }
    var saved by remember(categories) { mutableStateOf(categories.orEmpty()) }
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    val reorder = rememberReorderableLazyGridState(gridState) { from, to ->
        order = order.toMutableList().apply { add(indexOfFirst { it.id == to.key }, removeAt(indexOfFirst { it.id == from.key })) }
    }
    // saved on drop, here and not in the handle's onDragStopped: the handle keeps its first lambda, which can hold an old [order]
    LaunchedEffect(reorder.isAnyItemDragging) { if (!reorder.isAnyItemDragging && order != saved) { saved = order; onReorder(order) } }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Categories", categories?.let { if (it.size == 1) "1 category" else "${it.size} categories" }, onBack = onBack)
        SectionHead("In your photos", hint = "Hold and drag to reorder")
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.testTag("categoriesGrid"), state = gridState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(order, key = { it.id }) { c ->
                ReorderableItem(reorder, c.id, animateItemModifier = Modifier.animateItem(fadeInSpec = null)) { lifted ->
                    CoverTile(
                        c.cover, c.name, "${c.tiles.size}",
                        Modifier.longPressDraggableHandle(onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) })
                            .lift(lifted, RoundedCornerShape(12.dp))
                            .testTag("categoryTile").clickable { if (!reorder.isAnyItemDragging) onOpenCategory(c.id) }, // a lift dropped in place is not a tap
                    )
                }
            }
        }
    }
}

/** One category's photos (mockup "Category"): the Place page, since both are a name and photos by month. */
@Composable
fun CategoryScreen(id: String, onBack: () -> Unit, onOpen: (List<Tile>, Tile) -> Unit) {
    val context = LocalContext.current
    val pick = rememberPick()
    val category by cachedProduceState("category$id", pick.changes, isEmpty = { it.tiles.isEmpty() }) {
        loadCategory(context, id).let { Place(0, it?.name.orEmpty(), it?.tiles.orEmpty()) }
    }
    // the last photo was deleted, or the tags are gone: close instead of a blank page
    CloseWhenEmpty(category, category?.tiles?.isEmpty() == true, onBack)
    // no filter: a tag never has videos, so Videos would always be empty
    PlaceContent(category, onBack, onOpen, pick, filterable = false)
}
