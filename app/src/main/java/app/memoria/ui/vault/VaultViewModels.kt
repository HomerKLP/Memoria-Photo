package app.memoria.ui.vault

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.R
import app.memoria.data.PhotosRepository
import app.memoria.data.Tile
import app.memoria.data.VaultItem
import app.memoria.data.VaultKey
import app.memoria.data.VaultStore
import app.memoria.data.canUnlockVault
import app.memoria.data.thumbs
import app.memoria.data.unlockVault
import app.memoria.data.vaultKeyLost
import app.memoria.data.vaultKeys
import app.memoria.data.withClips
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** True while the locked folder is on screen: a lock from elsewhere drops the keys when it is done, unless it is. */
var vaultOpen by mutableStateOf(false)

/** Leaving the folder or the app drops the keys and the locked thumbnails: coming back asks for the phone's lock. */
fun lockVault() {
    vaultKeys = null
    thumbs.snapshot().keys.filter { it.startsWith("-") }.forEach { thumbs.remove(it) }
}

/** The Locked folder's list and actions. */
class LockedViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    var items by mutableStateOf(emptyList<VaultItem>())
        private set
    var loaded by mutableStateOf(false) // the first read is done: the fade starts with the photos in hand
        private set
    var moving by mutableStateOf<VaultJob?>(null) // decrypting back to the gallery
        private set
    var noLock by mutableStateOf(false) // the phone has no screen lock
        private set
    var keyLost by mutableStateOf(false)
        private set
    private var closes = 0

    /** The phone's sheet, then the list. False: the user said no, so the folder closes. */
    suspend fun open(activity: Activity?): Boolean {
        noLock = vaultKeys == null && !canUnlockVault(context)
        if (noLock) return true
        if (vaultKeys == null) vaultKeys = unlockVault(activity ?: return true)
        if (vaultKeys == null) {
            // The sheet said yes and the key did not open: the folder can never open again, so say why
            keyLost = vaultKeyLost
            return keyLost
        }
        withContext(Dispatchers.IO) { VaultStore.sweep(context) }
        load()
        return true
    }

    suspend fun load() {
        if (vaultKeys == null) return
        val before = closes
        val read = runCatching { VaultStore.items(context) }.getOrDefault(emptyList())
        if (vaultKeys == null || closes != before) return // the folder closed meanwhile, and may be open again
        items = read
        loaded = true
    }

    /** The folder left the screen: nothing locked stays in memory. */
    fun close() {
        vaultOpen = false
        closes++
        loaded = false // back here, blank until the list is read again
        lockVault()
        items = emptyList()
    }

    fun moveOut(picked: List<VaultItem>) {
        val job = VaultJob("Moving ${countWord(picked.size, picked.count { it.duration != null })} out", R.drawable.ic_upload)
        moving = job
        viewModelScope.launch {
            runCatching { VaultStore.moveOut(context, picked, progress = { d, t -> job.done = d; job.total = t }, cancelled = { job.cancelled }) }
                .onFailure { AppLog.i(if (job.cancelled) "vault: move out cancelled" else "vault: move out failed: $it") }
            if (moving === job) moving = null
            PhotosRepository.edits.value++
        }
    }

    fun cancelMove() {
        moving?.cancelled = true
        moving = null
    }

    fun delete(picked: List<VaultItem>) {
        viewModelScope.launch {
            runCatching { VaultStore.delete(context, picked) }.onFailure { AppLog.w("vault: delete of ${picked.size} items failed", it) }
            PhotosRepository.edits.value++
        }
    }
}

/**
 * Locking photos: encrypt first, then Android's own confirm for the gallery copies. Cancel takes the encrypted
 * copies back out, so a photo is never in two places and never lost.
 */
class VaultLockViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    private var batch: VaultStore.Batch? = null
    var locking by mutableStateOf<VaultJob?>(null) // encrypting, before Android asks
        private set
    var keyLost by mutableStateOf(false)
        private set

    /** Android's confirm, to show now. */
    var request by mutableStateOf<PendingIntent?>(null)
        private set
    var locked by mutableStateOf(false) // done, until the screen has seen it
        private set

    fun asked() { request = null }

    fun lockedSeen() { locked = false }

    fun keyLostSeen() { keyLost = false }

    fun cancel() {
        locking?.cancelled = true
        locking = null
    }

    fun lock(activity: Activity, tiles: List<Tile>) {
        viewModelScope.launch {
            // Locking asks for nothing: the phone's sheet is for opening the folder, never for locking into it
            if (vaultKeys == null) vaultKeys = runCatching {
                withContext(Dispatchers.IO) { VaultKey.keys(context) ?: if (!VaultKey.exists(context)) VaultKey.create(context) else null }
            }.getOrNull()
            // The first builds' key opened only through the sheet, so a vault made by them still needs it, once
            if (vaultKeys == null) vaultKeys = unlockVault(activity)
            if (vaultKeys == null) {
                // The sheet said yes and the key did not open: the folder can never open, so say it, not nothing
                keyLost = vaultKeyLost
                if (!vaultOpen) lockVault()
                return@launch
            }
            val job = VaultJob("Locking ${countWord(tiles.size, tiles.count { it.duration != null })}", R.drawable.ic_lock)
            locking = job
            var b = runCatching { VaultStore.lock(context, tiles, progress = { d, t -> job.done = d; job.total = t }, cancelled = { job.cancelled }) }
                .onFailure { AppLog.i(if (job.cancelled) "vault: lock cancelled while encrypting" else "vault: lock failed on ${tiles.size} tiles: $it") }
                .getOrNull()
            if (locking === job) locking = null
            // Cancel came after the last chunk: the copies are listed, so take them back out before Android asks
            if (b != null && job.cancelled) {
                runCatching { VaultStore.undo(context, b) }
                AppLog.i("vault: lock cancelled, took ${b.items.size} copies back out")
                b = null
            }
            if (b != null) {
                batch = b
                // a motion photo's clip copy goes too: the locked JPEG holds the same clip
                request = MediaStore.createDeleteRequest(context.contentResolver, withClips(context, b.tiles))
            } else if (!vaultOpen) lockVault()
        }
    }

    fun answered(ok: Boolean) {
        // Android ended the app while it asked: the batch is gone, but the keys must not stay
        val b = batch ?: run { if (!vaultOpen) lockVault(); return }
        batch = null
        viewModelScope.launch {
            if (ok) {
                runCatching { VaultStore.commit(context, b) }
                PhotosRepository.forget(b.tiles.map { it.id }.toSet())
                locked = true
                AppLog.i("vault: locked ${b.items.size} items")
            } else {
                runCatching { VaultStore.undo(context, b) }
                AppLog.i("vault: lock cancelled, took ${b.items.size} copies back out")
            }
            if (!vaultOpen) lockVault()
            PhotosRepository.edits.value++
        }
    }
}
