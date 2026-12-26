package app.memoria

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.WorkManager
import app.memoria.data.Db
import app.memoria.data.FaceRow
import app.memoria.data.LibraryData
import app.memoria.data.LibraryRepository
import app.memoria.data.PeopleRepository
import app.memoria.data.Person
import app.memoria.data.PersonRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.mergedParts
import app.memoria.ui.library.LibraryViewModel
import app.memoria.ui.people.PeopleViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** What People's actions leave in the DB and in the data the screen shows. Rename, cover and order: `LibraryDataTest`. */
@RunWith(AndroidJUnit4::class)
class PeopleViewModelTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val dao = Db.get(app).index()
    private val model = PeopleViewModel(app)

    @Before fun people() = runBlocking {
        runCatching { WorkManager.initialize(app, Configuration.Builder().build()) } // LibraryViewModel asks for it; another class may have started it
        // ids 1 and 2 are people, 3 is a pet; each has 6 photos of its own kind of face, enough to stay a person
        for (p in 1..3) {
            for (i in 1..6) {
                val face = p * 10L + i
                val vector = FloatArray(4).also { it[p - 1] = 1f }
                dao.insert(
                    PhotoRow(face, "DCIM/Camera/$face.jpg", PhotoKind.camera),
                    listOf(FaceRow(id = face, photoId = face, box = floatArrayOf(0f, 0f, 100f, 100f), score = 0.9f, landmarks = FloatArray(10), vector = vector, quality = 0.9f, thumb = ByteArray(0), pet = p == 3)),
                )
            }
            dao.insertPerson(PersonRow(p.toLong(), p * 10L + 1, name = listOf("Dana", "Alex", "Murka")[p - 1]))
            dao.setPerson((1..6).map { p * 10L + it }, p.toLong())
        }
        PeopleRepository.data.value = null
        model.load()
        until { shown().size == 3 }
    }

    @After fun clear() = runBlocking(Dispatchers.IO) { Db.get(app).clearAllTables() }

    private fun shown(): List<Person> = PeopleRepository.data.value?.people.orEmpty()
    private fun person(name: String) = shown().single { it.name == name }

    private fun until(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!check()) {
            assertTrue("timed out", System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    @Test fun merge_thenUnmerge_showsTheChangeEachTime() {
        model.merge(person("Dana"), person("Alex"))
        until { shown().size == 2 && model.merges.isNotEmpty() }
        assertEquals(12, person("Dana").photos)
        assertNull(model.error)

        val dana = person("Dana")
        var done = false
        model.unmerge(dana, mergedParts(dana, model.merges).map { it.id }) { done = true }
        assertTrue(model.unmerging)
        until { done }
        model.load() // the screen's part: it loads when the split is saved
        until { shown().size == 3 }
        assertEquals(6, person("Dana").photos)
    }

    @Test fun mergeOfAPersonAndAPet_changesNothing_andSaysWhy() {
        model.mergeAll(listOf(person("Dana"), person("Alex"), person("Murka")))
        until { model.error != null }
        assertEquals(3, runBlocking { dao.people() }.size)
        model.errorShown()
        assertNull(model.error)
    }

    @Test fun hide_thenShow_isSavedAndShown() {
        model.setHidden(listOf(person("Dana"), person("Murka")), true)
        until { shown().count { it.hidden } == 2 }
        assertEquals("1 person", PeopleRepository.data.value?.summary)
        model.setHidden(listOf(person("Dana")), false)
        until { !person("Dana").hidden }
        assertTrue(person("Murka").hidden)
    }

    // Hide closes the person's screen at once, and Back can come right after any tap
    @Test fun aWriteStillLands_whenTheScreenClosesAtOnce() {
        ViewModelStore().run { put("people", model); model.rename(person("Dana"), " Dora "); clear() }
        until { runBlocking { dao.people() }.any { it.name == "Dora" } }
        assertNotNull(runBlocking { dao.people() }.singleOrNull { it.id == 1L })
    }

    // nothing loads here: the People screen's model is gone, so Library can only take the change itself
    @Test fun hideAndRename_showInLibrary_whenTheScreenClosesAtOnce() {
        LibraryRepository.data.value = LibraryData(emptyList(), 0, 0, 0)
        val library = LibraryViewModel(app)
        ViewModelStore().run {
            put("people", model)
            model.setHidden(listOf(person("Dana")), true)
            model.rename(person("Alex"), "Dora")
            clear()
        }
        until { library.state.value?.people?.map { it.name }?.toSet() == setOf("Dora", "Murka") }
    }
}
