package app.memoria

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.common.MonthSlider
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.monthAt
import app.memoria.ui.common.trackY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The month slider: the tick position and the month under the finger must use the same math. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real drawing, so captureToImage reads pixels
class MonthSliderTest {

    @get:Rule val rule = createComposeRule()

    /** Mid-fade, the date bubble by the first month's knob pokes 4 dp above the rail: the fade must not cut its top. */
    @Test fun fadingBubble_atTheTop_keepsItsTop() {
        var visible by mutableStateOf(false)
        rule.setContent {
            MemoriaTheme { Surface {
                MonthSlider(months = listOf("A", "B", "C"), current = 0, dragging = null, visible = visible, onDragging = {}, label = "28 Dec", onJump = {}, top = 40.dp) {
                    Box(Modifier.fillMaxSize())
                }
            } }
        }
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { visible = true; Snapshot.sendApplyNotifications() }
        rule.mainClock.advanceTimeBy(MotionSpec.moveMs / 2L)

        val text = rule.onNodeWithText("28 Dec").fetchSemanticsNode().boundsInRoot
        val px = rule.onRoot().captureToImage().toPixelMap()
        // 2 dp under the pill's top edge (32 dp tall, centered on its text), where the cut was
        val y = with(rule.density) { (text.center.y - 14.dp.toPx()).toInt() }
        assertNotEquals("pill top drawn", px[5, y], px[text.center.x.toInt(), y])
    }

    @Test fun firstAndLastMonthSitInsideThePadding() {
        assertEquals(10f, trackY(months = 2, index = 0, height = 100.dp, pad = 10.dp).value, 0.01f)
        assertEquals(90f, trackY(months = 2, index = 1, height = 100.dp, pad = 10.dp).value, 0.01f)
    }

    @Test fun oneMonthSitsInTheMiddle() {
        assertEquals(50f, trackY(months = 1, index = 0, height = 100.dp, pad = 10.dp).value, 0.01f)
    }

    @Test fun pressIsRoundedToTheNearestMonth() {
        // track runs 10..90 px, 3 months
        assertEquals(0, monthAt(10f, height = 100, pad = 10f, months = 3))
        assertEquals(0, monthAt(0f, height = 100, pad = 10f, months = 3))   // clamped above the rail
        assertEquals(1, monthAt(50f, height = 100, pad = 10f, months = 3))
        assertEquals(2, monthAt(90f, height = 100, pad = 10f, months = 3))
        assertEquals(2, monthAt(120f, height = 100, pad = 10f, months = 3)) // clamped below the rail
    }

    @Test fun oneMonthAlwaysGivesZero() {
        assertEquals(0, monthAt(0f, height = 100, pad = 10f, months = 1))
        assertEquals(0, monthAt(100f, height = 100, pad = 10f, months = 0))
    }
}
