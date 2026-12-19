package app.memoria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelsTest {

    @Test fun downloadBumpsChangedAndMarksStatusDownloading() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val before = Models.changed.value
        Models.download(context)
        val afterDownload = Models.changed.value
        assertNotEquals(before, afterDownload)
        assertEquals(Models.Status.Downloading, Models.status(context).first)
        Models.cancel(context)
        assertEquals(Models.Status.Stopped, Models.status(context).first)
        assertNotEquals(afterDownload, Models.changed.value)
    }

    @Test fun sha256MatchesTheHashOfTheFile() {
        val file = File(Files.createTempDirectory("models").toFile(), "x.tflite.part").apply { writeText("abc") }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Models.sha256(file))
        file.writeText("abd")
        assertNotEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Models.sha256(file))
        val empty = File(file.parent, "empty").apply { createNewFile() }
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Models.sha256(empty))
        assertNull(Models.sha256(File(file.parent, "missing")))
    }
}
