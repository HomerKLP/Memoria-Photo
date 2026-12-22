package app.memoria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLogTest {

    @Test fun tailGivesTheLast50Lines_newestLast_timeOnly() {
        AppLog.start(ApplicationProvider.getApplicationContext<Context>())
        repeat(60) { AppLog.i("test line $it") }

        val lines = AppLog.tail().lines()

        assertEquals(50, lines.size)
        assertTrue(lines.last(), lines.last().endsWith("I test line 59"))
        assertTrue(lines.last(), Regex("""\d\d:\d\d:\d\d I test line 59""").matches(lines.last()))
    }
}
