package app.memoria

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Db
import app.memoria.data.FaceRow
import app.memoria.data.IndexControl
import app.memoria.data.PersonRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.PhotoVectorRow
import app.memoria.data.Tag
import app.memoria.data.libraryData
import app.memoria.data.peopleSaved
import app.memoria.data.photosByIds
import app.memoria.data.saveItemOrder
import app.memoria.ml.Tagger
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.people.faceBitmaps
import app.memoria.data.PhotosRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * A change made on one screen shows in Library and People, on the real [App].
 * The "first frame" cases hold every loading thread before going Back, so only what the app kept in memory can show.
 * Adds two photos in two albums and two named people; runs on an emulator, never on the phone.
 */
class LibraryDataTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.getExternalFilesDir(null), "test")
    private val dao = Db.get(context).index()

    private val dbPhotos = mutableListOf<Long>() // photos only the DB has, one per face
    private val people = mutableListOf<Long>()
    private val uris = mutableListOf<Uri>()
    private val photos = mutableListOf<Long>() // the MediaStore photos
    private val buckets = mutableListOf<String>()
    private var release: CountDownLatch? = null
    private val run = System.nanoTime() % 100_000 // names no other test had, so old cached data can't pass a wait
    private val nameA = "Test A $run"
    private val nameB = "Test B $run"

    @Before fun setUp() {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (p in listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            ui.grantRuntimePermission(context.packageName, p)
        }
        IndexControl.pause(context)
        context.getSharedPreferences("media", 0).edit().putBoolean("asked", true).commit()
        faceBitmaps.evictAll() // face ids come back after a delete, with another test's picture
        peopleSaved.value++ // or Library reuses the snapshot another test built for the same keys
        for (name in listOf("DataTestA", "DataTestB")) {
            val uri = photoIn(name)
            photos += ContentUris.parseId(uri)
            buckets += context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.BUCKET_ID), null, null)!!.use { it.moveToFirst(); it.getString(0) }
        }
        person(nameA, 0, listOf(Color.Red, Color.Blue))
        person(nameB, 1, listOf(Color.Green))
    }

    @After fun tearDown() {
        release?.countDown()
        uris.forEach { context.contentResolver.delete(it, null, null) }
        runBlocking {
            people.forEach { dao.deletePerson(it) }
            dao.deleteFaces(dbPhotos)
            dao.deletePhotos(dbPhotos + photos)
            dao.deleteVectors(photos)
            dao.deleteTags(photos)
            for (kind in listOf("albums", "places", "categories")) saveItemOrder(context, kind, emptyList())
        }
    }

    private fun photoIn(album: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$album.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/$album")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        context.contentResolver.openOutputStream(uri)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        uris += uri
        return uri
    }

    /** Like a delete in the viewer or in select mode: both bump [PhotosRepository.edits]. */
    private fun delete(uri: Uri) {
        context.contentResolver.delete(uri, null, null)
        uris -= uri // tearDown may not delete it again
        rule.runOnIdle { PhotosRepository.edits.value++ }
    }

    private fun picture(color: Color) = ByteArrayOutputStream().also {
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color.toArgb()) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun face(color: Color, quality: Float = 0.9f): Long = runBlocking {
        val photo = 9_000_000_101L + dbPhotos.size
        dbPhotos += photo
        dao.insert(
            PhotoRow(photo, "Pictures/DataTest/$photo.jpg", PhotoKind.camera),
            listOf(FaceRow(photoId = photo, box = FloatArray(4), score = 0.9f, landmarks = FloatArray(10), vector = FloatArray(4), quality = quality, thumb = picture(color))),
        )
        dao.photoFaces(photo).single().id
    }

    /** A named person with one face per color; the first face is the cover. */
    private fun person(name: String, pos: Int?, colors: List<Color>): Long = runBlocking {
        val faces = colors.map { face(it) }
        val id = dao.nextPersonId()
        dao.insertPerson(PersonRow(id, faces.first(), name = name, pos = pos))
        dao.setPerson(faces, id)
        people += id
        id
    }

    private fun facesOf(person: Long) = runBlocking { dao.taggedFaces().filter { it.personId == person }.map { it.id }.sorted() }

    private fun start() = rule.setContent { MemoriaTheme { Surface { App(dir) } } }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun waitFor(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun waitGone(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun openLibrary() {
        start()
        rule.onNodeWithText("Library").performClick()
        waitFor(nameA)
    }

    private fun seeAll(section: String) {
        val y = rule.onNodeWithText(section).performScrollTo().fetchSemanticsNode().boundsInRoot.center.y
        val links = rule.onAllNodesWithContentDescription("See all")
        links[links.fetchSemanticsNodes().indexOfFirst { abs(it.boundsInRoot.center.y - y) < 20f }].performClick()
    }

    private fun left(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.x // bounds are zero below the screen edge

    private fun drag(text: String, onto: String) {
        val target = rule.onNodeWithText(onto).fetchSemanticsNode().boundsInRoot.center
        val node = rule.onNodeWithText(text)
        val from = node.fetchSemanticsNode().boundsInRoot.center
        node.performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy((target - from) / 10f) }
            up()
        }
        rule.waitForIdle()
    }

    /** Keeps every loading thread busy, so no load can land: what shows from now on was kept in memory. */
    private fun holdLoads(computing: Boolean = false) {
        val hold = CountDownLatch(1).also { release = it }
        val cores = if (computing) maxOf(2, Runtime.getRuntime().availableProcessors()) else 0 // Dispatchers.Default runs one per core
        val busy = CountDownLatch(64 + cores) // Dispatchers.IO runs 64 at once
        repeat(cores) { CoroutineScope(Dispatchers.Default).launch { busy.countDown(); hold.await() } }
        repeat(64) { CoroutineScope(Dispatchers.IO).launch { busy.countDown(); hold.await() } }
        assertTrue(busy.await(10, TimeUnit.SECONDS))
    }

    private fun SemanticsNodeInteraction.shows(color: Color): Boolean {
        val map = captureToImage().toPixelMap()
        return (0 until map.width step 4).any { x ->
            (0 until map.height step 4).any { y -> map[x, y].let { abs(it.red - color.red) + abs(it.green - color.green) + abs(it.blue - color.blue) < 0.2f } }
        }
    }

    private fun openPersonA() {
        openLibrary()
        rule.onNodeWithText(nameA).performClick()
        rule.onNodeWithContentDescription("More").performClick()
    }

    @Test fun rename_showsInLibraryAndPeople() {
        openPersonA()
        rule.onNodeWithText("Rename").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("Test Z $run")
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(10_000) { runBlocking { dao.people().any { it.name == "Test Z $run" } } }
        back()
        waitFor("Test Z $run")
        seeAll("People & pets")
        waitFor("Test Z $run")
        waitGone(nameA)
    }

    @Test fun rename_isOnLibraryFirstFrame() {
        openPersonA()
        rule.onNodeWithText("Rename").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("Test Z $run")
        rule.onNodeWithText("Save").performClick()
        waitFor("Test Z $run")
        rule.waitForIdle()
        holdLoads()
        back()
        rule.onNodeWithText(nameB).assertExists()
        rule.onNodeWithText("Test Z $run").assertExists()
        rule.onNodeWithText(nameA).assertDoesNotExist()
    }

    @Test fun rename_isOnSearchFirstFrame() {
        context.getSharedPreferences("search", 0).edit().clear().commit() // an old recent with this id would show the name twice
        openLibrary()
        rule.onNodeWithText("Search people, places, dates").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        waitFor(nameA)
        rule.onNodeWithText(nameA).performClick()
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Rename").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("Test Z $run")
        rule.onNodeWithText("Save").performClick()
        waitFor("Test Z $run")
        rule.waitForIdle()
        holdLoads(computing = true) // Search builds its rows there
        back()
        rule.onNodeWithText(nameB).assertExists()
        rule.onAllNodesWithText(nameA).assertCountEquals(0)
        rule.onAllNodesWithText("Test Z $run").assertCountEquals(2) // the people row and the recents
    }

    @Test fun hide_leavesLibraryAndPeople() {
        openPersonA()
        rule.onNodeWithText("Hide person").performClick()
        rule.onNodeWithText("Hide").performClick() // back to Library by itself
        waitGone(nameA)
        seeAll("People & pets")
        waitFor(nameB)
        waitGone(nameA)
    }

    // select mode in the Photos tab: no screen opens over the tabs, so nothing "comes back" to Library
    @Test fun gridFavorites_changeTheCountInLibrary() {
        openLibrary()
        val count = runBlocking { libraryData(context).favorites }
        rule.onNode(hasText("Favorites") and hasText("$count")).assertExists()
        val tiles = runBlocking { photosByIds(context, photos) }
        assertTrue(runBlocking { PhotosRepository.favorite(context, tiles, true) }.isEmpty())
        rule.runOnIdle { PhotosRepository.edits.value++ }
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Favorites") and hasText("${count + 2}")).fetchSemanticsNodes().isNotEmpty() }
    }

    // an index run saves people and bumps [peopleSaved]
    @Test fun indexSave_showsANewPersonInTheOpenLibrary() {
        openLibrary()
        person("Test C $run", null, listOf(Color.Yellow))
        peopleSaved.value++
        waitFor("Test C $run")
    }

    @Test fun indexSave_showsANewPersonInTheOpenPeople() {
        openLibrary()
        seeAll("People & pets")
        waitFor(nameA)
        person("Test C $run", null, listOf(Color.Yellow))
        peopleSaved.value++
        waitFor("Test C $run")
    }

    @Test fun newCover_isOnLibraryAndPeopleFirstFrame() {
        val (a, second) = people[0] to facesOf(people[0])[1]
        openPersonA()
        rule.onNodeWithText("Change cover").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("coverFace-$second").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(10_000) { rule.onNodeWithTag("coverFace-$second").shows(Color.Blue) }
        rule.onNodeWithTag("coverFace-$second").performClick()
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(10_000) { runBlocking { dao.people().single { it.id == a }.coverFaceId == second } }
        rule.waitForIdle()
        holdLoads()
        back()
        assertTrue("Library shows the old cover", rule.onNodeWithText(nameA).shows(Color.Blue))
        seeAll("People & pets")
        assertTrue("People shows the old cover", rule.onNodeWithText(nameA).shows(Color.Blue))
    }

    @Test fun recognizeAnswer_removesTheCardOnLibraryFirstFrame() {
        val unsure = face(Color.Magenta, quality = 0.2f)
        runBlocking { dao.setPerson(listOf(unsure), people[0]) }
        openLibrary()
        waitFor("1 face to check")
        rule.onNodeWithText("Review").performClick()
        waitFor("Yes")
        rule.onNodeWithText("Yes").performClick()
        rule.waitUntil(10_000) { runBlocking { dao.answers().any { it.faceId == unsure } } }
        rule.waitForIdle()
        holdLoads()
        back()
        rule.onNodeWithText(nameA).assertExists()
        rule.onNodeWithText("Help recognize").assertDoesNotExist()
    }

    @Test fun recognizeAnswer_removesTheCardOnPeopleFirstFrame() {
        val unsure = face(Color.Magenta, quality = 0.2f)
        runBlocking { dao.setPerson(listOf(unsure), people[0]) }
        openLibrary()
        seeAll("People & pets")
        waitFor("1 face to check")
        rule.onNodeWithText("Review").performClick()
        waitFor("Yes")
        rule.onNodeWithText("Yes").performClick()
        rule.waitUntil(10_000) { runBlocking { dao.answers().any { it.faceId == unsure } } }
        rule.waitForIdle()
        holdLoads()
        back()
        rule.onNodeWithText(nameA).assertExists()
        rule.onNodeWithText("Help recognize").assertDoesNotExist()
    }

    @Test fun peopleOrder_isOnLibraryFirstFrame() {
        openLibrary()
        seeAll("People & pets")
        waitFor(nameA)
        drag(nameA, nameB)
        rule.waitUntil(10_000) { runBlocking { dao.people().single { it.id == people[0] }.pos!! > dao.people().single { it.id == people[1] }.pos!! } }
        rule.waitForIdle()
        holdLoads()
        back()
        assertTrue("Library keeps the old order", left(nameB) < left(nameA))
    }

    @Test fun albumOrder_isOnLibraryFirstFrame() {
        runBlocking { saveItemOrder(context, "albums", buckets) }
        reorder("Albums", "albums", "DataTestA", "DataTestB", buckets[1])
    }

    @Test fun photoGone_isOnAlbumsFirstFrame_andAnEmptyAlbumCloses() {
        val more = photoIn("DataTestA")
        openLibrary()
        seeAll("Albums")
        waitFor("DataTestA")
        rule.onNodeWithText("DataTestA").performClick()
        waitFor("2 photos")
        delete(more)
        waitFor("1 photos")
        rule.waitForIdle()
        holdLoads()
        back()
        rule.onNode(hasTestTag("albumTile") and hasText("DataTestA") and hasText("1")).assertExists()
        release!!.countDown()

        rule.onNodeWithText("DataTestA").performClick()
        waitFor("1 photos")
        delete(uris[0])
        waitFor("Hold and drag to reorder") // back on Albums by itself
        waitGone("DataTestA")
    }

    @Test fun photoGone_isOnPlacesFirstFrame_andAnEmptyPlaceCloses() {
        val more = photoIn("DataTestA")
        photos += ContentUris.parseId(more)
        runBlocking { for (p in listOf(photos[0], photos[2])) dao.insert(PhotoRow(p, "Pictures/DataTest/$p.jpg", PhotoKind.camera, 1.0, 1.0, 900_001, "Datatown A"), emptyList()) }
        openLibrary()
        waitFor("Datatown A")
        seeAll("Places")
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("placeTile") and hasText("Datatown A") and hasText("2")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Datatown A").performClick()
        waitFor("2 photos")
        delete(more)
        waitFor("1 photo")
        rule.waitForIdle()
        holdLoads()
        back()
        rule.onNode(hasTestTag("placeTile") and hasText("Datatown A") and hasText("1")).assertExists()
        release!!.countDown()

        rule.onNodeWithText("Datatown A").performClick()
        waitFor("1 photo")
        delete(uris[0])
        waitGone("1 photo") // the page closed by itself
        waitGone("Datatown A")
    }

    @Test fun photoGone_isOnCategoriesFirstFrame_andAnEmptyCategoryCloses() {
        val more = photoIn("DataTestA")
        photos += ContentUris.parseId(more)
        runBlocking {
            val beach = Tag.load(context).first { it.id == "beach" }.vector
            for (p in listOf(photos[0], photos[2])) dao.insertVector(PhotoVectorRow(p, Tagger.VERSION, beach))
            saveItemOrder(context, "categories", listOf("beach")) // first in Library's row: these photos hit other tags too
        }
        openLibrary()
        waitFor("Beach")
        seeAll("Categories")
        waitFor("In your photos")
        rule.onNodeWithText("Beach").performClick()
        waitFor("2 photos")
        delete(more)
        waitFor("1 photo")
        rule.waitForIdle()
        holdLoads()
        back()
        rule.onNode(hasText("Beach") and hasText("1")).assertExists()
        release!!.countDown()

        rule.onNodeWithText("Beach").performClick()
        waitFor("1 photo")
        delete(uris[0])
        waitGone("1 photo") // the page closed by itself
        waitGone("Beach")
    }

    @Test fun placeOrder_isOnLibraryFirstFrame() {
        runBlocking {
            listOf("Datatown A", "Datatown B").forEachIndexed { i, town ->
                dao.insert(PhotoRow(photos[i], "Pictures/DataTest/$i.jpg", PhotoKind.camera, 1.0, 1.0, 900_001 + i, town), emptyList())
            }
            saveItemOrder(context, "places", listOf("900001", "900002"))
        }
        reorder("Places", "places", "Datatown A", "Datatown B", "900002")
    }

    @Test fun categoryOrder_isOnLibraryFirstFrame() {
        runBlocking {
            listOf("beach", "food").forEachIndexed { i, tag ->
                dao.insertVector(PhotoVectorRow(photos[i], Tagger.VERSION, Tag.load(context).first { it.id == tag }.vector))
            }
            saveItemOrder(context, "categories", listOf("beach", "food"))
        }
        reorder("Categories", "categories", "Beach", "Food", "food")
    }

    private fun at(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().positionInRoot

    private fun before(first: String, second: String) = at(first).let { a -> at(second).let { b -> a.y < b.y || a.y == b.y && a.x < b.x } }

    /** Opens [section]'s list, drags [first] onto [second] and checks Library's row, then the list, on their first frames back. */
    private fun reorder(section: String, kind: String, first: String, second: String, secondItem: String) {
        openLibrary()
        waitFor(first)
        seeAll(section)
        waitFor(second)
        drag(first, second)
        rule.waitUntil(10_000) { runBlocking { dao.itemOrder(kind)[secondItem] == 0 } }
        rule.waitForIdle()
        holdLoads()
        back()
        assertTrue("Library keeps the old order: $second at ${left(second)}, $first at ${left(first)}", left(second) < left(first))
        seeAll(section)
        rule.waitForIdle()
        assertTrue("$section keeps the old order", before(second, first))
    }
}
