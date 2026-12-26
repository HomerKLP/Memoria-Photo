package app.memoria

import app.memoria.data.LibraryData
import app.memoria.data.LibraryRepository
import app.memoria.data.PeopleData
import app.memoria.data.PeopleRepository
import app.memoria.data.sharedHit
import app.memoria.data.sharedValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Library and Search show one snapshot: the value is reused only for the keys it was built for. A rename or an
 * index save bumps `peopleSaved`, and going back to a tab bumps the reload counter, so both screens build again
 * instead of showing the old copy.
 */
class SharedCacheTest {

    @Test fun aCopyBuiltForAnotherStampIsNotReused() {
        val values = mutableMapOf<String, Any?>("library" to "old")
        val stamps = mutableMapOf<String, List<Any?>>("library" to listOf(1, 0))

        assertSame("old", sharedHit(values, stamps, "library", listOf(1, 0))) // the same keys: shared
        assertNull(sharedHit(values, stamps, "library", listOf(2, 0))) // a person was saved: old copy
        assertNull(sharedHit(values, stamps, "library", listOf(1, 3))) // back to the tab: old copy
        assertNull(sharedHit(values, stamps, "search", listOf(1, 0))) // nothing built yet
    }

    @Test fun theSameStampLoadsOnceAndANewOneLoadsAgain() = runBlocking {
        var loads = 0
        val load = suspend { loads++; "data $loads" }

        assertEquals("data 1", sharedValue("test-shared-once", listOf(1), load))
        assertEquals("data 1", sharedValue("test-shared-once", listOf(1), load))
        assertEquals(1, loads)

        assertEquals("data 2", sharedValue("test-shared-once", listOf(2), load))
        assertEquals(2, loads)
    }

    // Library under a screen and the screen on top both ask on Back or on an index save.
    @Test fun twoScreensAskingAtOnceLoadOnce() = runBlocking {
        var loads = 0
        val load = suspend { loads++; delay(50); "data" }

        val a = async { sharedValue("test-shared-together", listOf(1), load) }
        val b = async { sharedValue("test-shared-together", listOf(1), load) }

        assertEquals("data", a.await())
        assertEquals("data", b.await())
        assertEquals(1, loads)
    }

    // At app start the warm-up may fail (no permission yet); Library must load again, not keep the error.
    @Test fun aFailedLoadIsTriedAgain() = runBlocking {
        assertTrue(runCatching { sharedValue<String>("test-shared-fail", listOf(1)) { error("no permission") } }.isFailure)
        assertEquals("data", sharedValue("test-shared-fail", listOf(1)) { "data" })
    }

    private fun library(videos: Int) = LibraryData(emptyList(), favorites = 0, videos = videos, trash = 0)

    // An index save starts a new Library load while the last one still reads: the old one must not end up on screen.
    @Test fun anOlderLibraryLoadThatEndsLateDoesNotWin() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val old = async { LibraryRepository.load(listOf("late", 1)) { gate.await(); library(1) } }
        yield() // the old one has asked
        LibraryRepository.load(listOf("late", 2)) { library(2) }
        gate.complete(Unit)
        old.await()

        assertEquals(2, LibraryRepository.data.value?.videos)
    }

    @Test fun aLibraryChangeShowsAtOnceAndInTheSameKeysNextLoad() = runBlocking {
        LibraryRepository.load(listOf("change")) { library(1) }

        LibraryRepository.change { it.copy(videos = 5) }

        assertEquals(5, LibraryRepository.data.value?.videos)
        assertEquals(5, LibraryRepository.load(listOf("change")) { library(1) }.videos) // Search and Places ask like this
    }

    // A screen changes Library while an older load still reads: its stale result must not undo the change.
    @Test fun aLoadRunningDuringAChangeDoesNotUndoIt() = runBlocking {
        LibraryRepository.load(listOf("undo", 1)) { library(1) }
        val gate = CompletableDeferred<Unit>()
        val old = async { LibraryRepository.load(listOf("undo", 2)) { gate.await(); library(1) } }
        yield() // the old one has asked
        LibraryRepository.change { it.copy(videos = 5) }
        gate.complete(Unit)
        old.await()

        assertEquals(5, LibraryRepository.data.value?.videos)
    }

    // The first load can be stopped from writing; a screen asking with the same keys must still get data.
    @Test fun aChangeDuringTheFirstLoadDoesNotLeaveLibraryEmpty() = runBlocking {
        LibraryRepository.data.value = null
        val gate = CompletableDeferred<Unit>()
        val first = async { LibraryRepository.load(listOf("first")) { gate.await(); library(1) } }
        yield() // it has asked
        LibraryRepository.change { it.copy(videos = 5) }
        gate.complete(Unit)
        first.await()

        assertEquals(1, LibraryRepository.data.value?.videos)
    }

    private fun people(summary: String) = PeopleData(summary, emptyList(), emptyList())

    // The warm-up at app start may end after the screen's own load
    @Test fun anOlderPeopleLoadThatEndsLateDoesNotWin() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val old = async { PeopleRepository.load { gate.await(); people("old") } }
        yield() // the old one has asked
        PeopleRepository.load { people("new") }
        gate.complete(Unit)
        old.await()

        assertEquals("new", PeopleRepository.data.value?.summary)
    }

    @Test fun aPeopleLoadRunningDuringAChangeDoesNotUndoIt() = runBlocking {
        PeopleRepository.load { people("first") }
        val gate = CompletableDeferred<Unit>()
        val old = async { PeopleRepository.load { gate.await(); people("read before the change") } }
        yield() // the old one has asked
        PeopleRepository.change { it.copy(summary = "changed") }
        gate.complete(Unit)
        old.await()

        assertEquals("changed", PeopleRepository.data.value?.summary)
    }
}
