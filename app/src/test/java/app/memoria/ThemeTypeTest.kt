package app.memoria

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text sizes live in Theme.kt only: screens pick a typography role, so the app keeps the mockup's one type scale. */
class ThemeTypeTest {
    @Test fun noTextSizeOutsideTheme() {
        val src = File("src/main/java")
        assertTrue("sources not found from ${File("").absolutePath}", src.resolve("app/memoria/ui/common/Theme.kt").exists())
        val sp = Regex("""\.sp\b""")
        val found = src.walk().filter { it.extension == "kt" && it.name != "Theme.kt" }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (!line.startsWith("import") && sp.containsMatchIn(line)) "${f.name}:${i + 1}" else null } }
            .toList()
        assertEquals("a text size outside Theme.kt: pick a MaterialTheme.typography role (the scale is in Theme.kt)", emptyList<String>(), found)
    }
}
