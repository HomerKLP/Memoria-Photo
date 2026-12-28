package app.memoria.ui.places

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.memoria.data.Person
import app.memoria.ui.people.FaceImage

/** Sky between the bar and the drawing: room for the name. */
internal val sceneText = 32.dp

/** The drawing is 360 x 240, so at the full width nothing of it is cut. */
internal fun sceneArtHeight(width: Int) = width * 2 / 3

/**
 * The scene on top of a town's page (mockup `.scene.full`), with the name on the sky. It reaches [bar] above its own place, behind the
 * bar and the status bar, and its nearest hill has the page's color. The name fades out over the first 48 dp of [scrolled], before it meets the bar's buttons.
 */
@Composable
internal fun PlaceHero(name: String, note: String, scene: Scene, bar: Dp, scrolled: () -> Int) {
    val page = MaterialTheme.colorScheme.background
    Box(
        Modifier.testTag("placeScene").layout { m, c ->
            val above = bar.roundToPx()
            val height = sceneText.roundToPx() + sceneArtHeight(c.maxWidth)
            val p = m.measure(Constraints.fixed(c.maxWidth, above + height))
            layout(c.maxWidth, height) { p.place(0, -above) }
        },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            scene.draw(this, Size(size.width, sceneArtHeight(size.width.toInt()).toFloat()), front = page)
        }
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = bar).graphicsLayer { alpha = (1f - scrolled() / 48.dp.toPx()).coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(name, color = scene.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineMedium)
            Text(note, color = scene.ink, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** "With Dana and Arman" and their faces, up to three (mockup `.withs`). */
@Composable
internal fun WithRow(people: List<Person>) {
    val page = MaterialTheme.colorScheme.background
    Row(
        Modifier.testTag("withRow").fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            for (p in people.take(3)) FaceImage(p.cover, Modifier.size(36.dp).background(page, CircleShape).padding(2.dp).clip(CircleShape))
        }
        Text(withNames(people.map { it.name!! }), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal fun withNames(names: List<String>) = "With " + when {
    names.size > 3 -> "${names[0]}, ${names[1]} and ${names.size - 2} more"
    names.size > 1 -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    else -> names.first()
}
