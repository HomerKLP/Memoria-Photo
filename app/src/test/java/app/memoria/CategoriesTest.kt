package app.memoria

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.PhotoTagRow
import app.memoria.data.Tile
import app.memoria.ml.Tagger
import app.memoria.ui.categories.COVER_TAG
import app.memoria.ui.categories.JUNK_TAG
import app.memoria.ui.categories.Tag
import app.memoria.ui.categories.categories
import app.memoria.ui.categories.niceScores
import app.memoria.ui.categories.photoTags
import app.memoria.ui.categories.tagScores
import app.memoria.ui.photos.pickCovers
import app.memoria.ui.places.places
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File

/** Which photos a tag gets, its cover and the order. Robolectric: [Tile] needs a real Uri. */
@RunWith(AndroidJUnit4::class)
class CategoriesTest {

    private fun tile(id: Long, date: Long = 0L) = Tile(id, Uri.parse("content://media/external/images/media/$id"), date, null)

    // 2-number vectors: a photo at (x, y) scores x for A and y for B; nothing scores for C
    private val tags = listOf(
        Tag("a", "A", emptyList(), 0.5f, floatArrayOf(1f, 0f)),
        Tag("b", "B", listOf("bee"), 0.5f, floatArrayOf(0f, 1f)),
        Tag("c", "C", emptyList(), 0.5f, floatArrayOf(-1f, 0f)),
    )

    /** Stored rows for these vectors, scored by [photoTags] as the app does. */
    private fun rows(tags: List<Tag>, vararg v: Pair<Long, FloatArray>) = v.map { (id, vector) -> PhotoTagRow(id, 0, photoTags(tags, vector)) }

    @Test fun aboveTheCutoff_newestFirst_coverIsTheTopScore() {
        val vectors = rows(
            tags,
            1L to floatArrayOf(0.9f, 0.1f),
            2L to floatArrayOf(0.6f, 0.2f),
            3L to floatArrayOf(0.5f, 0.6f), // on A's cutoff: not in A
            4L to floatArrayOf(0.7f, 0.1f),
        )
        val a = categories(tags, vectors, listOf(tile(1, 100), tile(2, 300), tile(3, 200), tile(4, 400))).first { it.id == "a" }
        assertEquals(listOf(4L, 2L, 1L), a.tiles.map { it.id })
        assertEquals(1L, a.cover.id)
    }

    @Test fun mostPhotosFirst_emptyTagsAndGonePhotosLeftOut() {
        val vectors = rows(
            tags,
            1L to floatArrayOf(0f, 1f),
            2L to floatArrayOf(0f, 1f),
            3L to floatArrayOf(1f, 0f),
            9L to floatArrayOf(1f, 0f), // gone from the phone
        )
        val found = categories(tags, vectors, listOf(tile(1), tile(2), tile(3)))
        assertEquals(listOf("b", "a"), found.map { it.id })
        assertEquals(listOf(3L), found[1].tiles.map { it.id })
        assertEquals(listOf("bee"), found[0].words)
    }

    @Test fun tagsFileForAnotherModel_givesNoTags() =
        assertTrue(Tag.parse("""{"model": ${Tagger.VERSION + 1}, "tags": [{"id": "a", "name": "A", "words": [], "cutoff": 0.1, "vector": [1.0]}]}""").isEmpty())

    @Test fun shippedTagsFile_loads() {
        val tags = Tag.load(InstrumentationRegistry.getInstrumentation().targetContext)
        assertTrue(tags.isNotEmpty())
        assertTrue(tags.all { it.vector.size == 768 })
    }

    /** `junk_shots.tsv`: the tagger's vectors of made-up black, finger, grey and white shots, one a line. */
    @Test fun emptyShots_areNeverACoverOrACategory_withTheShippedTags() {
        val tags = Tag.load(InstrumentationRegistry.getInstrumentation().targetContext)
        for (line in File("src/test/resources/junk_shots.tsv").readLines()) {
            val (name, vector) = line.split('\t')
            val rows = rows(tags, 1L to vector.split(' ').map { it.toFloat() }.toFloatArray()) + PhotoTagRow(2, 0, "nice 0.01")
            val tiles = listOf(tile(1, 200), tile(2, 100)) // the empty shot is newer, and its raw score is higher
            assertEquals(name, 2L, pickCovers(tiles, tagScores(rows)).first().id)
            val town = tiles.map { PhotoRow(it.id, "p${it.id}", PhotoKind.camera, townId = 7, town = "Town") }
            assertEquals(name, 2L, places(town, tiles, niceScores(rows)).single().cover?.id)
            assertEquals(name, emptyList<String>(), categories(tags, rows, tiles).map { it.id })
        }
    }

    @Test fun coverOnlyTags_areNoCategories() {
        val tags = Tag.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val hits = tags.mapIndexed { i, t -> PhotoTagRow(i.toLong(), 0, "${t.id} 0.5") } // one photo for each line of the file
        val shown = categories(tags, hits, tags.indices.map { tile(it.toLong()) }).map { it.id }
        assertEquals(14, shown.size)
        assertEquals(emptySet<String>(), shown.toSet() intersect setOf(COVER_TAG, JUNK_TAG, "city", "nature", "friends", "portrait"))
    }

    @Test fun petTag_fromBoxesWhenThereAreAny_coverIsTheSurestBox() {
        val pet = Tag("pet", "Pets", emptyList(), 0.5f, floatArrayOf(1f, 0f))
        val vectors = rows(listOf(pet), 1L to floatArrayOf(0.9f, 0f), 2L to floatArrayOf(0f, 0f))
        val tiles = listOf(tile(1, 100), tile(2, 200), tile(3, 300))
        assertEquals(listOf(1L), categories(listOf(pet), vectors, tiles).single().tiles.map { it.id }) // no boxes: the tagger
        val boxed = categories(listOf(pet), vectors, tiles, mapOf(2L to 0.9f, 3L to 0.6f, 9L to 0.7f)).single() // 9 is gone from the phone
        assertEquals(listOf(3L, 2L), boxed.tiles.map { it.id })
        assertEquals(2L, boxed.cover.id)
    }
}
