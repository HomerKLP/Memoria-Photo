package app.memoria.ui.viewer

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import java.io.FileNotFoundException

/** The landmark of the town with this GeoNames id, null if it has none. Files: `bench/city_icons.py`. Blocking: call from IO. */
fun cityIcon(context: Context, townId: Int): ImageVector? {
    val lines = try {
        context.assets.open("cities/$townId").bufferedReader().use { it.readLines() }
    } catch (_: FileNotFoundException) {
        return null
    }
    val icon = ImageVector.Builder(defaultWidth = 40.dp, defaultHeight = 40.dp, viewportWidth = 120f, viewportHeight = 120f)
    for (d in lines) icon.addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
    return icon.build()
}
