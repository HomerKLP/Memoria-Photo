package app.memoria

import android.app.Activity
import android.net.Uri
import android.view.Window
import android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.data.Tile
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.common.ThemeMode
import app.memoria.ui.viewer.Viewer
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

    // The sheet and the bottom bar follow `up`: a bounce under 0 and back made them flip twice (2026-12-13)
    @Test fun details_flickDownClose_sheetLeavesOnce() {
        val tile = Tile(1, Uri.parse("content://media/external/images/media/1"), 0L, null)
        rule.setContent { MemoriaTheme { Viewer(tile.id, listOf(tile), onBack = {}) } }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Details").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("detailsSheet").performTouchInput { swipeDown(startY = top + 10f, endY = top + height * 0.3f, durationMillis = 40) }
        val shown = (0 until 90).map {
            rule.mainClock.advanceTimeByFrame()
            rule.onAllNodesWithTag("detailsSheet").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("sheet shown per frame: $shown", 1, shown.zipWithNext().count { (a, b) -> a != b })
    }
}
