package app.memoria

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Db
import app.memoria.data.FaceRow
import app.memoria.data.PeopleRepository
import app.memoria.data.PersonRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.ui.people.RecognizeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Help recognize: which face is asked next, and what each answer leaves in the DB and in the people the other screens show. */
@RunWith(AndroidJUnit4::class)
class RecognizeViewModelTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val dao = Db.get(app).index()

    // Dana: 11 is sure, 12 and 13 look alike, 14 does not. Alex: 21 is sure, 22 is not.
    @Before fun people() = runBlocking {
        face(11, 0.9f, 0); face(12, 0.35f, 1); face(13, 0.34f, 1); face(14, 0.32f, 2)
        face(21, 0.9f, 3); face(22, 0.2f, 3)
        dao.insertPerson(PersonRow(1, 11, name = "Dana"))
        dao.setPerson(listOf(11, 12, 13, 14), 1)
        dao.insertPerson(PersonRow(2, 21, name = "Alex"))
        dao.setPerson(listOf(21, 22), 2)
        PeopleRepository.data.value = null
        PeopleRepository.load(app)
        assertEquals(setOf(12L, 13L, 14L, 22L), unsure())
    }

    @After fun clear() = runBlocking(Dispatchers.IO) { Db.get(app).clearAllTables() }

    private suspend fun face(id: Long, quality: Float, like: Int) = dao.insert(
        PhotoRow(id, "DCIM/Camera/$id.jpg", PhotoKind.camera),
        listOf(FaceRow(id = id, photoId = id, box = FloatArray(4), score = 0.9f, landmarks = FloatArray(10), vector = FloatArray(4).also { it[like] = 1f }, quality = quality, thumb = ByteArray(0))),
    )

    private fun open(personId: Long? = null) = RecognizeViewModel(app, personId).also { m -> until { m.total != null } }
    private fun unsure() = PeopleRepository.data.value!!.unsure.map { it.id }.toSet()
    private fun personOf(face: Long) = runBlocking { dao.taggedFaces() }.singleOrNull { it.id == face }?.personId
    private val RecognizeViewModel.asked get() = current?.first?.id

    private fun until(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!check()) {
            assertTrue("timed out", System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    @Test fun yes_settlesTheLookAlikes_andAsksTheNextOther() {
        val m = open()
        assertEquals(4, m.total)
        assertEquals(12L, m.asked)
        m.current!!.let { (face, person) -> m.yes(face, person) }
        assertEquals(14L, m.asked)
        until { unsure() == setOf(14L, 22L) }
        assertEquals(listOf(12L), runBlocking { dao.answers() }.filter { it.yes }.map { it.faceId })
        assertTrue(runBlocking { dao.taggedFaces() }.single { it.id == 13L }.nearSure)
    }

    @Test fun aFastDoubleTap_answersOneFace() {
        val m = open()
        val (face, person) = m.current!!
        m.no(face, person); m.no(face, person)
        assertEquals(13L, m.asked)
        val next = m.current!!.first
        m.skip(next); m.skip(next)
        assertEquals(14L, m.asked)
        assertEquals(1, m.skipped)
        until { unsure() == setOf(13L, 14L, 22L) }
        assertNull(personOf(12))
    }

    @Test fun aNewPerson_canTakeTheNextFace() {
        val m = open()
        m.current!!.let { (face, person) -> m.newPerson(face, person, "Kim") }
        until { m.people.any { it.name == "Kim" } }
        val kim = m.people.single { it.name == "Kim" }
        m.current!!.let { (face, person) -> m.move(face, person, kim) }
        until { unsure() == setOf(14L, 22L) }
        assertEquals(listOf(kim.id, kim.id), listOf(personOf(12), personOf(13)))
    }

    // Back can come right after an answer; the other screens' data must have it too, with nothing loading here
    @Test fun onePersonsFaces_andTheLastAnswerLands_whenTheScreenClosesAtOnce() {
        val m = open(2)
        assertEquals(1, m.total)
        ViewModelStore().run { put("recognize", m); m.notFace(m.current!!.first); clear() }
        assertNull(m.current)
        until { unsure() == setOf(12L, 13L, 14L) }
        assertNull(personOf(22))
    }
}
