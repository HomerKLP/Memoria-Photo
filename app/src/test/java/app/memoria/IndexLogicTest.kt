package app.memoria

import app.memoria.data.IndexSpeed
import app.memoria.data.MediaPhoto
import app.memoria.data.PersonRow
import app.memoria.data.carry
import app.memoria.data.etaMillis
import app.memoria.data.formatEta
import app.memoria.data.indexPlan
import app.memoria.data.modelStamp
import app.memoria.data.modelsUsable
import app.memoria.ml.Models
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndexLogicTest {

    @Test fun aModelThatWontLoad_countsNoWorkUntilItsFileChanges() {
        val dir = java.nio.file.Files.createTempDirectory("models").toFile()
        val file = File(dir, "tagger.tflite").apply { java.io.RandomAccessFile(this, "rw").use { it.setLength(184_129_376L) } }
        val broken = setOf(modelStamp(listOf(file)))
        assertFalse(modelsUsable(listOf(file), broken))
        assertTrue(modelsUsable(listOf(file), emptySet()))
        assertFalse("a short file counts as missing", modelsUsable(listOf(File(dir, "recognizer.tflite").apply { writeText("x") }), emptySet()))
        assertFalse(Models.present(File(dir, "recognizer.tflite").apply { writeText("x") }))
        assertTrue(Models.present(file))
        file.setLastModified(file.lastModified() - 60_000) // a new download
        assertTrue(modelsUsable(listOf(file), broken))
        assertFalse(modelsUsable(listOf(File(file.path + ".gone")), emptySet()))
    }

    @Test fun etaIsNullBeforeOnePhotoIsDone() {
        assertNull(etaMillis(started = 0L, done = 0, total = 100))
        assertNull(etaMillis(started = 1L, done = 0, total = 100))
    }

    @Test fun etaIsNullWhenEverythingIsDone() {
        assertNull(etaMillis(started = 1L, done = 100, total = 100))
        assertNull(etaMillis(started = 1L, done = 120, total = 100))
    }

    @Test fun etaScalesElapsedTimeByPhotosLeft() {
        IndexSpeed.clear()
        val started = System.currentTimeMillis() - 10_000
        // 10s for 5 photos -> 2s each -> 5 left -> ~10s
        val eta = etaMillis(started, done = 5, total = 10)!!
        assertTrue("eta was $eta", eta in 9_000..11_000)
    }

    @Test fun theTimeLeftFollowsTheRecentSpeedNotTheWholeRun() {
        IndexSpeed.clear()
        IndexSpeed.add(10, 0)
        IndexSpeed.add(20, 60_000) // 10 photos in 60 s: 6 s each
        assertEquals(6_000.0, IndexSpeed.msPerPhoto()!!, 0.1)
        IndexSpeed.add(70, 120_000) // then 50 photos in the next 60 s
        assertEquals(2_000.0, IndexSpeed.msPerPhoto()!!, 0.1) // the window now reads 60 photos in 120 s
    }

    @Test fun aLockedPhoneIsNotCountedAsSlowWork() {
        IndexSpeed.clear()
        IndexSpeed.add(10, 0)
        IndexSpeed.add(20, 60_000)
        IndexSpeed.add(21, 1_260_000) // the phone sat locked for 20 min
        assertNull(IndexSpeed.msPerPhoto()) // too few samples to say
        IndexSpeed.add(31, 1_320_000)
        assertEquals(6_000.0, IndexSpeed.msPerPhoto()!!, 0.1)
    }

    @Test fun carryKeepsTheIdOfThePersonTheGroupMostlyHolds() {
        val old = listOf(PersonRow(7, mainFaceId = 1), PersonRow(9, mainFaceId = 5))
        val oldFaces = mapOf(7L to setOf(1L, 2L, 3L, 4L), 9L to setOf(5L, 6L))
        val taken = mutableSetOf<Long>()
        assertEquals(7L, carry(listOf(1, 2, 3, 10), old, oldFaces, taken)?.id) // 3 of 4 faces, new face 10 joined
        assertNull(carry(listOf(1, 2), old, oldFaces, taken))                   // 7 is taken by the first group
        assertNull(carry(listOf(1, 20), old, oldFaces, mutableSetOf()))         // 1 of 4 faces is not enough
    }

    @Test fun carryPrefersANamedPersonWhenTwoPeopleJoin() {
        val old = listOf(PersonRow(7, mainFaceId = 1), PersonRow(9, mainFaceId = 5, name = "A"))
        val oldFaces = mapOf(7L to setOf(1L, 2L, 3L, 4L), 9L to setOf(5L, 6L))
        assertEquals(9L, carry(listOf(1, 2, 3, 4, 5, 6), old, oldFaces, mutableSetOf())?.id)
    }

    @Test fun carryPinKeepsTheNameWithThePinnedFaceAfterUnmerge() {
        // Dana (7) held faces 1..6, an Unmerge splits 3..6 off: without the pin that bigger part would take her name
        val old = listOf(PersonRow(7, mainFaceId = 5, name = "Dana"))
        val oldFaces = mapOf(7L to setOf(1L, 2L, 3L, 4L, 5L, 6L))
        assertEquals(7L, carry(listOf(3, 4, 5, 6), old, oldFaces, mutableSetOf())?.id)
        val taken = mutableSetOf<Long>()
        assertNull(carry(listOf(3, 4, 5, 6), old, oldFaces, taken, mapOf(7L to 1L)))
        assertEquals(7L, carry(listOf(1, 2), old, oldFaces, taken, mapOf(7L to 1L))?.id)
    }

    @Test fun indexPlanSplitsNewGoneAndCatchUp() {
        fun photo(id: Long) = MediaPhoto(id, "DCIM/Camera/$id.jpg", "image/jpeg", 4000, 3000)
        val phone = listOf(photo(1), photo(2), photo(3), photo(4))
        // 1: fully done, 2: no vector, 3: old boxes, 4: new; 5 and 6 left the phone (6 kept only its vector after a Rescan)
        val plan = indexPlan(phone, done = setOf(1, 2, 3, 5), tagged = setOf(1, 3, 5, 6), boxed = setOf(1, 2, 5), tagging = true, boxing = true)
        assertEquals(setOf(5L, 6L), plan.gone)
        assertEquals(listOf(4L), plan.todo.map { it.id })
        assertEquals(listOf(2L, 3L), plan.catchUp.map { it.id })
        // models not on the phone: nothing to catch up, deleted photos still go
        val bare = indexPlan(phone, done = setOf(1, 2, 3, 5), tagged = setOf(1, 3, 5, 6), boxed = setOf(1, 2, 5), tagging = false, boxing = false)
        assertEquals(setOf(5L, 6L), bare.gone)
        assertEquals(emptyList<Long>(), bare.catchUp.map { it.id })
    }

    @Test fun indexPlanKeepsVideosOutOfTheCatchUp() {
        fun photo(id: Long) = MediaPhoto(id, "DCIM/Camera/$id.jpg", "image/jpeg", 4000, 3000)
        fun video(id: Long) = MediaPhoto(id, "DCIM/Camera/$id.mp4", "video/mp4", 1920, 1080, video = true)
        // a video has no vector: without the video flag it would be caught up on every run
        val phone = listOf(photo(1), video(2), video(3))
        val plan = indexPlan(phone, done = setOf(1, 2), tagged = setOf(1), boxed = setOf(1), tagging = true, boxing = true)
        assertEquals(emptyList<Long>(), plan.catchUp.map { it.id })
        assertEquals(listOf(3L), plan.todo.map { it.id })
        assertEquals(emptySet<Long>(), plan.gone)
    }

    @Test fun formatEta() {
        assertEquals("1s left", formatEta(0L))       // never "0s left"
        assertEquals("3s left", formatEta(3_000L))
        assertEquals("59s left", formatEta(59_000L))
        assertEquals("1m left", formatEta(60_000L))
        assertEquals("59m left", formatEta(3_599_000L))
        assertEquals("1h 0m left", formatEta(3_600_000L))
        assertEquals("1h 30m left", formatEta(5_400_000L))
    }
}
