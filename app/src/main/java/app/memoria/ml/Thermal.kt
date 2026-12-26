package app.memoria.ml

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import java.util.Locale

/**
 * Heat signal for the adaptive scan. The system's thermal headroom decides (each phone maps it with its own
 * thresholds: Android 15+ gives them, older ones use Google's 0.85 / 0.95). Battery temperature is the backstop
 * when headroom is not supported. Asked at most every 10 s (the system wants about 1 s at the fastest), so the scan
 * loop pays a clock compare.
 */
object Thermal {
    enum class Step { Cool, Warm, Hot }

    private const val FRESH_MS = 10_000L
    // Google's Thermal API heuristics for phones that do not give their own thresholds
    private const val FALLBACK_LIGHT = 0.85f
    private const val FALLBACK_MODERATE = 0.95f
    // Battery temperature, tenths of a degree: the backstop when headroom is not supported, and a hard stop on any phone
    private const val WARM_BATTERY = 380
    private const val HOT_BATTERY = 410
    private const val MAX_BATTERY = 420

    private var status = PowerManager.THERMAL_STATUS_NONE
    private var headroom = Float.NaN
    private var light = FALLBACK_LIGHT
    private var moderate = FALLBACK_MODERATE
    private var battery = Int.MIN_VALUE
    private var at = 0L

    /** One reading: headroom decides when present, the battery backstop still wins, the system status adds a trigger. */
    fun stepOf(status: Int, headroom: Float, light: Float, moderate: Float, batteryTenths: Int): Step {
        val supported = !headroom.isNaN()
        val hot = if (supported) headroom >= moderate else batteryTenths >= HOT_BATTERY
        val warm = if (supported) headroom >= light else batteryTenths >= WARM_BATTERY
        return when {
            status >= PowerManager.THERMAL_STATUS_MODERATE || batteryTenths >= MAX_BATTERY || hot -> Step.Hot
            status >= PowerManager.THERMAL_STATUS_LIGHT || warm -> Step.Warm
            else -> Step.Cool
        }
    }

    fun step(context: Context): Step {
        refresh(context)
        return stepOf(status, headroom, light, moderate, battery)
    }

    /** For the run log: the level as Android names it, the headroom and the battery temperature. */
    fun describe(context: Context): String =
        "heat ${levelName(status)}, headroom ${headroomText()}, battery ${battery / 10f}°C"

    /** Live numbers for Dev tools: battery temperature, the system level and its headroom against the light line. */
    fun readout(context: Context): String {
        refresh(context)
        val power = context.getSystemService(PowerManager::class.java)
        return "Battery ${batteryTenths(context) / 10f} °C · status ${levelName(power.currentThermalStatus)}" +
            " · headroom ${headroomText()} / light ${String.format(Locale.US, "%.2f", light)}"
    }

    private fun refresh(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - at <= FRESH_MS) return
        at = now
        val power = context.getSystemService(PowerManager::class.java)
        status = power.currentThermalStatus
        headroom = power.getThermalHeadroom(0)
        threshold(power)?.let { (l, m) -> light = l; moderate = m }
        battery = batteryTenths(context)
    }

    /** Android 15+: the phone's own headroom lines for LIGHT and MODERATE; null: Google's numbers. The call throws when the phone has the feature off. */
    private fun threshold(power: PowerManager): Pair<Float, Float>? {
        if (Build.VERSION.SDK_INT < 35) return null
        val t = try { power.thermalHeadroomThresholds } catch (_: RuntimeException) { return null }
        val l = t[PowerManager.THERMAL_STATUS_LIGHT]
        val m = t[PowerManager.THERMAL_STATUS_MODERATE]
        return if (l != null && m != null && l > 0f && m > l) l to m else null
    }

    private fun headroomText() = if (headroom.isNaN()) "-" else String.format(Locale.US, "%.2f", headroom)

    private fun levelName(status: Int) = listOf("none", "light", "moderate", "severe", "critical").getOrElse(status) { "unknown" }

    private fun batteryTenths(context: Context): Int =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
}
