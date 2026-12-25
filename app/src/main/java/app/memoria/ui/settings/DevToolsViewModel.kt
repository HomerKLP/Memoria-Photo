package app.memoria.ui.settings

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.memoria.AppLog
import app.memoria.data.Db
import app.memoria.data.IndexControl
import app.memoria.data.IndexProgress
import app.memoria.data.MediaCheckState
import app.memoria.data.checkMedia
import app.memoria.ml.Face
import app.memoria.ml.FacePipeline
import app.memoria.ml.Letterbox
import app.memoria.ml.Models
import app.memoria.ml.ObjectDetector
import app.memoria.ml.PERSON
import app.memoria.ml.PetVectors
import app.memoria.ml.Tagger
import app.memoria.ml.Thermal
import app.memoria.ml.loadPhoto
import app.memoria.ml.objectsFiles
import app.memoria.ml.taggerFile
import com.google.ai.edge.litert.Accelerator
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Dev tools (debug builds only): the model runs, the media check, and the live heat and log. */
class DevToolsViewModel(app: Application, private val dir: File) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    val indexing = WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow("index").map { work -> work.any { it.state == WorkInfo.State.RUNNING } }
    var busy by mutableStateOf(false)
        private set
    var numbers by mutableStateOf<DevNumbers?>(null)
        private set
    var models by mutableLongStateOf(Models.TOTAL) // bytes of model files on the phone
        private set
    var lastIndex by mutableStateOf(readLastIndex())
        private set
    var heat by mutableStateOf("")
        private set
    var log by mutableStateOf("")
        private set
    var preview by mutableStateOf<Pair<Bitmap, List<Face>>?>(null)
        private set
    var media by mutableStateOf<MediaCheckState?>(null)
        private set

    init {
        viewModelScope.launch { Models.changed.collect { models = withContext(Dispatchers.IO) { Models.status(context).second } } }
    }

    /** Read when a run starts or ends, not on every photo. */
    suspend fun load() {
        lastIndex = readLastIndex()
        numbers = withContext(Dispatchers.IO) { devNumbers(Db.get(context).index()) }
    }

    /** Battery temperature, the system level and its headroom, and the log's last lines, every second while the screen is open. */
    suspend fun watch() {
        while (true) {
            heat = Thermal.readout(context)
            log = withContext(Dispatchers.IO) { AppLog.tail() }
            delay(1000)
        }
    }

    fun run(on: Accelerator) = work {
        try {
            runTest(context, dir, on, { AppLog.i("dev: $it") }) { preview = it }
        } catch (e: Exception) {
            AppLog.w("dev: run failed", e)
        }
    }

    fun deleteModels() { viewModelScope.launch(Dispatchers.IO) { Models.delete(context); AppLog.i("dev: models deleted") } }

    fun indexTestFolder(allowed: Boolean) = if (allowed) IndexControl.start(context, testOnly = true) else AppLog.i("dev: no photo permission")

    fun checkMediaFiles() = work {
        try {
            val dir = File(context.getExternalFilesDir(null), "media")
            if (!File(dir, "media.tsv").exists()) {
                media = MediaCheckState(error = "No media.tsv, run make push-media")
            } else {
                val report = checkMedia(context, dir) { done, total -> media = MediaCheckState(done, total) }
                media = MediaCheckState(report.files.size, report.files.size, report)
                AppLog.i("dev: media check ${report.passed} of ${report.files.size} fine, ${report.failed} failed, ${report.skipped} skipped in ${report.millis / 1000} s")
            }
        } catch (e: Exception) {
            media = MediaCheckState(error = "Check failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun work(block: suspend () -> Unit) {
        busy = true
        viewModelScope.launch(Dispatchers.Default) { block(); busy = false }
    }

    private fun readLastIndex() = IndexProgress.lastAt(getApplication()).takeIf { it > 0 }
        ?.let { DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: "never"
}

/**
 * Runs models from <app files>/models on photos in <app files>/test, writes results_cpu/gpu.json, tags_*.json when tagger.tflite is
 * there, objects_*.json when objects.tflite and pets.tflite are.
 */
fun runTest(context: Context, dir: File, on: Accelerator, log: (String) -> Unit, show: (Pair<Bitmap, List<Face>>) -> Unit) {
    val mode = on.name.lowercase()
    var t = System.nanoTime()
    val ms = { (System.nanoTime() - t) / 1_000_000.0 }
    val pipeline = FacePipeline(context, listOf(on))
    log("$mode: models loaded in %.0f ms".format(ms()))
    t = System.nanoTime()
    val tagger = if (!Models.present(taggerFile(context))) null else Tagger(context, listOf(on))
    if (tagger != null) log("$mode: tagger loaded in %.0f ms".format(ms()))
    t = System.nanoTime()
    val objects = if (!Models.present(objectsFiles(context)[0])) null else ObjectDetector(context, listOf(on))
    val pets = if (objects == null || !Models.present(objectsFiles(context)[1])) null else PetVectors(context, listOf(on))
    if (pets != null) log("$mode: objects and pets loaded in %.0f ms".format(ms()))
    val photos = dir.walk().filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }.sorted().toList()
    val results = JSONObject()
    var decode = 0.0; var detect = 0.0; var embed = 0.0; var faces = 0; var most = -1
    val tags = JSONObject()
    var resize = 0.0; var tag = 0.0
    val boxes = JSONObject()
    var small = 0.0; var detectObjects = 0.0; var embedPets = 0.0; var petCount = 0
    pets.use { objects.use { tagger.use { pipeline.use {
        for ((i, file) in photos.withIndex()) {
            t = System.nanoTime(); val image = loadPhoto(ImageDecoder.createSource(file)); decode += ms()
            t = System.nanoTime(); val found = pipeline.detect(Letterbox(image)); detect += ms()
            t = System.nanoTime(); found.forEach { pipeline.embed(image, it) }; embed += ms()
            faces += found.size
            if (tagger != null) {
                t = System.nanoTime(); val input = tagger.input(image); resize += ms()
                t = System.nanoTime(); tags.put(file.relativeTo(dir).path, JSONArray(tagger.vector(input).toList())); tag += ms()
            }
            if (objects != null && pets != null) {
                // the index's way: the 640 decode, one letterbox, pets cut from the same decode
                t = System.nanoTime(); val image640 = loadPhoto(ImageDecoder.createSource(file), 640); small += ms()
                t = System.nanoTime(); val found640 = objects.detect(Letterbox(image640)); detectObjects += ms()
                boxes.put(file.relativeTo(dir).path, JSONObject().put("size", JSONArray(listOf(image640.width, image640.height))).put("boxes", JSONArray(found640.map { b ->
                    val row = JSONObject().put("c", b.cls).put("s", b.score.toDouble()).put("box", JSONArray(b.box.toList()))
                    if (b.cls != PERSON && b.score >= 0.7f) {
                        t = System.nanoTime(); row.put("vec", JSONArray(pets.vector(image640, b.box).toList())); embedPets += ms()
                        petCount++
                    }
                    row
                })))
            }
            results.put(file.relativeTo(dir).path, JSONArray(found.map { f ->
                JSONObject().put("box", JSONArray(f.box.toList())).put("score", f.score.toDouble())
                    .put("lm", JSONArray(f.landmarks.toList())).put("vec", JSONArray(f.vector!!.toList())).put("q", f.quality!!.toDouble())
            }))
            if (found.size > most) {
                most = found.size
                val s = 1024f / maxOf(image.width, image.height)
                show(Bitmap.createScaledBitmap(image, (image.width * s).toInt(), (image.height * s).toInt(), true) to
                    found.map { Face(FloatArray(4) { k -> it.box[k] * s }, it.score, it.landmarks) })
            }
            if (i % 20 == 19) log("${i + 1}/${photos.size}")
        }
    } } } }
    File(dir.parentFile, "results_$mode.json").writeText(results.toString())
    val n = photos.size.coerceAtLeast(1)
    log("$mode: ${photos.size} photos, $faces faces. Per photo: decode %.0f ms, detect %.0f ms. Per face: embed %.0f ms".format(decode / n, detect / n, embed / faces.coerceAtLeast(1)))
    if (tagger != null) {
        File(dir.parentFile, "tags_$mode.json").writeText(tags.toString())
        log("$mode tagger: per photo resize %.0f ms, model %.0f ms".format(resize / n, tag / n))
    }
    if (pets != null) {
        File(dir.parentFile, "objects_$mode.json").writeText(boxes.toString())
        log("$mode objects: per photo 640 decode %.0f ms, YOLO26 %.0f ms. Per pet: DINOv2 %.0f ms ($petCount pets)".format(small / n, detectObjects / n, embedPets / petCount.coerceAtLeast(1)))
    }
}
