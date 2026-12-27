package app.memoria

import app.memoria.data.Towns
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Nearest town for a photo's GPS. */
class TownsTest {
    private val towns = Towns.parse(listOf("1\tWest\t0.0\t179.9", "2\tEast\t0.0\t-179.0", "3\tNorth\t60.0\t10.0", "4\tNorthFar\t60.0\t10.3", ""))

    @Test fun picksNearest() {
        assertEquals("North", towns.name[towns.nearest(60.0, 10.1)])
        assertEquals("NorthFar", towns.name[towns.nearest(60.0, 10.2)])
    }

    @Test fun wrapsAroundTheDateLine() {
        assertEquals("East", towns.name[towns.nearest(0.0, -179.5)])
        assertEquals("West", towns.name[towns.nearest(0.0, -179.9)]) // 0.2° away across the line, 0.9° to East
    }

    @Test fun realFile_bigCityTakesTownsAroundIt() {
        val real = Towns.parse(File("src/main/assets/towns.tsv").readLines())
        val brooklyn = real.nearest(40.6501, -73.9496)
        assertEquals("New York City", real.name[brooklyn])
        assertEquals(5128581, real.id[brooklyn])
        assertEquals("Paris", real.name[real.nearest(48.8049, 2.1204)]) // Versailles, 17 km out
        assertEquals("Fontainebleau", real.name[real.nearest(48.4021, 2.7002)]) // 56 km out: stays its own place
    }
}
