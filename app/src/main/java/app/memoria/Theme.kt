package app.memoria

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Honey palette from the mockup, light only.
private val fg = Color(0xFF2B2118)
private val bg = Color(0xFFFBF6EC)
private val surface = Color(0xFFF3EADA)
private val soft = Color(0xFFF3DCB2)
private val muted = Color(0xFF6F604F)

private val colors = lightColorScheme(
    primary = Color(0xFF9A5A0A),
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
    outline = muted,
    outlineVariant = Color(0xFFE4D6BF),
    error = Color(0xFFB3261E),
)

// The mockup's one font, Onest, bundled because some OEMs swap the system font. Screens pick a style below, never a fontFamily.
private val onest = FontFamily(Font(R.font.onest_regular), Font(R.font.onest_medium, FontWeight.Medium), Font(R.font.onest_bold, FontWeight.Bold))

// letterSpacing 0: the mockup has none, Material's 0.1-0.5 sp spread the text out
private val type = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = onest, letterSpacing = 0.sp),
        displayMedium = displayMedium.copy(fontFamily = onest, letterSpacing = 0.sp),
        displaySmall = displaySmall.copy(fontFamily = onest, letterSpacing = 0.sp),
        headlineLarge = headlineLarge.copy(fontFamily = onest, letterSpacing = 0.sp, fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontFamily = onest, letterSpacing = 0.sp, fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontFamily = onest, letterSpacing = 0.sp, fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontFamily = onest, letterSpacing = 0.sp, fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontFamily = onest, letterSpacing = 0.sp, fontWeight = FontWeight.Bold),
        titleSmall = titleSmall.copy(fontFamily = onest, letterSpacing = 0.sp), // the timeline's day headers, body text in the mockup
        bodyLarge = bodyLarge.copy(fontFamily = onest, letterSpacing = 0.sp), // also the default for a Text with no style
        bodyMedium = bodyMedium.copy(fontFamily = onest, letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(fontFamily = onest, letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontFamily = onest, letterSpacing = 0.sp),
        labelMedium = labelMedium.copy(fontFamily = onest, letterSpacing = 0.sp),
        labelSmall = labelSmall.copy(fontFamily = onest, letterSpacing = 0.sp),
    )
}

@Composable
fun MemoriaTheme(content: @Composable () -> Unit) = MaterialTheme(colors, typography = type, content = content)
