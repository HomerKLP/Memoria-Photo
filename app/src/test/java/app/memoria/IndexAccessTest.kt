package app.memoria

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.memoria.data.Db
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** A run without photo access must forget nothing. */
@RunWith(AndroidJUnit4::class)
class IndexAccessTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun rowsAfterARun(): List<Long> = runBlocking {
        val dao = Db.get(app).index()
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera), emptyList())
        runCatching { WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
        val work = WorkManager.getInstance(app)
        val request = OneTimeWorkRequestBuilder<IndexWorker>().build()
        work.enqueue(request).result.get()
        val end = System.currentTimeMillis() + 20_000
        while (!work.getWorkInfoById(request.id).get()!!.state.isFinished) {
            check(System.currentTimeMillis() < end) { "the run did not finish" }
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        dao.photoIds()
    }

    @Test fun noPhotoAccess_keepsTheIndex() = assertEquals(listOf(1L), rowsAfterARun())
}
