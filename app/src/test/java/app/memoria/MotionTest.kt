package app.memoria

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Animation specs live in Motion.kt only, so every screen runs at the mockup's one speed. */
class MotionTest {
    @Test fun noRawSpecOutsideMotion() {
        val src = File("src/main/java")
        assertTrue("sources not found from ${File("").absolutePath}", src.resolve("app/memoria/ui/common/Motion.kt").exists())
        val raw = Regex("""\b(tween|spring|keyframes|infiniteRepeatable)\s*[<(]|FastOutSlowInEasing|LinearEasing|CubicBezierEasing""")
        val found = src.walk().filter { it.extension == "kt" && it.name != "Motion.kt" }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (!line.startsWith("import") && raw.containsMatchIn(line)) "${f.name}:${i + 1}" else null } }
            .toList()
        assertEquals("a raw animation spec outside Motion.kt: pick a Motion row (mockup Motion)", emptyList<String>(), found)
    }
}
