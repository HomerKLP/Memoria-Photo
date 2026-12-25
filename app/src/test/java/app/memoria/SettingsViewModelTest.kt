package app.memoria

import android.app.Application
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.WorkManager
import app.memoria.data.Db
import app.memoria.data.PeopleRepository
import app.memoria.data.PersonRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.ui.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class SettingsViewModelTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val dao = Db.get(app).index()

    @Before fun workManager() { runCatching { WorkManager.initialize(app, Configuration.Builder().build()) } }

    @After fun clear() = runBlocking(Dispatchers.IO) { Db.get(app).clearAllTables() }

    private fun until(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!check()) {
            assertTrue("timed out", System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    @Test fun findFacesAgain_deletesPeopleAndPhotos_andTheHiddenRowFollows() {
        runBlocking {
            dao.insert(PhotoRow(1, "DCIM/Camera/1.jpg", PhotoKind.camera), emptyList())
            dao.insertPerson(PersonRow(1, 1, name = "Dana", hidden = true))
        }
        val model = SettingsViewModel(app)
        model.load()
        until { PeopleRepository.hiddenCount.value == 1 }

        model.findFacesAgain()
        until { PeopleRepository.hiddenCount.value == 0 }
        assertEquals(0, runBlocking { dao.people().size + dao.photoIds().size })
    }
}
