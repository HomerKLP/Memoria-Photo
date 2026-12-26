package app.memoria.data

import android.content.Context
import android.os.SystemClock
import androidx.room.withTransaction
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.memoria.AppLog
import app.memoria.IndexWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Base and start time of the current index run, so the UI can show a progress bar and time left. */
object IndexProgress {
    private fun prefs(context: Context) = context.getSharedPreferences("index", Context.MODE_PRIVATE)
    fun start(context: Context, base: Int) {
        IndexSpeed.clear()
        prefs(context).edit().putInt("base", base).putLong("started", System.currentTimeMillis()).putBoolean("paused", false).remove("cooling").apply()
    }
    fun base(context: Context) = prefs(context).getInt("base", 0)
    fun startedAt(context: Context) = prefs(context).getLong("started", 0L)
    fun paused(context: Context) = prefs(context).getBoolean("paused", false)
    fun setPaused(context: Context, paused: Boolean) = prefs(context).edit().putBoolean("paused", paused).apply()
    fun testOnly(context: Context) = prefs(context).getBoolean("testOnly", false)
    fun setTestOnly(context: Context, testOnly: Boolean) = prefs(context).edit().putBoolean("testOnly", testOnly).apply()
    /** Scan mode: on is Adaptive (waits when the phone is hot), off is Fast (no waits from the app). */
    fun coolWhenHot(context: Context) = prefs(context).getBoolean("coolWhenHot", true)
    fun setCoolWhenHot(context: Context, on: Boolean) = prefs(context).edit().putBoolean("coolWhenHot", on).apply()
    /** Set by the run while it waits for a hot phone to cool; the Scan row says so. */
    fun cooling(context: Context) = prefs(context).getBoolean("cooling", false)
    fun setCooling(context: Context, on: Boolean) = prefs(context).edit().putBoolean("cooling", on).apply()
    /** Albums (MediaStore bucket ids) left out of the index. */
    fun skipped(context: Context): Set<Long> = prefs(context).getStringSet("skipped", null).orEmpty().map { it.toLong() }.toSet()
    fun setSkipped(context: Context, bucket: Long, on: Boolean) {
        val ids = skipped(context).map { "$it" }.toSet()
        prefs(context).edit().putStringSet("skipped", if (on) ids + "$bucket" else ids - "$bucket").apply()
        AppLog.i("albums: album $bucket ${if (on) "not indexed" else "indexed again"}")
    }
    /** When the last run ended, for Dev tools; 0 before the first one. */
    fun lastAt(context: Context) = prefs(context).getLong("last", 0L)
    /** Done: clears the run's base and start time, keeps the paused and scope flags. */
    fun finish(context: Context) {
        IndexSpeed.clear()
        prefs(context).edit().remove("base").remove("started").remove("cooling").putLong("last", System.currentTimeMillis()).apply()
    }
}

/** Starts, pauses and resumes the index work. Pausing cancels the worker; already-saved photos are skipped on resume. */
object IndexControl {
    private const val WORK = "index"
    fun start(context: Context, testOnly: Boolean, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        IndexProgress.setTestOnly(context, testOnly)
        IndexProgress.setPaused(context, false)
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK, policy,
            OneTimeWorkRequestBuilder<IndexWorker>().setInputData(workDataOf("testOnly" to testOnly)).build(),
        )
    }
    fun pause(context: Context) {
        IndexProgress.setPaused(context, true)
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }
    fun resume(context: Context) = start(context, IndexProgress.testOnly(context))

    /** Leaves an album out of the index, or takes it back. A run lists the photos once at its start, so a going one starts over. */
    fun skip(context: Context, bucket: Long, on: Boolean) {
        IndexProgress.setSkipped(context, bucket, on)
        val runs = WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK)
        runs.addListener({ if (!IndexProgress.paused(context) && runs.get().any { !it.state.isFinished }) resume(context) }, Dispatchers.IO.asExecutor())
    }

    /**
     * Deletes all faces, people and names, then scans every photo again. NonCancellable and one transaction: a Back halfway
     * never leaves photos marked done with no faces, or the index paused.
     */
    suspend fun findFacesAgain(context: Context) = withContext(Dispatchers.IO + NonCancellable) {
        pause(context)
        val db = Db.get(context)
        val dao = db.index()
        db.withTransaction {
            dao.clearFaces(); dao.clearAnswers(); dao.clearMerges(); dao.clearPhotos(); dao.clearBoxes(); dao.clearClusters(); dao.deletePeople(); dao.clearPersonIds()
        }
        IndexProgress.finish(context)
        start(context, testOnly = false)
        AppLog.i("index: find faces again, all faces and people deleted")
    }
}

/** Goes up after each savePeople and each fix in the viewer, so Library and People reload. */
val peopleSaved = MutableStateFlow(0)

/** Goes up when a run saved new clusters, so the Photos grid reads them again. */
val clustersSaved = MutableStateFlow(0)

/** The last two minutes of a run: "time left" follows them, so a locked phone or one slow photo does not inflate it. */
internal object IndexSpeed {
    private const val WINDOW = 120_000L
    private val samples = ArrayDeque<Pair<Long, Int>>() // monotonic ms, photos done

    @Synchronized fun clear() = samples.clear()

    /** A photo finished. [now] is a parameter so a test can move the clock. */
    @Synchronized fun add(done: Int, now: Long = SystemClock.elapsedRealtime()) {
        // a stalled run (locked phone, doze) has no recent speed: its old samples would read as slow work
        if (samples.lastOrNull()?.let { now - it.first > WINDOW } == true) samples.clear()
        samples.addLast(now to done)
        while (samples.size > 2 && now - samples.first().first > WINDOW) samples.removeFirst()
    }

    /** Ms per photo over the window, or null when it holds too little progress. */
    @Synchronized fun msPerPhoto(): Double? {
        val first = samples.firstOrNull() ?: return null
        val last = samples.last()
        val photos = last.second - first.second
        val ms = last.first - first.first
        return if (photos <= 0 || ms <= 0) null else ms.toDouble() / photos
    }
}

/** Rough time left: photos left times the recent ms per photo, or the run's average until the window has two samples. */
fun etaMillis(started: Long, done: Int, total: Int): Long? {
    if (started <= 0L || done <= 0 || total <= done) return null
    val per = IndexSpeed.msPerPhoto() ?: (System.currentTimeMillis() - started).toDouble() / done
    return (per * (total - done)).toLong()
}

fun formatEta(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(1)
    return when {
        s < 60 -> "${s}s left"
        s < 3600 -> "${s / 60}m left"
        else -> "${s / 3600}h ${(s % 3600) / 60}m left"
    }
}
