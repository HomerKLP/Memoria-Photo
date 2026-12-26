package app.memoria

import android.app.Application
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.VaultKeys
import app.memoria.data.VaultStore
import app.memoria.data.vaultKeys
import app.memoria.ui.vault.LockedViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class LockedViewModelTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application

    @Before fun emptyVault() { VaultStore.dir(app).run { deleteRecursively(); mkdirs() } }

    @After fun clear() {
        vaultKeys = null
        VaultStore.dir(app).deleteRecursively()
    }

    // The main looper is paused, so the read's answer waits until the folder is closed and unlocked again
    @Test fun readFromBeforeTheClose_doesNotWriteAfterTheReturn() {
        val keys = VaultKeys(VaultKeys.random())
        val model = LockedViewModel(app)
        vaultKeys = keys
        val read = CoroutineScope(Dispatchers.Main.immediate).launch { model.load() }

        model.close()
        vaultKeys = keys

        val end = System.currentTimeMillis() + 10_000
        while (!read.isCompleted) {
            assertTrue("the read did not end", System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertFalse(model.loaded)
    }
}
