package app.memoria

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.memoria.data.Tile
import app.memoria.data.tilePx
import app.memoria.data.timeline
import app.memoria.data.warmThumbs

/**
 * Makes the grid tiles of the whole library in the background, newest first, so a screen opens on saved tiles, not grey ones.
 * Tiles already saved are skipped, so a run that Android stopped goes on where it was.
 */
class ThumbWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val tiles = runCatching { timeline(applicationContext).filterIsInstance<Tile>() }.onFailure { AppLog.i("thumbs: no list, $it") }.getOrDefault(emptyList())
        warmThumbs(applicationContext, tiles, tilePx(applicationContext))
        return Result.success() // never retry: a stopped run goes on by itself, and a finished one has nothing left
    }

    companion object {
        /** Starts a run now, also when one is going or waiting (Android delays a stopped run): saved tiles are skipped, so a restart is cheap. Called when the app opens. */
        fun start(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "thumbs", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ThumbWorker>().setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build(),
            )
        }
    }
}
