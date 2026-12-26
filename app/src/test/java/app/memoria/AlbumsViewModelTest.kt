package app.memoria

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.memoria.data.IndexProgress
import app.memoria.ui.albums.AlbumsViewModel
import java.util.UUID
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Stands in for a long scan: runs until something cancels it. */
class EndlessWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = awaitCancellation()
}

@RunWith(AndroidJUnit4::class)
class AlbumsViewModelTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val work get() = WorkManager.getInstance(app)

    @Before fun workManager() { runCatching { WorkManager.initialize(app, Configuration.Builder().build()) } }

    @After fun clear() {
        work.cancelUniqueWork("index").result.get()
        IndexProgress.setSkipped(app, 7, false)
    }

    private fun until(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!check()) {
            assertTrue(what, System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }

    private fun runningScan(): UUID {
        val scan = OneTimeWorkRequestBuilder<EndlessWorker>().build()
        work.enqueueUniqueWork("index", ExistingWorkPolicy.REPLACE, scan).result.get()
        until("the first scan did not start") { work.getWorkInfoById(scan.id).get()?.state == WorkInfo.State.RUNNING }
        return scan.id
    }

    // a run lists the library once at its start, so only a new run sees the change
    @Test fun skippingOrUnskippingAFolder_restartsARunningScan() {
        val model = AlbumsViewModel(app)
        for (on in listOf(true, false)) {
            val old = runningScan()
            model.skip(7, on)
            until("skip = $on: the old scan still runs") {
                val runs = work.getWorkInfosForUniqueWork("index").get()
                runs.isNotEmpty() && runs.none { it.id == old }
            }
        }
    }
}
