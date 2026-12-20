package app.memoria

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

/** Counts for the Numbers block on Dev tools. */
class DevNumbers(
    val camera: Int, val other: Int, val skip: Int,
    val sure: Int, val unsure: Int,
    val named: Int, val unnamed: Int, val hidden: Int,
    val withTown: Int, val withoutTown: Int,
)

/** Reads the counts from the DB. Faces are the ones in people: sure and unsure as the app counts them. */
suspend fun devNumbers(dao: IndexDao): DevNumbers {
    val kinds = dao.kinds().first()
    val faces = dao.taggedFaces().filter { !it.pet }.map { it.toVec().sure }
    val people = dao.people()
    val shown = people.filter { !it.hidden }
    val named = shown.count { !it.name.isNullOrBlank() }
    val withTown = dao.placed().size
    return DevNumbers(
        camera = kinds[PhotoKind.camera] ?: 0, other = kinds[PhotoKind.other] ?: 0, skip = kinds[PhotoKind.skip] ?: 0,
        sure = faces.count { it }, unsure = faces.count { !it },
        named = named, unnamed = shown.size - named, hidden = people.size - shown.size,
        withTown = withTown, withoutTown = dao.photoIds().size - withTown,
    )
}

/** Always four lines, so the block keeps its height while [n] loads (null). */
fun devNumbersText(n: DevNumbers?) =
    if (n == null) "Photos  …\nFaces   …\nPeople  …\nPlaces  …"
    else "Photos  camera ${n.camera} · other ${n.other} · skip ${n.skip}\n" +
        "Faces   sure ${n.sure} · unsure ${n.unsure}\n" +
        "People  named ${n.named} · unnamed ${n.unnamed} · hidden ${n.hidden}\n" +
        "Places  with town ${n.withTown} · without ${n.withoutTown}"

/** Dev tools page from the mockup (`#devtools`): compact rows and small heads, so it fits one screen. A busy run greys the Run rows. */
@Composable
fun DevToolsContent(
    busy: Boolean,
    numbers: DevNumbers?,
    heat: String = "",
    log: String,
    preview: Pair<Bitmap, List<Face>>? = null,
    media: MediaCheckState? = null,
    models: Long = Models.TOTAL, // bytes of model files on the phone
    lastIndex: String = "never",
    onBack: () -> Unit = {},
    onRunCpu: () -> Unit = {},
    onRunGpu: () -> Unit = {},
    onDeleteModels: () -> Unit = {},
    onIndexTest: () -> Unit = {},
    onCheckMedia: () -> Unit = {},
) {
    var asking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TopBar("Dev tools", "Debug builds only", onBack = onBack)
        ToolHead("Models", first = true)
        ToolRow(R.drawable.ic_play, "Run on CPU", "Time the models on the test photos", onRunCpu.takeIf { !busy })
        ToolRow(R.drawable.ic_play, "Run on GPU", "Same photos, on the GPU", onRunGpu.takeIf { !busy })
        ToolRow(
            R.drawable.ic_trash_line, "Delete models",
            if (models > 0) "Removes ${Models.mb(models)} MB from this phone" else "No models on this phone",
            { asking = true }.takeIf { !busy && models > 0 },
        )
        ToolHead("Index")
        ToolRow(R.drawable.ic_folder, "Index test folder", "Pictures/MemoriaTest only", onIndexTest)
        Mono("Last index  $lastIndex")
        ToolHead("Heat")
        Mono(heat, minLines = 1)
        ToolHead("Media")
        ToolRow(R.drawable.ic_check, "Check media files", "Open the test photos and videos", onCheckMedia.takeIf { !busy })
        Mono(mediaCheckText(media), minLines = 3)
        ToolHead("Numbers")
        Mono(devNumbersText(numbers), minLines = 4)
        ToolHead("Log")
        preview?.let { (bitmap, faces) ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Image(bitmap.asImageBitmap(), null, Modifier.fillMaxWidth())
                Canvas(Modifier.matchParentSize()) {
                    val s = size.width / bitmap.width
                    for (f in faces) {
                        drawRect(Color.Green, Offset(f.box[0] * s, f.box[1] * s), Size((f.box[2] - f.box[0]) * s, (f.box[3] - f.box[1]) * s), style = Stroke(3f))
                    }
                }
            }
        }
        Mono(log)
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        icon = { Icon(painterResource(R.drawable.ic_trash_line), null) },
        title = { Text("Delete local models?") },
        text = { Text("Removes the 6 models and any partial downloads from this phone. Download them again in Settings.") },
        confirmButton = {
            TextButton({ asking = false; onDeleteModels() }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
        },
        dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
        containerColor = MaterialTheme.colorScheme.background,
        iconContentColor = MaterialTheme.colorScheme.error,
    )
}

/** Mockup `.tools .head`: small bold caps, a hairline above every head but the first. */
@Composable
private fun ToolHead(title: String, first: Boolean = false) {
    if (!first) HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        title.uppercase(), Modifier.padding(start = 16.dp, end = 16.dp, top = if (first) 4.dp else 12.dp, bottom = 4.dp),
        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Mockup `.tools .set`: [SettingRow] at 40 dp, smaller icon and text. No [onClick]: greyed out. */
@Composable
private fun ToolRow(icon: Int, title: String, info: String, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().alpha(if (onClick == null) 0.38f else 1f).heightIn(min = 40.dp).clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            Text(info, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Mockup `.tools .log`: small muted monospace text, 16 dp from the edge. */
@Composable
private fun Mono(text: String, minLines: Int = 1) =
    Text(
        text, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = minLines,
    )
