package app.memoria

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.memoria.data.Tile
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.photos.viewerTile
import app.memoria.ui.viewer.Viewer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Each opening of the viewer has its own ViewModels, and an activity made again (dark mode, font size) keeps them. */
class ViewerLifetimeTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var open by mutableStateOf(true)

    private fun tiles(vararg ids: Long) = ids.map { Tile(it, Uri.parse("content://media/external/images/media/$it"), 0L, null) }

    private fun show(tiles: List<Tile>) = rule.activityRule.scenario.onActivity {
        it.setContent { MemoriaTheme { if (open) Viewer(tiles.firstOrNull()?.id ?: 0L, tiles, onBack = { open = false }) } }
    }

    @Test fun activityMadeAgain_keepsTheList_andTheNextOpeningStartsFresh() {
        viewerTile = null
        show(tiles(1, 2))
        rule.waitUntil(5_000) { viewerTile == 1L }

        rule.activityRule.scenario.recreate()
        viewerTile = null
        show(emptyList()) // the app has lost its own copy by now
        rule.waitUntil(5_000) { viewerTile == 1L }
        assertTrue(open)

        rule.runOnIdle { open = false }
        rule.waitForIdle()
        show(tiles(3))
        rule.runOnIdle { open = true }
        rule.waitUntil(5_000) { viewerTile == 3L }
        assertEquals(3L, viewerTile)
    }
}
