package app.memoria.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Images.Media
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import app.memoria.ml.Models
import app.memoria.ml.ObjectDetector
import app.memoria.ml.Tagger
import app.memoria.ml.objectsFiles
import app.memoria.ml.taggerFile
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground auto-index: when the app opens, or photos or videos change while it is open, start an index run
 * if there is work. The worker skips photos it has seen, so a run only does the new ones.
 *
 * No background start (that needs the battery exemption), so the watcher lives only while the App
 * composable is up and the app is at least STARTED.
 */
object AutoIndex {
    /** A photo or video changed after the last run listed the library. The run clears it; a run that ends with it set gets a check. */
    val missed = AtomicBoolean(false)
}

/** Watches MediaStore and the index run, and starts a run when there is work. Close it to stop watching (the App composable does, on dispose). */
fun watchNewPhotos(context: Context, lifecycle: Lifecycle): Closeable {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // conflated: a burst of changes (an import fires hundreds) makes one check at a time
    val kick = Channel<Unit>(Channel.CONFLATED)
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            AutoIndex.missed.set(true)
            kick.trySend(Unit)
        }
    }
    scope.launch {
        // only while the app is open, so nothing wakes the phone in the background
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            context.contentResolver.registerContentObserver(Media.EXTERNAL_CONTENT_URI, true, observer)
            context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
            try {
                // photos taken while the app was closed fire no change here, so each open checks once
                kick.trySend(Unit)
                var busy = false
                launch {
                    WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow("index").collect { runs ->
                        busy = runs.any { !it.state.isFinished }
                        // a run lists the library once at its start, so a change after that waits for the run to end
                        if (!busy && AutoIndex.missed.get()) kick.trySend(Unit)
                    }
                }
                launch {
                    // models that just finished downloading count as a change, so face search starts by itself
                    while (isActive) { delay(1000); if (Models.settle(context)) kick.trySend(Unit) }
                }
                while (true) {
                    kick.receive()
                    // a going or queued run sees this change, or the collector above checks again when it ends
                    if (busy || IndexProgress.paused(context) || !canReadPhotos(context) || !modelsReady(context)) continue
                    // KEEP: a run that started since the check above goes on
                    if (changedPhotos(context) > 0) IndexControl.start(context, testOnly = false, ExistingWorkPolicy.KEEP)
                }
            } finally {
                context.contentResolver.unregisterContentObserver(observer)
            }
        }
    }
    return Closeable { scope.cancel() }
}

private fun canReadPhotos(context: Context): Boolean {
    return context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
}

fun modelsReady(context: Context) =
    listOf("detector_raw", "recognizer", "quality").all { Models.present(File(File(context.getExternalFilesDir(null), "models"), "$it.tflite")) }

/** The work a run would do ([indexPlan], like the worker), plus photos and videos with no GPS read yet, plus 1 when the clusters are out of date and 1 when the town list is new. Videos count too, so a new video starts its own run. */
private suspend fun changedPhotos(context: Context): Int {
    val dao = Db.get(context).index()
    // a model that won't load (IndexWorker marks it) would start an empty run on every open
    val broken = context.getSharedPreferences("index", Context.MODE_PRIVATE).getStringSet("brokenModels", null).orEmpty()
    val tagging = modelsUsable(listOf(taggerFile(context)), broken)
    val plan = indexPlan(
        libraryPhotos(context) + libraryVideos(context), dao.photoIds().toHashSet(), dao.taggedIds(Tagger.VERSION).toHashSet(), dao.boxedIds(ObjectDetector.VERSION).toHashSet(),
        tagging = tagging, boxing = modelsUsable(objectsFiles(context), broken),
    )
    val clusters = if (tagging && clustersStale(context)) 1 else 0 // no vectors, nothing to cluster
    val towns = if (context.getSharedPreferences("index", Context.MODE_PRIVATE).getInt("towns", 0) != TOWNS_VERSION) 1 else 0
    return plan.gone.size + plan.todo.size + plan.catchUp.size + dao.unplaced().size + dao.unplacedVideos().size + clusters + towns
}
