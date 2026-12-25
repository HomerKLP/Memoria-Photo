package app.memoria.ui.settings

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.memoria.R
import app.memoria.data.IndexDao
import app.memoria.data.MediaCheckState
import app.memoria.data.PhotoKind
import app.memoria.data.mediaCheckText
import app.memoria.ml.Face
import app.memoria.ml.Models
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.mono
import com.google.ai.edge.litert.Accelerator
import java.io.File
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

@Composable
fun DevToolsScreen(dir: File, onBack: () -> Unit) {
    val context = LocalContext.current
    val model = viewModel { DevToolsViewModel(context.applicationContext as Application, dir) }
    val running by model.indexing.collectAsState(false)
    LaunchedEffect(running) { model.load() }
    LaunchedEffect(Unit) { model.watch() }
    val photos = Manifest.permission.READ_MEDIA_IMAGES
    val index = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { model.indexTestFolder(it[photos] == true) }
    DevToolsContent(
        busy = model.busy,
        numbers = model.numbers,
        heat = model.heat,
        log = model.log,
        preview = model.preview,
        media = model.media,
        models = model.models,
        lastIndex = model.lastIndex,
        onBack = onBack,
        onRunCpu = { model.run(Accelerator.CPU) },
        onRunGpu = { model.run(Accelerator.GPU) },
        onDeleteModels = model::deleteModels,
        onIndexTest = { index.launch(arrayOf(photos, Manifest.permission.POST_NOTIFICATIONS)) },
        onCheckMedia = model::checkMediaFiles,
    )
}

/** Dev tools page from the mockup (`#devtools`): compact rows and small heads, so it fits one screen. A busy run greys the Run rows. */
@Composable
fun DevToolsContent(
    busy: Boolean,
    numbers: DevNumbers?,
    heat: String = "",
    log: String, // the last lines of memoria.log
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
        // a fixed window, so new lines never move the page; it starts at the newest line and follows it
        Column(
            Modifier.testTag("devLog").padding(start = 16.dp, end = 16.dp, top = 4.dp).fillMaxWidth().height(240.dp)
                .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .verticalScroll(rememberScrollState(), reverseScrolling = true).padding(12.dp),
        ) {
            val mono = MaterialTheme.typography.mono
            if (log.isEmpty()) Text("No log lines yet", style = mono, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else for (line in log.lines()) {
                // "00:13:19 I message": the time and level in a column, a long message wraps under itself, warnings in red
                val head = STAMPED.matches(line.take(11))
                Row {
                    Text(if (head) line.take(10) else " ".repeat(10), style = mono, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (head) line.drop(11) else line, Modifier.weight(1f).padding(start = 8.dp), style = mono,
                        color = if (head && line[9] == 'W') MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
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

private val STAMPED = Regex("""\d\d:\d\d:\d\d [IW] """)

/** Mockup `.tools .log`: small muted monospace text, 16 dp from the edge. */
@Composable
private fun Mono(text: String, minLines: Int = 1) =
    Text(
        text, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.mono,
        color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = minLines,
    )
