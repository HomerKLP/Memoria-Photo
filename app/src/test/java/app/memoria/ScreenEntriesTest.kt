package app.memoria

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.ui.photos.FavoritesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What an open screen owns: its ViewModel and saved state live until it closes, not longer. */
@RunWith(AndroidJUnit4::class)
class ScreenEntriesTest {
    @get:Rule val rule = createComposeRule()

    class Probe : ViewModel() {
        var cleared = false
        override fun onCleared() { cleared = true }
    }

    @Test fun screenKeepsItsModelAndState_underAnotherScreenAndWithNewArguments_untilItCloses() {
        var stack by mutableStateOf(listOf(OpenScreen(Screen.People())))
        lateinit var model: Probe // of the screen on top
        var saved = 0
        var add = {}
        rule.setContent {
            Screens(stack, onBack = {}) {
                model = ViewModelProvider(LocalViewModelStoreOwner.current!!)[Probe::class.java]
                var n by rememberSaveable { mutableIntStateOf(0) }
                saved = n
                add = { n++ }
            }
        }
        val people = rule.runOnIdle { add(); model }

        rule.runOnIdle { stack = stack.replaceTop(Screen.People(5)) }
        rule.runOnIdle { assertSame(people, model); assertEquals(1, saved) }

        rule.runOnIdle { stack = stack + OpenScreen(Screen.Album(7)) }
        val album = rule.runOnIdle { assertNotSame(people, model); assertEquals(0, saved); assertFalse(people.cleared); model }

        rule.runOnIdle { stack = stack.dropLast(1) }
        rule.runOnIdle { assertSame(people, model); assertEquals(1, saved); assertTrue(album.cleared); assertFalse(people.cleared) }

        rule.runOnIdle { stack = emptyList() }
        rule.runOnIdle { assertTrue(people.cleared) }
        rule.runOnIdle { stack = listOf(OpenScreen(Screen.People())) }
        rule.runOnIdle { assertNotSame(people, model); assertEquals(0, saved) }
    }

    // a screen's owner gives no Application, so a bare viewModel() crashes there and works on the tabs
    @Test fun favorites_opensOverTheTabs() {
        rule.setContent { Screens(listOf(OpenScreen(Screen.Favorites)), onBack = {}) { FavoritesScreen(onBack = {}, onOpen = { _, _ -> }) } }
        rule.onNodeWithText("Favorites").assertExists()
    }

    // the Locked folder empties itself when it is stopped: it must not go blank while it slides out
    @Test fun closingScreen_isNotStopped_untilItHasSlidOut() {
        var stack by mutableStateOf(listOf(OpenScreen(Screen.Locked)))
        var stopped = false
        var sliding = false // the tabs' page is back, under the closing screen
        rule.setContent { Screens(stack, onBack = {}, bottom = { SideEffect { sliding = true } }) { LifecycleStartEffect(Unit) { onStopOrDispose { stopped = true } } } }
        rule.waitForIdle()

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { stack = emptyList(); Snapshot.sendApplyNotifications() }
        rule.mainClock.advanceTimeBy(100)
        assertTrue(sliding)
        assertFalse(stopped)

        rule.mainClock.autoAdvance = true
        rule.runOnIdle { assertTrue(stopped) }
    }
}
