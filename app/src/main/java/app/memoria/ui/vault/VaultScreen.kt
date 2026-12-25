package app.memoria.ui.vault

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleStartEffect
import app.memoria.AppLog
import app.memoria.R
import app.memoria.data.Tile
import app.memoria.data.TileImage
import app.memoria.data.VaultItem
import app.memoria.data.VaultKey
import app.memoria.data.VaultStore
import app.memoria.data.canUnlockVault
import app.memoria.data.findActivity
import app.memoria.data.thumbs
import app.memoria.data.unlockVault
import app.memoria.data.vaultKeyLost
import app.memoria.data.vaultKeys
import app.memoria.data.withClips
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.FloatingBar
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.SelectAction
import app.memoria.ui.common.TopBar
import app.memoria.ui.photos.FollowViewer
import app.memoria.ui.photos.bytesOf
import app.memoria.ui.photos.formatBytes
import app.memoria.data.PhotosRepository
import app.memoria.ui.search.count
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The vault's last list: the folder shows it at once on the next open, before the reload. */
var lastVault by mutableStateOf<List<VaultItem>?>(null)

/** True while the locked folder is on screen: a lock from elsewhere drops the keys when it is done, unless it is. */
var vaultOpen by mutableStateOf(false)

/** Leaving the folder or the app drops the keys and the locked thumbnails: coming back asks for the phone's lock. */
fun lockVault() {
    vaultKeys = null
    lastVault = null
    thumbs.snapshot().keys.filter { it.startsWith("-") }.forEach { thumbs.remove(it) }
}

/**
 * The Lock action, from a grid or the viewer: encrypt first, then Android's own confirm for the gallery
 * copies. Cancel takes the encrypted copies back out, so a photo is never in two places and never lost.
 */
@Composable
fun rememberVaultLock(onLocked: (List<Tile>) -> Unit = {}): (List<Tile>) -> Unit {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    var batch by remember { mutableStateOf<VaultStore.Batch?>(null) }
    var asking by remember { mutableStateOf<List<Tile>?>(null) } // waiting on "Lock N photos?"
    var noLock by remember { mutableStateOf(false) }
    var keyLost by remember { mutableStateOf(false) }
    var locking by remember { mutableStateOf<VaultJob?>(null) } // encrypting, before Android asks
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        // The app was made again while Android asked: the batch is gone, but the keys must not stay
        val b = batch ?: run { if (!vaultOpen) lockVault(); return@rememberLauncherForActivityResult }
        batch = null
        scope.launch {
            if (result.resultCode == Activity.RESULT_OK) {
                runCatching { VaultStore.commit(context, b) }
                onLocked(b.tiles)
                AppLog.i("vault: locked ${b.items.size} items")
            } else {
                runCatching { VaultStore.undo(context, b) }
                AppLog.i("vault: lock cancelled, took ${b.items.size} copies back out")
            }
            if (!vaultOpen) lockVault()
            PhotosRepository.edits.value++
        }
    }
    fun lock(tiles: List<Tile>) {
        if (activity != null) scope.launch {
            // Locking asks for nothing: the phone's sheet is for opening the folder, never for locking into it
            if (vaultKeys == null) vaultKeys = runCatching {
                withContext(Dispatchers.IO) {
                    VaultKey.keys(context) ?: if (!VaultKey.exists(context)) VaultKey.create(context) else null
                }
            }.getOrNull()
            // The first builds' key opened only through the sheet, so a vault made by them still needs it, once
            if (vaultKeys == null) vaultKeys = unlockVault(activity)
            if (vaultKeys != null) {
                val l = VaultJob("Locking ${countWord(tiles.size, tiles.count { it.duration != null })}", R.drawable.ic_lock)
                locking = l
                var b = runCatching {
                    VaultStore.lock(context, tiles, progress = { d, t -> l.done = d; l.total = t }, cancelled = { l.cancelled })
                }.onFailure { AppLog.i(if (l.cancelled) "vault: lock cancelled while encrypting" else "vault: lock failed on ${tiles.size} tiles: $it") }
                    .getOrNull()
                if (locking === l) locking = null
                // Cancel came after the last chunk: the copies are listed, so take them back out before Android asks
                if (b != null && l.cancelled) {
                    runCatching { VaultStore.undo(context, b) }
                    AppLog.i("vault: lock cancelled, took ${b.items.size} copies back out")
                    b = null
                }
                if (b != null) {
                    batch = b
                    // a motion photo's clip copy goes too: the locked JPEG holds the same clip
                    val request = MediaStore.createDeleteRequest(context.contentResolver, withClips(context, b.tiles))
                    ask.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } else if (!vaultOpen) lockVault()
            } else {
                // The sheet said yes and the key did not open: the folder can never open, so say it, not nothing
                keyLost = vaultKeyLost
                if (!vaultOpen) lockVault()
            }
        }
    }
    asking?.let { tiles ->
        LockDialog(tiles, onCancel = { asking = null }, onLock = {
            asking = null
            lock(tiles)
        })
    }
    if (noLock) NoScreenLockDialog(onCancel = { noLock = false }, onSettings = { noLock = false; openLockSettings(context) })
    if (keyLost) VaultKeyLostDialog(onClose = { keyLost = false })
    VaultJobDialog(locking) { locking?.cancelled = true; locking = null }
    return { tiles ->
        if (tiles.isNotEmpty()) when {
            vaultKeys == null && !canUnlockVault(context) -> noLock = true
            else -> asking = tiles
        }
    }
}

/** A long vault job, Locking or Moving out: written from the IO thread, read by [VaultJobDialog]. */
class VaultJob(val title: String, val icon: Int) {
    var done by mutableLongStateOf(0L)
    var total by mutableLongStateOf(0L)
    @Volatile var cancelled = false
}

/**
 * Locking and Moving out (mockup): shows after 300 ms, so a few photos never flash it. The bar fills by bytes.
 * Cancel and Back stop it; a tap outside does nothing.
 */
@Composable
fun VaultJobDialog(job: VaultJob?, onCancel: () -> Unit) {
    if (job == null) return
    var shown by remember(job) { mutableStateOf(false) }
    LaunchedEffect(job) { delay(300); shown = true }
    if (shown) AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = { Icon(painterResource(job.icon), null) },
        title = { Text(job.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LinearProgressIndicator(
                    { if (job.total > 0) (job.done.toFloat() / job.total).coerceIn(0f, 1f) else 0f },
                    Modifier.fillMaxWidth().height(4.dp), color = MaterialTheme.colorScheme.primary,
                )
                Text(bytesOf(job.done, job.total))
            }
        },
        confirmButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}

/**
 * Share from the locked folder or its viewer (mockup "Preparing to share"): plain copies in the app's cache behind
 * the Preparing bar, then Android's share sheet. Leaving the app cancels it, so no sheet opens after the folder locked.
 * The app deletes the copies once it is back on screen (`App`).
 */
@Composable
fun rememberVaultShare(): (List<Tile>) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<VaultJob?>(null) }
    LifecycleStartEffect(Unit) { onStopOrDispose { job?.cancelled = true; job = null } }
    VaultJobDialog(job) { job?.cancelled = true; job = null }
    return { tiles ->
        val j = VaultJob("Preparing ${countWord(tiles.size, tiles.count { it.duration != null })} to share", R.drawable.ic_share)
        job = j
        scope.launch {
            val ids = tiles.map { it.id }.toSet()
            val picked = runCatching { VaultStore.items(context).filter { it.id in ids } }.getOrDefault(emptyList())
            val uris = runCatching { VaultStore.share(context, picked, progress = { d, t -> j.done = d; j.total = t }, cancelled = { j.cancelled }) }
                .onFailure { AppLog.i(if (j.cancelled) "vault: share cancelled" else "vault: share failed: $it") }
                .getOrNull()
            if (job === j) job = null
            if (uris.isNullOrEmpty()) return@launch
            // Cancel came after the last chunk: the copies are made, but nothing goes out
            if (j.cancelled) { withContext(Dispatchers.IO) { VaultStore.dropShared(context) }; return@launch }
            val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).setType(picked.single().type).putExtra(Intent.EXTRA_STREAM, uris.single())
            else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            context.startActivity(Intent.createChooser(send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
            AppLog.i("vault: shared ${uris.size} items")
        }
    }
}

/** Android's own screen lock settings: "Choose a screen lock" where the phone has it, else Security. */
private fun openLockSettings(context: Context) {
    runCatching { context.startActivity(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD)) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }
}

/** "6 photos", "1 video", or "3 items" when both kinds are in. */
fun countWord(n: Int, videos: Int) = count(n, if (videos == 0) "photo" else if (videos == n) "video" else "item")

/** Lock with no screen lock (mockup "Lock, no screen lock"): the phone's sheet cannot show, so this says why. */
@Composable
fun NoScreenLockDialog(onCancel: () -> Unit, onSettings: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    icon = { Icon(painterResource(R.drawable.ic_lock), null) },
    title = { Text("Set a screen lock first") },
    text = { Text("Locked photos open with the phone's fingerprint or PIN.") },
    confirmButton = { TextButton(onSettings) { Text("Open settings") } },
    dismissButton = { TextButton(onCancel) { Text("Cancel") } },
)

/**
 * The file is on the phone but this phone's key no longer opens it (mockup "Locked folder, key lost"):
 * the one state with no way back, so it is said, not skipped.
 */
@Composable
fun VaultKeyLostDialog(onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    icon = { Icon(painterResource(R.drawable.ic_lock), null) },
    title = { Text("The locked folder can't open") },
    text = { Text("Its key is gone from this phone, so locked photos are lost. Clearing the app's data frees their space.") },
    confirmButton = { TextButton(onClose) { Text("Close") } },
)

/** Move out, every time (mockup): the files show in the gallery and other apps again. Not red: nothing is lost. */
@Composable
fun MoveOutDialog(n: Int, videos: Int, onCancel: () -> Unit, onMove: () -> Unit) {
    val (go, folders, them) = if (n == 1) Triple("It goes", "its gallery folder", "it") else Triple("They go", "their gallery folders", "them")
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(painterResource(R.drawable.ic_upload), null) },
        title = { Text("Move ${countWord(n, videos)} out?") },
        text = { Text("$go back to $folders, where other apps can open $them.") },
        confirmButton = { TextButton(onMove) { Text("Move out") } },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}

/** Lock (mockup): the two things nobody expects, on every lock, before Android's confirm. */
@Composable
fun LockDialog(tiles: List<Tile>, onCancel: () -> Unit, onLock: () -> Unit) {
    val (they, them) = if (tiles.size == 1) "It leaves" to "it" else "They leave" to "them"
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(painterResource(R.drawable.ic_lock), null) },
        title = { Text("Lock ${countWord(tiles.size, tiles.count { it.duration != null })}?") },
        text = { Text("$they the gallery, so no other app can open $them. Clearing the app's data or uninstalling Memoria deletes $them.") },
        confirmButton = { TextButton(onLock) { Text("Lock", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}

/** The Locked folder (mockup "Locked folder"): the phone's own sheet, then the grid, select mode and the info. */
@Composable
fun LockedScreen(onBack: () -> Unit, onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(lastVault.orEmpty()) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var reload by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) } // the first read is done: the fade starts with the photos in hand
    var moving by remember { mutableStateOf<VaultJob?>(null) } // decrypting back to the gallery
    val share = rememberVaultShare()
    val ready = vaultKeys != null && loaded
    var noLock by remember { mutableStateOf(false) }
    var keyLost by remember { mutableStateOf(false) }
    // No screen of its own for the lock: the phone's sheet is the screen. Cancelled, the folder closes.
    // With no screen lock the sheet cannot show: the folder says so, and back from Settings this runs again.
    LifecycleStartEffect(Unit) {
        var gone = false
        scope.launch {
            noLock = vaultKeys == null && !canUnlockVault(context)
            if (noLock) return@launch
            if (vaultKeys == null) vaultKeys = unlockVault(activity ?: return@launch)
            if (vaultKeys == null) {
                // The sheet said yes and the key did not open: the folder can never open again, so say why
                keyLost = vaultKeyLost
                if (!keyLost && !gone) onBack()
                return@launch
            }
            withContext(Dispatchers.IO) { VaultStore.sweep(context) }
            reload++
        }
        vaultOpen = true
        onStopOrDispose {
            gone = true
            vaultOpen = false
            loaded = false // back here, blank until the list is read again
            lockVault()
            items = emptyList()
            selected = emptySet()
        }
    }
    // No screenshot and no card in Recents while the folder (or its viewer) is up
    LifecycleStartEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onStopOrDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val edits by PhotosRepository.edits.collectAsState()
    LaunchedEffect(reload, edits) {
        if (vaultKeys == null) return@LaunchedEffect
        items = runCatching { VaultStore.items(context) }.getOrDefault(emptyList())
        lastVault = items
        loaded = true
    }
    LockedContent(
        items = items,
        ready = ready,
        noLock = noLock,
        keyLost = keyLost,
        onOpenSettings = { openLockSettings(context) },
        selected = selected,
        onBack = onBack,
        onToggle = { id -> selected = if (id in selected) selected - id else selected + id },
        onCancelSelect = { selected = emptySet() },
        onSelectAll = { selected = items.map { it.id }.toSet() },
        onShare = { share(items.filter { it.id in selected }.map { it.tile }) },
        onMoveOut = {
            val picked = items.filter { it.id in selected }
            selected = emptySet()
            val j = VaultJob("Moving ${countWord(picked.size, picked.count { it.duration != null })} out", R.drawable.ic_upload)
            moving = j
            scope.launch {
                runCatching { VaultStore.moveOut(context, picked, progress = { d, t -> j.done = d; j.total = t }, cancelled = { j.cancelled }) }
                    .onFailure { AppLog.i(if (j.cancelled) "vault: move out cancelled" else "vault: move out failed: $it") }
                if (moving === j) moving = null
                reload++
                PhotosRepository.edits.value++
            }
        },
        onDelete = {
            val picked = items.filter { it.id in selected }
            selected = emptySet()
            scope.launch {
                runCatching { VaultStore.delete(context, picked) }.onFailure { AppLog.w("vault: delete of ${picked.size} items failed", it) }
                reload++
                PhotosRepository.edits.value++
            }
        },
        onOpen = { item -> onOpen(items.map { it.tile }, item.tile) },
    )
    VaultJobDialog(moving) { moving?.cancelled = true; moving = null }
}

/** The folder's layout per docs/design.html: grid, select mode, empty state, info and the delete question. */
@Composable
fun LockedContent(
    items: List<VaultItem>,
    ready: Boolean = true,
    selected: Set<Long> = emptySet(),
    onBack: () -> Unit = {},
    onToggle: (Long) -> Unit = {},
    onCancelSelect: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    onShare: () -> Unit = {},
    onMoveOut: () -> Unit = {},
    onDelete: () -> Unit = {},
    onOpen: (VaultItem) -> Unit = {},
    noLock: Boolean = false, // the phone has no screen lock, so its sheet cannot open the folder
    keyLost: Boolean = false, // the phone's key is gone: the folder can never open again
    onOpenSettings: () -> Unit = {},
) {
    val selecting = selected.isNotEmpty()
    // Unlocking never pops (mockup "Locked folder"): the grid fades and settles in under the top bar
    val show by animateFloatAsState(if (ready) 1f else 0f, MotionSpec.swap(), label = "unlock")
    var info by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var movingOut by remember { mutableStateOf(false) }
    BackHandler(selecting) { onCancelSelect() }
    val grid = rememberLazyGridState()
    FollowViewer(grid, items.map { it.tile })
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(
            title = if (selecting) "${selected.size} selected" else "Locked folder",
            subtitle = when {
                selecting -> "${count(items.size, "item")} · ${formatBytes(items.filter { it.id in selected }.sumOf { i -> i.size })}"
                noLock -> "No screen lock"
                !ready -> null // behind the unlock sheet: the count is not known yet
                items.isEmpty() -> "0 items"
                else -> "${count(items.size, "item")} · ${formatBytes(items.sumOf { it.size })}"
            },
            onBack = if (selecting) ({ onCancelSelect() }) else onBack,
            backIcon = if (selecting) R.drawable.ic_close else R.drawable.ic_back,
            backLabel = if (selecting) "Cancel" else "Back",
        ) {
            if (selecting && selected.size < items.size) TextButton(onSelectAll) { Text("Select all") }
            else if (!selecting) IconButton({ info = true }) { Icon(painterResource(R.drawable.ic_info), "About the locked folder") }
        }
        when {
            noLock -> EmptyState(
                R.drawable.ic_lock, "Set a screen lock first",
                "The folder opens with the phone's fingerprint or PIN. Locked items stay safe",
                button = "Open settings", onButton = onOpenSettings,
            )
            !ready -> Box(Modifier.weight(1f).fillMaxWidth())
            items.isEmpty() -> EmptyState(
                R.drawable.ic_lock, "Nothing locked yet",
                "Select photos and tap Lock, or lock one from the viewer's More",
            )
            // the Select bar floats over the grid, so nothing moves when it comes in
            else -> Box(Modifier.weight(1f)) {
                LazyVerticalGrid(
                    GridCells.Fixed(3), Modifier.fillMaxSize().graphicsLayer {
                        alpha = show
                        scaleX = 0.96f + 0.04f * show
                        scaleY = 0.96f + 0.04f * show
                    }.testTag("lockedGrid"), state = grid,
                    contentPadding = PaddingValues(bottom = if (selecting) 72.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        Box(
                            Modifier.aspectRatio(1f).testTag("vault-${item.n}").combinedClickable(
                                onClick = { if (selecting) onToggle(item.id) else onOpen(item) },
                                onLongClick = { onToggle(item.id) },
                            ),
                        ) { TileImage(item.tile, Modifier.fillMaxSize(), selecting = selecting, selected = item.id in selected, heart = false) }
                    }
                }
                // Share first, Delete last, as every other Select bar
                if (selecting) FloatingBar(Modifier.align(Alignment.BottomCenter)) {
                    SelectAction(R.drawable.ic_share, "Share", false, onShare)
                    SelectAction(R.drawable.ic_upload, "Move out", false, { movingOut = true })
                    SelectAction(R.drawable.ic_trash_line, "Delete", false, { asking = true }, danger = true)
                }
            }
        }
    }
    if (info) AlertDialog(
        onDismissRequest = { info = false },
        title = { Text("Locked folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Locked photos and videos are encrypted inside the app, with no backup.")
                Text("Clearing Memoria's data or uninstalling it deletes them.")
            }
        },
        confirmButton = { TextButton({ info = false }) { Text("Got it") } },
    )
    if (movingOut) items.filter { it.id in selected }.let { picked ->
        MoveOutDialog(picked.size, picked.count { it.duration != null }, onCancel = { movingOut = false }) { movingOut = false; onMoveOut() }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Delete these photos?") },
        text = { Text("A locked file is not in the phone's trash. It is gone completely.") },
        confirmButton = { TextButton({ asking = false; onDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
    )
    if (keyLost) VaultKeyLostDialog(onClose = onBack)
}
