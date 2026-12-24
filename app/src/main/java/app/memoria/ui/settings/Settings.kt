package app.memoria.ui.settings

import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.withTransaction
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.memoria.AppLog
import app.memoria.BuildConfig
import app.memoria.R
import app.memoria.Updates
import app.memoria.data.Album
import app.memoria.data.Db
import app.memoria.data.IndexControl
import app.memoria.data.IndexProgress
import app.memoria.data.etaMillis
import app.memoria.data.formatEta
import app.memoria.data.libraryCount
import app.memoria.ml.Models
import app.memoria.ml.ObjectDetector
import app.memoria.ml.Tagger
import app.memoria.ml.objectsFiles
import app.memoria.ml.taggerFile
import app.memoria.ui.albums.AlbumsViewModel
import app.memoria.ui.albums.IgnoreFacesDialog
import app.memoria.ui.albums.PickRow
import app.memoria.ui.common.LocalThemePick
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.Note
import app.memoria.ui.common.ThemeMode
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.cachedProduceState
import app.memoria.ui.common.mediaSettingsIntent
import app.memoria.ui.common.pollWhile
import app.memoria.ui.library.PillButton
import app.memoria.ui.library.SectionHead
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val REPO = "https://github.com/HomerKLP/Memoria-Photo"

/** Settings from the Library gear. Backup waits for its design. */
@SuppressLint("BatteryLife") // not on Play: Android's own battery exemption dialog for background indexing
@Composable
fun SettingsScreen(onBack: () -> Unit, onHidden: () -> Unit, onSkip: () -> Unit, onLicenses: () -> Unit, onDev: () -> Unit, atUpdates: Boolean = false) {
    val context = LocalContext.current
    val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val dao = remember { Db.get(context).index() }
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    val hidden by cachedProduceState("settings", reload) { withContext(Dispatchers.IO) { dao.people().count { it.hidden } } }
    val work by remember { WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow("index") }.collectAsState(emptyList())
    val running = work.any { it.state == WorkInfo.State.RUNNING }
    val indexed by remember { dao.doneCount(Models.present(taggerFile(context)), Tagger.VERSION, objectsFiles(context).all { Models.present(it) }, ObjectDetector.VERSION) }.collectAsState(0)
    val total by cachedProduceState("photoCount", running) { withContext(Dispatchers.IO) { libraryCount(context) } } // a run's new photos count from its start
    var coolWhenHot by remember { mutableStateOf(IndexProgress.coolWhenHot(context)) }
    var cooling by remember { mutableStateOf(false) }
    // the run sets it: the Scan row says why it waits. A pref, so a 1 s poll is enough while a run is on
    LaunchedEffect(running) {
        pollWhile(watch = { running }, read = { IndexProgress.cooling(context) }) { cooling = it }
    }
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var allowed by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    val battery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        allowed = power.isIgnoringBatteryOptimizations(context.packageName)
        AppLog.i("settings: background work ${if (allowed) "allowed" else "not allowed"}")
    }
    var media by remember { mutableStateOf(MediaStore.canManageMedia(context)) }
    val mediaPage = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { media = MediaStore.canManageMedia(context); AppLog.i("settings: media management ${if (media) "on" else "off"}") }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    var rescan by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(Models.status(context)) }
    LaunchedEffect(models.first) {
        while (models.first == Models.Status.Downloading) { delay(1000); models = withContext(Dispatchers.IO) { Models.status(context) } }
    }
    var update by remember { mutableStateOf(if (BuildConfig.UPDATER_ENABLED) Updates.status(context) else Updates.State(Updates.Status.UpToDate)) }
    LaunchedEffect(update.status) {
        while (update.status == Updates.Status.Downloading) { delay(1000); update = withContext(Dispatchers.IO) { Updates.status(context) } }
    }
    var autoUpdate by remember { mutableStateOf(Updates.auto(context)) }
    val pickTheme = LocalThemePick.current // the circle reveal from the tap (ThemeReveal)
    // the update notification: About is at the bottom
    val scroll = rememberScrollState()
    suspend fun checkNow() {
        update = update.copy(status = Updates.Status.Checking)
        val ok = Updates.check(context, notify = false)
        // a failed check keeps a version found before
        update = Updates.status(context).let { if (!ok && it.status == Updates.Status.UpToDate) it.copy(status = Updates.Status.Failed) else it }
    }
    LaunchedEffect(Unit) {
        if (atUpdates) scroll.scrollTo(Int.MAX_VALUE)
        // the daily worker may be a day away, and the row then shows the version found before
        if (BuildConfig.UPDATER_ENABLED && update.status == Updates.Status.UpToDate && Updates.stale(update.checkedAt)) checkNow()
    }
    val setCool = { on: Boolean ->
        coolWhenHot = on
        IndexProgress.setCoolWhenHot(context, on) // a run that is on now reads it for the next photo
        AppLog.i("settings: scan mode ${if (on) "adaptive" else "fast"}")
    }

    SettingsContent(
        coolWhenHot, allowed, hidden, version,
        models = models.first,
        modelsDone = models.second,
        onDownload = { Models.download(context); models = Models.status(context) },
        onCancelDownload = { Models.cancel(context); models = Models.status(context) },
        indexing = running,
        cooling = cooling,
        paused = !running && IndexProgress.paused(context),
        indexed = indexed,
        total = total ?: 0,
        startedAt = IndexProgress.startedAt(context),
        base = IndexProgress.base(context),
        onPauseIndex = { IndexControl.pause(context); AppLog.i("index: paused") },
        onResumeIndex = { IndexControl.resume(context); AppLog.i("index: resumed") },
        onBack = onBack,
        onCool = setCool,
        onBackgroundWork = {
            val intent = if (allowed) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            battery.launch(intent)
        },
        onRescan = { rescan = true },
        onHidden = onHidden,
        onLicenses = onLicenses,
        onStar = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPO)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { AppLog.w("settings: repo page failed", it) } },
        skipped = remember { IndexProgress.skipped(context).size },
        onSkip = onSkip,
        onDev = onDev.takeIf { debug },
        update = update.takeUnless { debug || !BuildConfig.UPDATER_ENABLED },
        autoUpdate = autoUpdate,
        onCheck = { scope.launch { checkNow() } },
        onUpdate = {
            scope.launch {
                update = update.copy(status = Updates.Status.Checking)
                Updates.download(context)
                update = Updates.status(context)
            }
        },
        onCancelUpdate = { Updates.cancel(context); update = Updates.status(context) },
        onInstall = { scope.launch { Updates.install(context) } },
        onReleasePage = { Updates.openPage(context) },
        onAutoUpdate = { on -> autoUpdate = on; Updates.setAuto(context, on) },
        media = media,
        onMedia = { runCatching { mediaPage.launch(mediaSettingsIntent(context)) }.onFailure { AppLog.w("settings: media page failed", it) } },
        theme = ThemeMode.current,
        onTheme = pickTheme,
        scroll = scroll,
    )

    if (rescan) AlertDialog(
        onDismissRequest = { rescan = false },
        icon = { Icon(painterResource(R.drawable.ic_refresh), null) },
        title = { Text("Find faces again?") },
        text = { Text("This deletes all faces, people and names, then scans every photo again.") },
        confirmButton = {
            TextButton({
                rescan = false
                scope.launch {
                    // NonCancellable and one transaction: a Back halfway never leaves photos marked done with no faces, or the index paused
                    withContext(Dispatchers.IO + NonCancellable) {
                        IndexControl.pause(context)
                        Db.get(context).withTransaction {
                            dao.clearFaces(); dao.clearAnswers(); dao.clearMerges(); dao.clearPhotos(); dao.clearBoxes(); dao.clearClusters(); dao.deletePeople(); dao.clearPersonIds()
                        }
                        IndexProgress.finish(context)
                        IndexControl.start(context, testOnly = false)
                        AppLog.i("index: find faces again, all faces and people deleted")
                    }
                    reload++
                }
            }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete and scan") }
        },
        dismissButton = { TextButton({ rescan = false }) { Text("Cancel") } },
        containerColor = MaterialTheme.colorScheme.background,
        iconContentColor = MaterialTheme.colorScheme.error,
    )
}

/** Folders to skip: every album, a check on the ones the index skips. The next index run drops or searches them. */
@Composable
fun SkipScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val model = viewModel { AlbumsViewModel(context.applicationContext as Application) }
    LaunchedEffect(Unit) { model.load() }
    val albums by model.albums.collectAsState()
    var skipped by remember { mutableStateOf(IndexProgress.skipped(context)) }
    SkipContent(albums, skipped, onBack) { id, on -> IndexProgress.setSkipped(context, id, on); skipped = IndexProgress.skipped(context) }
}

/** Mockup "Folders to skip". Checking an album asks first, unchecking does not. [albums] null: still loading. */
@Composable
fun SkipContent(albums: List<Album>?, skipped: Set<Long>, onBack: () -> Unit = {}, onSkip: (Long, Boolean) -> Unit = { _, _ -> }) {
    var asking by remember { mutableStateOf<Album?>(null) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Folders to skip", if (skipped.isEmpty()) "None skipped" else "${skipped.size} skipped", onBack = onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { Note(R.drawable.ic_info, "A checked album is not indexed. Its photos stay", Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) }
            items(albums.orEmpty(), key = { it.id }) { a ->
                val on = a.id in skipped
                PickRow(a.tiles.first(), label = a.name, note = "${a.tiles.size}", checked = on) { if (on) onSkip(a.id, false) else asking = a }
            }
        }
    }
    asking?.let { a -> IgnoreFacesDialog(a.name, onDismiss = { asking = null }) { asking = null; onSkip(a.id, true) } }
}

/** Settings rows per the mockup. [hidden] null: still counting. */
@Composable
fun SettingsContent(
    coolWhenHot: Boolean,
    allowed: Boolean,
    hidden: Int?,
    version: String?,
    models: Models.Status = Models.Status.Ready,
    modelsDone: Long = 0,
    onDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    indexing: Boolean = false,
    cooling: Boolean = false,
    paused: Boolean = false,
    indexed: Int = 0,
    total: Int = 0,
    startedAt: Long = 0L,
    base: Int = 0,
    onPauseIndex: () -> Unit = {},
    onResumeIndex: () -> Unit = {},
    onBack: () -> Unit = {},
    onCool: (Boolean) -> Unit = {},
    onBackgroundWork: () -> Unit = {},
    onRescan: () -> Unit = {},
    onHidden: () -> Unit = {},
    onLicenses: () -> Unit = {},
    onStar: () -> Unit = {},
    skipped: Int = 0,
    onSkip: () -> Unit = {},
    onDev: (() -> Unit)? = null, // null: a release build, no Developer section
    update: Updates.State? = null, // null: a debug build, no Updates rows
    autoUpdate: Boolean = true,
    onCheck: () -> Unit = {},
    onUpdate: () -> Unit = {},
    onCancelUpdate: () -> Unit = {},
    onInstall: () -> Unit = {},
    onReleasePage: () -> Unit = {},
    onAutoUpdate: (Boolean) -> Unit = {},
    media: Boolean = false,
    onMedia: () -> Unit = {},
    theme: ThemeMode = ThemeMode.System,
    onTheme: (ThemeMode) -> Unit = {},
    scroll: ScrollState = rememberScrollState(),
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(scroll).padding(bottom = 16.dp)) {
        TopBar("Settings", "", onBack = onBack) { ThemeSwitch(theme, onTheme) }
        SectionHead("Photo scan")
        FaceModelsRow(models, modelsDone, onDownload, onCancelDownload)
        FaceSearchRow(indexing, cooling, paused, indexed, total, startedAt, base, onPauseIndex, onResumeIndex)
        SettingRow(
            R.drawable.ic_bolt, "Scan mode",
            if (coolWhenHot) "Adaptive · waits when hot" else "Fast · full speed, runs hotter",
            { onCool(!coolWhenHot) },
        ) {
            Switch(
                coolWhenHot, onCool,
                colors = SwitchDefaults.colors(
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
        SettingRow(
            R.drawable.ic_battery, "Background work",
            if (allowed) "Allowed. Runs with the screen off" else "Not allowed. The scan may stop", // one line each, so rows below stay put
            onBackgroundWork,
        ) { Chevron() }
        SettingRow(
            R.drawable.ic_folder, "Folders to skip",
            if (skipped == 0) "None, all photos are indexed" else "$skipped skipped",
            onSkip,
        ) { Chevron() }
        SettingRow(R.drawable.ic_refresh, "Find faces again", "Deletes faces and names, scans again", onRescan)
        SectionHead("Gallery")
        SettingRow(
            R.drawable.ic_photo, "Media management",
            if (media) "On · Memoria asks instead of Android" else "Off · Android asks before each change",
            onMedia,
        ) { Chevron() }
        SectionHead("People & pets")
        SettingRow(
            R.drawable.ic_block, "Hidden people & pets",
            hidden?.let { if (it == 0) "None" else "$it hidden" } ?: "\u00A0",
            onHidden,
        ) { Chevron() }
        SectionHead("Backup", hint = "Names and faces, not photos")
        SettingRow(R.drawable.ic_download, "Export face data", "Save to a file")
        SettingRow(R.drawable.ic_upload, "Import face data", "From an export file")
        SectionHead("About")
        SettingRow(R.drawable.ic_info, "Memoria Photo $version", "Open source, GPL-3.0 · Licenses", onLicenses) { Chevron() }
        SettingRow(R.drawable.ic_star, "Star on GitHub", "A star helps others find Memoria", onStar) { Chevron() }
        if (update != null) {
            UpdatesRow(update, onCheck, onUpdate, onCancelUpdate, onInstall, onReleasePage)
            SettingRow(R.drawable.ic_history, "Check for updates", "Once a day, notifies you of a new version", { onAutoUpdate(!autoUpdate) }) {
                Switch(
                    autoUpdate, onAutoUpdate,
                    colors = SwitchDefaults.colors(
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
        if (onDev != null) {
            SectionHead("Developer", hint = "Debug builds only")
            SettingRow(R.drawable.ic_settings, "Dev tools", "Test the models, index the test folder", onDev) { Chevron() }
        }
    }
}

/** Mockup `.theme-switch` (`#theme`): System, Light, Dark in one pill. The highlight slides to the pick, like the tabs'. */
@Composable
fun ThemeSwitch(theme: ThemeMode, onTheme: (ThemeMode) -> Unit) {
    val at by animateFloatAsState(theme.ordinal.toFloat(), MotionSpec.move(), label = "theme")
    Box(Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(4.dp)) {
        Box(
            Modifier.offset { IntOffset((at * 40.dp.toPx()).roundToInt(), 0) }.size(40.dp, 32.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        )
        Row(Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { m ->
                Box(
                    Modifier.size(40.dp, 32.dp).clip(CircleShape).selectable(m == theme, role = Role.RadioButton) { onTheme(m) },
                    contentAlignment = Alignment.Center,
                ) {
                    val on = (1 - abs(at - m.ordinal)).coerceIn(0f, 1f)
                    Icon(painterResource(m.icon), m.label, Modifier.size(20.dp), tint = lerp(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.onSurface, on))
                }
            }
        }
    }
}

/** Mockup `.set`: icon, title, one muted line, then a switch or a chevron. No [onClick]: not built yet, greyed out. */
@Composable
fun SettingRow(icon: Int, title: String, info: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().alpha(if (onClick == null) 0.38f else 1f).heightIn(min = 56.dp).clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(info, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

/** Mockup "Models": the same build as [FaceSearchRow], so its height and button width never change. */
@Composable
fun FaceModelsRow(status: Models.Status, done: Long, onDownload: () -> Unit, onCancel: () -> Unit) {
    val total = Models.mb(Models.TOTAL)
    val info = when (status) {
        Models.Status.Ready -> "Ready · $total MB"
        // an app update that brings a new model: the files already here count
        Models.Status.Missing -> if (done > 0) "Not downloaded · ${Models.mb(done)} of $total MB" else "Not downloaded · $total MB"
        Models.Status.Downloading -> "Downloading · ${Models.mb(done)} of $total MB"
        Models.Status.Stopped -> "Stopped · ${Models.mb(done)} of $total MB"
    }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(if (status == Models.Status.Ready) R.drawable.ic_check else R.drawable.ic_download), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text("Models", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(info, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = if (status == Models.Status.Downloading) "tnum" else null), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val button = Modifier.testTag("modelsAction").width(88.dp)
            when (status) {
                Models.Status.Ready -> {}
                // no side padding, like the mockup: "Download" wraps in 88 dp with it
                Models.Status.Missing -> PillButton("Download", onDownload, modifier = button, sides = 0.dp)
                Models.Status.Downloading -> PillButton("Cancel", onCancel, modifier = button, sides = 0.dp)
                Models.Status.Stopped -> PillButton("Retry", onDownload, modifier = button, sides = 0.dp)
            }
        }
        if (status == Models.Status.Downloading || status == Models.Status.Stopped) LinearProgressIndicator(
            { (done.toFloat() / Models.TOTAL).coerceIn(0f, 1f) },
            Modifier.testTag("modelsBar").align(Alignment.BottomStart).padding(start = 56.dp, end = 120.dp, bottom = 4.dp).fillMaxWidth().height(4.dp),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Mockup "Updates": built like [FaceModelsRow]. While a newer version is known, a tap on the row opens its release page. */
@Composable
fun UpdatesRow(
    state: Updates.State, onCheck: () -> Unit, onUpdate: () -> Unit, onCancel: () -> Unit, onInstall: () -> Unit, onReleasePage: () -> Unit,
) {
    val size = Models.mb(state.size)
    val whatsNew = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
    val info = buildAnnotatedString {
        when (state.status) {
            Updates.Status.UpToDate -> append(
                if (state.checkedAt == 0L) "Not checked yet"
                else "Up to date · checked " + if (DateUtils.isToday(state.checkedAt)) "today"
                else DateTimeFormatter.ofPattern("d MMM").format(Instant.ofEpochMilli(state.checkedAt).atZone(ZoneId.systemDefault()))
            )
            Updates.Status.Checking -> append("Checking…")
            Updates.Status.Failed -> append("Couldn't check")
            Updates.Status.New -> { append("${state.version} · $size MB · "); withStyle(whatsNew) { append("What's new") } }
            Updates.Status.Downloading -> append("Downloading · ${Models.mb(state.done)} of $size MB")
            Updates.Status.Stopped -> append("Stopped · $size MB")
            Updates.Status.Ready -> { append("${state.version} downloaded · "); withStyle(whatsNew) { append("What's new") } }
        }
    }
    val known = state.status in listOf(Updates.Status.New, Updates.Status.Downloading, Updates.Status.Stopped, Updates.Status.Ready)
    Box(Modifier.fillMaxWidth().clickable(enabled = known, onClick = onReleasePage)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(if (known) R.drawable.ic_download else R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text("Updates", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(info, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = if (state.status == Updates.Status.Downloading) "tnum" else null), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val button = Modifier.testTag("updateAction").width(88.dp)
            when (state.status) {
                Updates.Status.UpToDate, Updates.Status.Failed -> PillButton("Check", onCheck, modifier = button, sides = 0.dp)
                Updates.Status.Checking -> PillButton("Check", onCheck, enabled = false, modifier = button.alpha(0.38f), sides = 0.dp)
                Updates.Status.New -> PillButton("Update", onUpdate, modifier = button, sides = 0.dp)
                Updates.Status.Downloading -> PillButton("Cancel", onCancel, modifier = button, sides = 0.dp)
                Updates.Status.Stopped -> PillButton("Retry", onUpdate, modifier = button, sides = 0.dp)
                Updates.Status.Ready -> PillButton("Install", onInstall, modifier = button, sides = 0.dp)
            }
        }
        if (state.status == Updates.Status.Downloading) LinearProgressIndicator(
            { if (state.size > 0) (state.done.toFloat() / state.size).coerceIn(0f, 1f) else 0f },
            Modifier.testTag("updateBar").align(Alignment.BottomStart).padding(start = 56.dp, end = 120.dp, bottom = 4.dp).fillMaxWidth().height(4.dp),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Mockup "Scan": the index run, the only place it shows. The same height in every state: the bar
 * sits on the bottom edge and the button keeps its width, so the rows below never move.
 */
@Composable
fun FaceSearchRow(
    indexing: Boolean, cooling: Boolean, paused: Boolean, indexed: Int, total: Int, startedAt: Long, base: Int,
    onPause: () -> Unit, onResume: () -> Unit,
) {
    val run = indexing || cooling || paused
    // time left from this run only: photos already indexed before the run (base) do not count
    val eta = if (indexing) etaMillis(startedAt, (indexed - base).coerceAtLeast(0), (total - base).coerceAtLeast(0)) else null
    val info = when {
        paused -> "Paused · $indexed of $total"
        cooling -> "Cooling · $indexed of $total"
        !indexing -> "Done · $indexed photos"
        total <= 0 -> "$indexed photos"
        eta != null -> "$indexed of $total · ${formatEta(eta)}"
        else -> "$indexed of $total"
    }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(if (run) R.drawable.ic_search else R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text("Scan", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                // one line: a second line mid-run would push the rows below down
                Text(info, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = if (run) "tnum" else null), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (run) PillButton(if (paused) "Resume" else "Pause", if (paused) onResume else onPause, modifier = Modifier.testTag("indexAction").width(88.dp))
        }
        // from the text's left edge to the button's: 16 + 24 + 16 dp in, 16 + 88 + 16 dp from the end
        val bar = Modifier.testTag("indexBar").align(Alignment.BottomStart).padding(start = 56.dp, end = 120.dp, bottom = 4.dp).fillMaxWidth().height(4.dp)
        if (run && total > 0) LinearProgressIndicator({ (indexed.toFloat() / total).coerceIn(0f, 1f) }, bar, color = MaterialTheme.colorScheme.primary)
        else if (run) LinearProgressIndicator(bar, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Chevron() = Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
