package app.memoria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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

    @Test fun aCrashGoesToTheFileWithItsStack_thenToAndroid() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        var passedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e } // stands for Android's own
        try {
            AppLog.start(context)
            val crash = IllegalStateException("boom")

            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), crash)

            val log = File(context.getExternalFilesDir(null), "memoria.log").readText()
            assertTrue(log, " E crash on " in log && "IllegalStateException: boom" in log && "at app.memoria.AppLogTest" in log)
            assertSame(crash, passedOn)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }
}
