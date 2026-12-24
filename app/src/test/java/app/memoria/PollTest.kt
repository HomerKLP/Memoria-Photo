package app.memoria

import app.memoria.ml.Models
import app.memoria.ui.common.pollWhile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PollTest {

    @Test fun aMissingOrStoppedCardIsReadOnce() = runBlocking {
        for (status in listOf(Models.Status.Missing, Models.Status.Stopped, Models.Status.Ready)) {
            var reads = 0
            val seen = mutableListOf<Models.Status>()
            pollWhile(1L, { it == Models.Status.Downloading }, { reads++; status }) { seen += it }
            assertEquals(1, reads)
            assertEquals(listOf(status), seen)
        }
    }

    @Test fun aDownloadingCardPollsUntilItStops() = runBlocking {
        val states = listOf(Models.Status.Downloading, Models.Status.Downloading, Models.Status.Stopped, Models.Status.Ready)
        var reads = 0
        val seen = mutableListOf<Models.Status>()
        pollWhile(1L, { it == Models.Status.Downloading }, { reads++; states[reads - 1] }) { seen += it }
        assertEquals(states.take(3), seen)
    }

    @Test fun coolingIsReadOnceWhenNoRunIsActive() = runBlocking {
        var running = false
        var reads = 0
        pollWhile(1L, watch = { running }, read = { reads++; true }) {}
        assertEquals(1, reads)
    }

    @Test fun coolingPollsWhileARunIsOnAndStopsWhenItEnds() = runBlocking {
        var running = true
        var reads = 0
        val seen = mutableListOf<Int>()
        pollWhile(1L, watch = { running }, read = { ++reads }) { seen += it; if (reads == 3) running = false }
        assertEquals(listOf(1, 2, 3), seen)
    }
}
