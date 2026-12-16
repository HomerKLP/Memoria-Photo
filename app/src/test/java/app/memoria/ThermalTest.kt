package app.memoria

import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The heat steps: headroom against the phone's own lines decides, the battery and the status back it up. */
@RunWith(AndroidJUnit4::class)
class ThermalTest {
    private val light = 0.67f
    private val moderate = 0.83f
    private val none = PowerManager.THERMAL_STATUS_NONE

    @Test fun headroomDecidesWithThePhonesThresholds() {
        assertEquals(Thermal.Step.Cool, Thermal.stepOf(none, 0.3f, light, moderate, 300))
        assertEquals(Thermal.Step.Warm, Thermal.stepOf(none, 0.67f, light, moderate, 300))
        assertEquals(Thermal.Step.Hot, Thermal.stepOf(none, 0.83f, light, moderate, 300))
    }

    @Test fun withoutHeadroomTheBatteryIsTheBackstop() {
        assertEquals(Thermal.Step.Cool, Thermal.stepOf(none, Float.NaN, light, moderate, 370))
        assertEquals(Thermal.Step.Warm, Thermal.stepOf(none, Float.NaN, light, moderate, 380))
        assertEquals(Thermal.Step.Hot, Thermal.stepOf(none, Float.NaN, light, moderate, 410))
    }

    @Test fun theSystemStatusAddsATrigger() {
        assertEquals(Thermal.Step.Warm, Thermal.stepOf(PowerManager.THERMAL_STATUS_LIGHT, 0.1f, light, moderate, 300))
        assertEquals(Thermal.Step.Hot, Thermal.stepOf(PowerManager.THERMAL_STATUS_MODERATE, 0.1f, light, moderate, 300))
    }

    @Test fun aVeryHotBatteryStopsEvenWithLowHeadroom() {
        assertEquals(Thermal.Step.Hot, Thermal.stepOf(none, 0.1f, light, moderate, 420))
    }

    /** A phone whose thermal service throws (or has no headroom) must read as Cool, never crash the index run. */
    @Test fun aThermalServiceThatThrowsReadsAsCool() {
        assertEquals(Thermal.Step.Cool, Thermal.step(ApplicationProvider.getApplicationContext()))
    }
}
