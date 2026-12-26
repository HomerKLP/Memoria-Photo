package app.memoria.ui.common

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.memoria.AppLog
import app.memoria.R
import kotlinx.coroutines.launch

// Honey palette from the mockup's tokens (docs/design.html :root), light and dark. The only file with
// colors: screens take MaterialTheme.colorScheme, so a new screen gets both themes with no test of its own.
// surfaceBright is the mockup's --raised (menus, the floating pills); onPrimary its --on-accent.
private val fg = Color(0xFF2B2118)
private val bg = Color(0xFFFBF6EC)
private val surface = Color(0xFFF3EADA)
private val soft = Color(0xFFF3DCB2)
private val muted = Color(0xFF6F604F)

private val lightColors = lightColorScheme(
    primary = Color(0xFF8E5008),
    onPrimary = Color.White,
    primaryContainer = soft,
    onPrimaryContainer = fg,
    secondary = fg,
    onSecondary = Color.White,
    secondaryContainer = soft,
    onSecondaryContainer = fg,
    background = bg,
    onBackground = fg,
    surface = bg,
    onSurface = fg,
    surfaceVariant = surface,
    onSurfaceVariant = muted,
    surfaceContainerLow = surface,
    surfaceContainer = surface,
    surfaceContainerHigh = surface,
    surfaceContainerHighest = surface,
    surfaceBright = surface,
    outline = muted,
    outlineVariant = Color(0xFFE4D6BF),
    error = Color(0xFFB3261E),
)

// Dark is a soft warm brown (was #000 for OLED): warm dark cards, a lighter honey
private val darkBg = Color(0xFF1A1510)
private val darkFg = Color(0xFFF4ECE1)
private val darkSurface = Color(0xFF2E2721) // the same as `raised`: cards, fields and menus match
private val darkSoft = Color(0xFF4A3417)
private val darkMuted = Color(0xFFA89A8A)
private val raised = Color(0xFF2E2721)

private val darkColors = darkColorScheme(
    primary = Color(0xFFE9A84E),
    onPrimary = Color(0xFF2B1A05),
    primaryContainer = darkSoft,
    onPrimaryContainer = darkFg,
    secondary = darkFg,
    onSecondary = Color.Black,
    secondaryContainer = darkSoft,
    onSecondaryContainer = darkFg,
    background = darkBg,
    onBackground = darkFg,
    surface = darkBg,
    onSurface = darkFg,
    surfaceVariant = darkSurface,
    onSurfaceVariant = darkMuted,
    surfaceContainerLow = darkSurface,
    surfaceContainer = darkSurface,
    surfaceContainerHigh = raised, // dialogs
    surfaceContainerHighest = darkSurface,
    surfaceBright = raised,
    outline = darkMuted,
    outlineVariant = Color(0xFF3D332A),
    error = Color(0xFFF2B8B5),
)

/** What a Theme switch pick calls: the root's circle reveal in the app, a plain switch without one (tests). */
val LocalThemePick = staticCompositionLocalOf<(ThemeMode) -> Unit> { { ThemeMode.current = it } }

/**
 * Settings > Theme's circle reveal (mockup `#theme`). The root keeps its last frame in a layer. A pick takes it as a
 * picture, swaps the colors under it (one redraw), then cuts a circle out of the picture. The circle grows from the
 * tap until it covers the screen; only this draw runs per frame, the screens are not redrawn.
 */
@Composable
fun ThemeReveal(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val phoneDark = isSystemInDarkTheme()
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val tap = remember { arrayOf(Offset.Zero) } // the last finger down: the tapped button
    val grow = remember { Animatable(0f) }
    val pick: (ThemeMode) -> Unit = remember(phoneDark) {
        { mode ->
            when {
                busy -> {} // a reveal is running: taps wait, so every circle plays to the end
                // same colors (System on a phone already in that mode): no circle
                mode.dark(phoneDark) == ThemeMode.current.dark(phoneDark) -> ThemeMode.set(context, mode)
                else -> {
                    busy = true
                    scope.launch {
                        try {
                            old = layer.toImageBitmap()
                            grow.snapTo(0f)
                            ThemeMode.set(context, mode)
                            // the redraw in the new colors is one slow frame: grow the circle after it, or it jumps ahead
                            withFrameNanos {}
                            withFrameNanos {}
                            grow.animateTo(1f, MotionSpec.reveal())
                        } finally {
                            old = null
                            busy = false
                        }
                    }
                }
            }
        }
    }
    CompositionLocalProvider(LocalThemePick provides pick) {
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { awaitEachGesture { tap[0] = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position } }
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                    old?.let { picture ->
                        val at = tap[0]
                        val far = listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height)).maxOf { (it - at).getDistance() }
                        clipPath(Path().apply { addOval(Rect(at, grow.value * far)) }, ClipOp.Difference) { drawImage(picture) }
                    }
                },
        ) { content() }
    }
}

// The viewer and player keep their own dark colors in both themes
internal val onViewer = Color(0xFFF4ECE1)
internal val viewerBg = Color(0xFF120E0A)
internal val viewerFavorite = Color(0xFFE9A23B)
// the one brown shadow: floating pills, the month knob and menus (mockup rgba(70, 45, 20, .45))
internal val pillShadow = Color(0x73462D14)

/** Settings > Theme. Kept in the app, Android is not told: a pick only swaps the colors, no config change. */
enum class ThemeMode(val label: String, val icon: Int) {
    System("System", R.drawable.ic_phone),
    Light("Light", R.drawable.ic_sun),
    Dark("Dark", R.drawable.ic_moon);

    /** Black or not, for this pick. [phoneDark]: the phone's own dark mode, which System follows. */
    fun dark(phoneDark: Boolean) = when (this) { System -> phoneDark; Light -> false; Dark -> true }

    companion object {
        var current by mutableStateOf(System) // read at app start ([load]), changed by Settings
        private fun prefs(context: Context) = context.getSharedPreferences("theme", Context.MODE_PRIVATE)
        fun load(context: Context) { current = prefs(context).getString("mode", null)?.let { n -> entries.find { it.name == n } } ?: System }
        fun set(context: Context, mode: ThemeMode) {
            current = mode
            prefs(context).edit().putString("mode", mode.name).apply()
            AppLog.i("theme: ${mode.name.lowercase()}")
        }
    }
}

// The mockup's one font, Onest, bundled because some OEMs swap the system font. Screens pick a style below, never a fontFamily.
private val onest = FontFamily(Font(R.font.onest_regular), Font(R.font.onest_medium, FontWeight.Medium), Font(R.font.onest_bold, FontWeight.Bold))

// JetBrains Mono, subset to Latin and Cyrillic, no ligatures: OnePlus maps the system monospace to a proportional font.
private val jetBrainsMono = FontFamily(Font(R.font.jetbrains_mono))

/** Dev tools' aligned text (logs, numbers): JetBrains Mono at [Typography.labelSmall]'s size (the mockup's `.log`). */
val Typography.mono: TextStyle get() = labelSmall.copy(fontFamily = jetBrainsMono, fontWeight = FontWeight.Normal)

// The mockup's type scale, the only text sizes in the app (ThemeTypeTest). Screens pick a role and may add a fontWeight.
// Body lines are 1.4x the size like the mockup's `font: 14px/1.4`, titles 1.2x. letterSpacing 0: the mockup has none.
private val type = Typography().run {
    fun TextStyle.at(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        copy(fontFamily = onest, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp, fontWeight = weight)
    copy(
        displayLarge = displayLarge.copy(fontFamily = onest, letterSpacing = 0.sp),
        displayMedium = displayMedium.copy(fontFamily = onest, letterSpacing = 0.sp),
        displaySmall = displaySmall.copy(fontFamily = onest, letterSpacing = 0.sp),
        headlineLarge = headlineLarge.copy(fontFamily = onest, letterSpacing = 0.sp, fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.at(28, 32, FontWeight.Bold), // Help recognize's question
        headlineSmall = headlineSmall.at(22, 28, FontWeight.Bold), // the tabs' titles, dialog titles
        titleLarge = titleLarge.at(20, 24, FontWeight.Bold), // screen, sheet and empty-screen titles, month headings
        titleMedium = titleMedium.at(18, 22, FontWeight.Bold), // section headings
        titleSmall = titleSmall.at(14, 20, FontWeight.Medium), // the timeline's day headers
        bodyLarge = bodyLarge.at(16, 22), // the default for a Text with no style: menus, fields, big buttons
        bodyMedium = bodyMedium.at(14, 20), // body text and row titles
        labelLarge = labelLarge.at(14, 20, FontWeight.Medium), // Material's buttons
        labelMedium = labelMedium.at(13, 18), // notes, names, links, chips
        bodySmall = bodySmall.at(12, 17), // the grey second line
        labelSmall = labelSmall.at(11, 15, FontWeight.Medium), // labels on photos
    )
}

@Composable
fun MemoriaTheme(content: @Composable () -> Unit) =
    MaterialTheme(if (ThemeMode.current.dark(isSystemInDarkTheme())) darkColors else lightColors, typography = type, content = content)
