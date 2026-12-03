package app.memoria

import android.app.Activity
import android.net.Uri
import android.view.Window
import android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The status bar icons the viewer leaves behind when it closes. */
@RunWith(AndroidJUnit4::class)
class ViewerBarsTest {

    @get:Rule val rule = createComposeRule()

    @After fun resetTheme() { ThemeMode.current = ThemeMode.System }

    /** Opens the viewer in [mode], closes it, and returns the status bar's light-icons flag. */
    private fun closeIn(mode: ThemeMode): Int {
        ThemeMode.current = mode
        val tile = Tile(1, Uri.parse("content://media/external/images/media/1"), 0L, null)
        var open by mutableStateOf(true)
        lateinit var window: Window
        rule.setContent {
            window = (LocalView.current.context as Activity).window
            MemoriaTheme { if (open) Viewer(tile.id, listOf(tile), onBack = {}) }
        }
        rule.waitForIdle()
        open = false
        rule.waitForIdle()
        return window.insetsController!!.systemBarsAppearance and APPEARANCE_LIGHT_STATUS_BARS
    }

    // Dark theme: black icons on the black app made the status bar invisible (2026-12-01)
    @Test fun darkTheme_close_leavesLightIcons() {
        assertEquals(0, closeIn(ThemeMode.Dark))
    }

    @Test fun lightTheme_close_leavesDarkIcons() {
        assertEquals(APPEARANCE_LIGHT_STATUS_BARS, closeIn(ThemeMode.Light))
    }
}
