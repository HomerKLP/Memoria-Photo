package app.memoria

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Colors live in Theme.kt only, so every screen takes light and dark from MaterialTheme.colorScheme. */
class ThemeColorsTest {
    @Test fun noColorOutsideTheme() {
        val src = File("src/main/java")
        assertTrue("sources not found from ${File("").absolutePath}", src.resolve("app/memoria/ui/common/Theme.kt").exists())
        val found = src.walk().filter { it.extension == "kt" && it.name != "Theme.kt" }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if ("Color(0x" in line) "${f.name}:${i + 1}" else null } }
            .toList()
        assertEquals("a color outside Theme.kt: give it a role there", emptyList<String>(), found)
    }
}
