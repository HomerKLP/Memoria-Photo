package app.memoria

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memoria.ui.places.Scene
import app.memoria.ui.places.SceneTags
import app.memoria.ui.places.sceneArt
import app.memoria.ui.places.scenePalette
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SceneTest {
    /** GeoNames id, place, tags. */
    private val places = File("src/main/assets/scenes.tsv").readLines().filter { it.isNotBlank() && it[0] != '#' }.map { it.split("\t") }

    @Test fun everyTagHasADrawing_andEveryColorAName() {
        assertEquals(emptyList<String>(), places.flatMap { (_, name, tags) -> SceneTags(tags).unknown.map { "$name: $it" } })
        val unnamed = places.flatMap { (id, name, tags) ->
            val names = scenePalette(SceneTags(tags).color, night = false).keys
            sceneArt(id.toInt(), tags, night = false).flatMap { listOfNotNull(it.fill, it.stroke) }.filter { it !in names && it[0] != '#' }.map { "$name: $it" }
        }
        assertEquals(emptyList<String>(), unnamed.distinct())
    }

    /** testdata/out/scenes.png: every place by day and by night, in the order of scenes.tsv, to check by eye. */
    @Test fun sheet() {
        val out = File("../testdata/out").takeIf { it.isDirectory } ?: return // not on CI
        val bold = ResourcesCompat.getFont(ApplicationProvider.getApplicationContext(), R.font.onest_bold)!!
        val columns = 8
        val image = ImageBitmap(columns * 370, (places.size * 2 + columns - 1) / columns * 310)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) {
            places.flatMap { p -> listOf(p to false, p to true) }.forEachIndexed { i, (p, night) ->
                val x = i % columns * 370f
                val y = i / columns * 310f
                inset(x, y, size.width - x - 360, size.height - y - 300) { Scene(p[0].toInt(), p[2], night, bold).draw(this, Size(360f, 240f)) }
            }
        }
        out.resolve("scenes.png").outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
