package app.memoria.ui.places

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import app.memoria.AppLog
import app.memoria.R
import app.memoria.data.Place
import app.memoria.ui.common.ThemeMode
import app.memoria.ui.common.Thumb

/** The scenes of `assets/scenes.tsv`, each built on its first look and kept. Main thread only. */
private object Scenes {
    private var tags: Map<Int, String>? = null
    private val built = HashMap<Pair<Int, Boolean>, Scene>()

    /** Null: the town has no scene. */
    fun get(context: Context, id: Int, night: Boolean): Scene? {
        val all = tags ?: context.assets.open("scenes.tsv").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && it[0] != '#' }.map { it.split("\t") }.associate { it[0].toInt() to it[2] }
        }.also { tags = it }
        val line = all[id] ?: return null
        return built.getOrPut(id to night) {
            val start = System.nanoTime()
            Scene(id, line, night, ResourcesCompat.getFont(context, R.font.onest_bold)!!).also { AppLog.i("scene built in ${(System.nanoTime() - start) / 1000} us") }
        }
    }
}

/** The town's drawing for the theme now, null if it has none. */
@Composable
fun rememberScene(id: Int): Scene? {
    val context = LocalContext.current
    val night = ThemeMode.current.dark(isSystemInDarkTheme())
    return remember(id, night) { Scenes.get(context, id, night) }
}

/** A town in Places (mockup `.scene.card`): its scene, or its cover photo, with the name at the top left. [big] is the latest place. */
@Composable
fun PlaceCard(place: Place, note: String, modifier: Modifier = Modifier, big: Boolean = false) {
    val scene = rememberScene(place.id)
    Box(modifier.fillMaxWidth().height(if (big) 224.dp else 156.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        // Offscreen: the ~150 shapes are kept as one picture, so a scroll does not draw them again
        if (scene != null) Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) { scene.draw(this) }
        else place.cover?.let {
            Thumb(it.copy(duration = null, motion = false), Modifier.fillMaxSize(), big = big) // no badge on a cover
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.6f to Color.Transparent)))
        }
        val color = scene?.ink ?: if (place.cover != null) Color.White else MaterialTheme.colorScheme.onSurface
        val shadow = with(LocalDensity.current) {
            if (scene == null && place.cover != null) TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1.dp.toPx()), 2.dp.toPx())) else TextStyle.Default
        }
        val type = MaterialTheme.typography
        Column(Modifier.padding(if (big) 16.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(if (big) 4.dp else 0.dp)) {
            // a long name takes two lines on a small scene: the moon is on the right
            Text(
                place.name, Modifier.widthIn(max = if (scene != null && !big) 104.dp else Dp.Unspecified), color = color, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = (if (big) type.headlineMedium else type.titleMedium).merge(shadow),
            )
            Text(note, color = color, fontWeight = FontWeight.Medium, maxLines = 1, style = (if (big) type.labelMedium else type.bodySmall).merge(shadow))
        }
    }
}
