package app.memoria

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.data.Db
import app.memoria.data.FaceRow
import app.memoria.data.PersonRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.faceWrites
import app.memoria.data.regroup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegroupTest {

    /** Three saved people (or pets) of 6 photos each lose one photo: the first is named, the second hidden. */
    private fun savedAfterEachLosesAPhoto(pet: Boolean) = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), Db::class.java).build()
        val dao = db.index()
        for (p in 0..2) {
            dao.insertPerson(PersonRow(p + 1L, p * 10 + 1L, name = "Test A".takeIf { p == 0 }, hidden = p == 1))
            for (id in p * 10 + 1L..p * 10 + 6L) {
                val face = FaceRow(
                    id = id, photoId = id, box = floatArrayOf(0f, 0f, 50f, 50f), score = 0.9f, landmarks = FloatArray(0),
                    vector = FloatArray(3).also { it[p] = 1f }, quality = 0.9f, thumb = ByteArray(0), personId = p + 1L, pet = pet,
                )
                dao.insert(PhotoRow(id, "DCIM/Camera/$id.jpg", PhotoKind.camera), listOf(face))
            }
        }
        dao.forgetPhotos(listOf(6L, 16L, 26L))
        regroup(db)
        dao.people().map { Triple(it.id, it.name, it.hidden) }.also { db.close() }
    }

    @Test fun aNamedOrHiddenPerson_staysUnderSixPhotos() =
        assertEquals(listOf(Triple(1L, "Test A", false), Triple(2L, null, true)), savedAfterEachLosesAPhoto(pet = false))

    @Test fun aNamedOrHiddenPet_staysUnderSixPhotos() =
        assertEquals(listOf(Triple(1L, "Test A", false), Triple(2L, null, true)), savedAfterEachLosesAPhoto(pet = true))

    @Test fun unmerge_theNamedPartStaysUnderSixPhotos() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), Db::class.java).build()
        val dao = db.index()
        dao.insertPerson(PersonRow(1, 1, name = "Test A"))
        for (id in 1L..12L) {
            val face = FaceRow(
                id = id, photoId = id, box = floatArrayOf(0f, 0f, 50f, 50f), score = 0.9f, landmarks = FloatArray(0),
                vector = FloatArray(2).also { it[if (id <= 4) 0 else 1] = 1f }, quality = 0.9f, thumb = ByteArray(0), personId = 1,
            )
            dao.insert(PhotoRow(id, "DCIM/Camera/$id.jpg", PhotoKind.camera), listOf(face))
        }
        regroup(db, pins = mapOf(1L to 1L))
        assertEquals(listOf(1L to "Test A", 2L to null), dao.people().map { it.id to it.name })
        db.close()
    }

    @Test fun nothingChanged_writesNothing() {
        val w = faceWrites(mapOf(1L to 7L, 2L to 7L), setOf(2L), mapOf(1L to 7L, 2L to 7L), setOf(2L))
        assertTrue(w.moved.isEmpty())
        assertTrue(w.left.isEmpty())
        assertTrue(w.vouched.isEmpty())
        assertTrue(w.unvouched.isEmpty())
    }

    @Test fun aFaceThatJoinsAPerson_isWrittenOnlyForItsNewPerson() {
        val w = faceWrites(mapOf(1L to 7L, 2L to null), emptySet(), mapOf(1L to 7L, 2L to 7L), emptySet())
        assertEquals(mapOf(7L to listOf(2L)), w.moved)
        assertTrue(w.left.isEmpty())
    }

    @Test fun aFaceThatLeavesEveryPerson_isUnlinked() {
        val w = faceWrites(mapOf(1L to 7L, 2L to 7L), emptySet(), mapOf(1L to 7L), emptySet())
        assertEquals(listOf(2L), w.left)
        assertTrue(w.moved.isEmpty())
    }

    /** The one the old clear-every-row step also did: a stale flag must go back to 0, or the face shows as sure forever. */
    @Test fun aStaleNearSure_isCleared_andANewOneIsSet() {
        val w = faceWrites(mapOf(1L to 7L, 2L to 7L), setOf(2L), mapOf(1L to 7L, 2L to 7L), setOf(1L))
        assertEquals(listOf(1L), w.vouched)
        assertEquals(listOf(2L), w.unvouched)
        assertTrue(w.moved.isEmpty())
    }

    /** A face that was loose and is still loose is not written, even though it has no person. */
    @Test fun aLooseFaceThatStaysLoose_isNotWritten() {
        val w = faceWrites(mapOf(3L to null), emptySet(), emptyMap(), emptySet())
        assertTrue(w.moved.isEmpty())
        assertTrue(w.left.isEmpty())
    }
}
