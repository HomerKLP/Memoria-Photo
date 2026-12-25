package app.memoria.ui.settings

import android.app.Application
import android.os.PowerManager
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.memoria.AppLog
import app.memoria.BuildConfig
import app.memoria.Updates
import app.memoria.data.Db
import app.memoria.data.IndexControl
import app.memoria.data.IndexProgress
import app.memoria.data.PeopleRepository
import app.memoria.data.PhotosRepository
import app.memoria.ml.Models
import app.memoria.ml.ObjectDetector
import app.memoria.ml.Tagger
import app.memoria.ml.objectsFiles
import app.memoria.ml.taggerFile
import app.memoria.ui.common.pollWhile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings: the index run, the models, updates and Android's two permissions. */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()

    /** Null: still counting. */
    val hidden: StateFlow<Int?> get() = PeopleRepository.hiddenCount
    val total: StateFlow<Int?> get() = PhotosRepository.count
    val indexing = WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow("index").map { work -> work.any { it.state == WorkInfo.State.RUNNING } }

    var coolWhenHot by mutableStateOf(IndexProgress.coolWhenHot(app))
        private set
    var cooling by mutableStateOf(false)
        private set
    var allowed by mutableStateOf(backgroundAllowed()) // Android lets the index run in the background
        private set
    var media by mutableStateOf(MediaStore.canManageMedia(app))
        private set
    var models by mutableStateOf(Models.status(app)) // and the bytes downloaded
        private set
    var update by mutableStateOf(readUpdate())
        private set
    var autoUpdate by mutableStateOf(Updates.auto(app))
        private set

    // the run writes these: read again on each draw
    val paused get() = IndexProgress.paused(context)
    val startedAt get() = IndexProgress.startedAt(context)
    val base get() = IndexProgress.base(context)
    val skipped get() = IndexProgress.skipped(context).size

    /** Photos done. Asked on each open: which models are on the phone decides what counts as done. */
    fun indexed(): Flow<Int> = Db.get(context).index()
        .doneCount(Models.present(taggerFile(context)), Tagger.VERSION, objectsFiles(context).all { Models.present(it) }, ObjectDetector.VERSION)

    /** Settings opened, or a page over it closed. */
    fun load() {
        allowed = backgroundAllowed()
        media = MediaStore.canManageMedia(context)
        viewModelScope.launch { PeopleRepository.loadHiddenCount(context) }
        if (update.status == Updates.Status.Checking) return
        update = readUpdate()
        // the daily worker may be a day away, and the row then shows the version found before
        if (BuildConfig.UPDATER_ENABLED && update.status == Updates.Status.UpToDate && Updates.stale(update.checkedAt)) checkUpdate()
    }

    fun loadTotal() { viewModelScope.launch { PhotosRepository.loadCount(context) } }

    /** The run sets it: the Scan row says why it waits. A pref, so a 1 s poll is enough while a run is [on]. */
    suspend fun watchCooling(on: Boolean) = pollWhile(watch = { on }, read = { IndexProgress.cooling(context) }) { cooling = it }

    /** Reads the models again, and once a second while a download runs. */
    suspend fun watchModels() = pollWhile(
        watch = { it.first == Models.Status.Downloading },
        read = { withContext(Dispatchers.IO) { Models.status(context) } },
    ) { models = it }

    suspend fun watchUpdate() {
        while (update.status == Updates.Status.Downloading) { delay(1000); update = withContext(Dispatchers.IO) { Updates.status(context) } }
    }

    fun setCool(on: Boolean) {
        coolWhenHot = on
        IndexProgress.setCoolWhenHot(context, on) // a run that is on now reads it for the next photo
        AppLog.i("settings: scan mode ${if (on) "adaptive" else "fast"}")
    }

    fun pauseIndex() { IndexControl.pause(context); AppLog.i("index: paused") }

    fun resumeIndex() { IndexControl.resume(context); AppLog.i("index: resumed") }

    fun findFacesAgain() {
        viewModelScope.launch {
            IndexControl.findFacesAgain(context)
            PeopleRepository.loadHiddenCount(context)
        }
    }

    fun downloadModels() { Models.download(context); models = Models.status(context) }

    fun cancelModels() { Models.cancel(context); models = Models.status(context) }

    /** Back from Android's battery page. */
    fun batteryAnswered() {
        allowed = backgroundAllowed()
        AppLog.i("settings: background work ${if (allowed) "allowed" else "not allowed"}")
    }

    /** Back from Android's media management page. */
    fun mediaAnswered() {
        media = MediaStore.canManageMedia(context)
        AppLog.i("settings: media management ${if (media) "on" else "off"}")
    }

    fun checkUpdate() {
        viewModelScope.launch {
            update = update.copy(status = Updates.Status.Checking)
            val ok = Updates.check(context, notify = false)
            // a failed check keeps a version found before
            update = Updates.status(context).let { if (!ok && it.status == Updates.Status.UpToDate) it.copy(status = Updates.Status.Failed) else it }
        }
    }

    fun downloadUpdate() {
        viewModelScope.launch {
            update = update.copy(status = Updates.Status.Checking)
            Updates.download(context)
            update = Updates.status(context)
        }
    }

    fun cancelUpdate() { Updates.cancel(context); update = Updates.status(context) }

    fun setAuto(on: Boolean) { autoUpdate = on; Updates.setAuto(context, on) }

    private fun backgroundAllowed() = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    private fun readUpdate() = if (BuildConfig.UPDATER_ENABLED) Updates.status(context) else Updates.State(Updates.Status.UpToDate)
}
