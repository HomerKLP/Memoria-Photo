package app.memoria

import android.Manifest
import android.content.pm.PackageManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Images.Media
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.memoria.data.AutoIndex
import app.memoria.data.Db
import app.memoria.data.FaceRow
import app.memoria.data.IndexProgress
import app.memoria.data.IndexSpeed
import app.memoria.data.MediaPhoto
import app.memoria.data.ObjectBoxRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.PhotoVectorRow
import app.memoria.data.TOWNS_VERSION
import app.memoria.data.Towns
import app.memoria.data.retown
import app.memoria.data.etaMillis
import app.memoria.data.formatEta
import app.memoria.data.indexPlan
import app.memoria.data.kindAndGps
import app.memoria.data.libraryPhotos
import app.memoria.data.libraryVideos
import app.memoria.data.modelStamp
import app.memoria.data.peopleSaved
import app.memoria.data.peopleStamp
import app.memoria.data.photoGps
import app.memoria.data.regroup
import app.memoria.data.testPhotos
import app.memoria.data.updateClusters
import app.memoria.ml.FacePipeline
import app.memoria.ml.GROUPING_VERSION
import app.memoria.ml.Letterbox
import app.memoria.ml.Models
import app.memoria.ml.ObjectBox
import app.memoria.ml.ObjectDetector
import app.memoria.ml.PERSON
import app.memoria.ml.PetVectors
import app.memoria.ml.Step
import app.memoria.ml.StepTimes
import app.memoria.ml.Tagger
import app.memoria.ml.Thermal
import app.memoria.ml.averageLinkage
import app.memoria.ml.faceThumb
import app.memoria.ml.inPerson
import app.memoria.ml.loadPhoto
import app.memoria.ml.objectsFiles
import app.memoria.ml.taggerFile
import app.memoria.ui.viewer.iso6709
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Adaptive scan: the pause between photos on a warm phone, and how often a hot one is checked (so a switch to Fast wakes it). */
private const val WARM_PAUSE_MS = 250L
private const val COOL_POLL_MS = 1_000L

/** Waits while a hot run stays in Adaptive mode: ends when the phone is Cool, the run is stopped, or the user switches to Fast. */
internal suspend fun waitWhileHot(
    context: Context,
    step: () -> Thermal.Step,
    stopped: () -> Boolean,
    pause: suspend (Long) -> Unit,
) {
    IndexProgress.setCooling(context, true)
    AppLog.i("cooling · ${Thermal.describe(context)}")
    while (IndexProgress.coolWhenHot(context) && step() != Thermal.Step.Cool && !stopped()) pause(COOL_POLL_MS)
    IndexProgress.setCooling(context, false)
}

/** A photo read ahead on the helper thread: its kind, the 640 px decode the models start from, and its town (0: no GPS). A skipped photo has no decode. */
private class Prepared(
    val kind: PhotoKind, val uri: Uri?, val small: Bitmap?, val width: Int, val height: Int,
    val lat: Double?, val lon: Double?, val townId: Int, val town: String?,
)

/** The slow CPU part of one photo (HEIC decodes in ~130 ms), so the worker can do it for the next photo while the models run on this one. */
private fun prepare(context: Context, photo: MediaPhoto, towns: Towns, tagging: Boolean): Prepared {
    val uri = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, photo.id)
    val (kind, gps) = kindAndGps(context, photo, uri)
    val t = gps?.let { towns.nearest(it.first, it.second) }
    val townId = t?.let { towns.id[it] } ?: 0
    val town = t?.let { towns.name[it] }
    if (kind == PhotoKind.skip) {
        // only the tagger reads a skipped photo; an unreadable one stays skipped
        val small = if (!tagging) null else runCatching { loadPhoto(context.contentResolver, uri, 640) }.onFailure { AppLog.w("tag ${photo.id}", it) }.getOrNull()
        return Prepared(kind, null, small, 0, 0, gps?.first, gps?.second, townId, town)
    }
    var w = 0
    var h = 0
    val small = loadPhoto(context.contentResolver, uri, 640) { pw, ph -> w = pw; h = ph }
    return Prepared(kind, uri, small, w, h, gps?.first, gps?.second, townId, town)
}

/** A face or a pet found in one video frame: it joins a track by its [vector] and keeps the best frame's [box], score, [quality] and thumb. */
private class Tracked(val t: Long, val box: FloatArray, val score: Float, val quality: Float, val vector: FloatArray, val thumb: ByteArray)

/** A frame size for `getScaledFrameAtTime`: the long side 640, the other side scaled to match. */
private fun frameSize(w: Int, h: Int): Pair<Int, Int> = when {
    w <= 0 || h <= 0 -> 640 to 640
    w >= h -> 640 to max(1, (640f * h / w).roundToInt())
    else -> max(1, (640f * w / h).roundToInt()) to 640
}

/** A video's frames for the index: up to 10 keyframes with their time in ms, the long side 640, and the video's own long side. */
internal class VideoFrames(val frames: List<Pair<Long, Bitmap>>, val side: Int)

/** The slow part of a video (~156 ms a frame), so the helper thread grabs the next video's frames while the models run on this one. */
internal fun videoFrames(context: Context, video: MediaPhoto): VideoFrames = MediaMetadataRetriever().use { mmr ->
    mmr.setDataSource(context, ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video.id))
    val length = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    val vw = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: video.width
    val vh = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: video.height
    val rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    val (dstW, dstH) = frameSize(if (rot % 180 == 0) vw else vh, if (rot % 180 == 0) vh else vw)
    val step = max(3000L, length / 10) // a 30 s video: every 3 s; a 2 min one: every 12 s
    val times = if (length <= 0) listOf(0L) else (0 until 10).map { it * step }.filter { it < length }
    // a keyframe, like the bench's --every fallback: seeking to the exact frame is slower and can fail near the end
    val frames = times.mapNotNull { t -> mmr.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, dstW, dstH)?.let { t to it } }
    VideoFrames(frames, max(vw, vh))
}

/** A video's faces and pets from its [v] frames: one row per track. */
internal fun videoTracks(id: Long, v: VideoFrames, pipeline: FacePipeline, objects: Pair<ObjectDetector, PetVectors>?): List<FaceRow> {
    val faces = mutableListOf<Tracked>()
    val pets = mutableListOf<Tracked>()
    var k = 1f
    for ((t, frame) in v.frames) {
        k = if (v.side > 0) v.side.toFloat() / max(frame.width, frame.height) else 1f
        val lb = Letterbox(frame)
        val boxes = objects?.first?.detect(lb).orEmpty()
        val people = boxes.filter { it.cls == PERSON }.map { it.box }
        if (objects != null) pets += boxes.filter { it.cls != PERSON && it.score >= 0.7f }
            .map { b -> Tracked(t, b.box, b.score, b.score, objects.second.vector(frame, b.box), faceThumb(frame, b.box)) }
        // docs/objects.md: no person box, no face; a face counts only inside a person box
        if (objects == null || people.isNotEmpty()) for (f in pipeline.detect(lb)) {
            if (objects != null && !inPerson(f.box, people)) continue
            if (min(f.box[2] - f.box[0], f.box[3] - f.box[1]) * k < 40f) continue
            pipeline.embed(frame, f)
            faces += Tracked(t, f.box, f.score, f.quality!!, f.vector!!, faceThumb(frame, f.box))
        }
        frame.recycle()
    }
    return tracksOf(id, faces, false, k) + tracksOf(id, pets, true, k)
}

/** One row per track: the best frame by [Tracked.quality] (a tie keeps the earlier one) for the box, score, quality and thumb, and the top-3 vector. [k] scales a frame box to the video's own pixels. */
private fun tracksOf(photoId: Long, items: List<Tracked>, pet: Boolean, k: Float): List<FaceRow> {
    if (items.isEmpty()) return emptyList()
    val order = items.sortedBy { it.t }
    return averageLinkage(order.map { it.vector }, 0.68f).map { g ->
        val top = g.map { order[it] }.sortedByDescending { it.quality } // stable: a tie keeps the earlier frame
        val best = top.first()
        FaceRow(
            photoId = photoId, box = FloatArray(4) { best.box[it] * k }, score = best.score, landmarks = FloatArray(0),
            vector = averageVector(top.take(3).map { it.vector }), quality = best.quality, thumb = best.thumb, pet = pet,
        )
    }
}

/** The mean of [vs], normalized: the top-3 track vector (bench/video.py `tracks`). */
private fun averageVector(vs: List<FloatArray>): FloatArray {
    val s = FloatArray(vs[0].size)
    for (v in vs) for (i in v.indices) s[i] += v[i]
    val len = sqrt(s.sumOf { (it * it).toDouble() }).toFloat()
    return if (len == 0f) s else FloatArray(s.size) { s[it] / len }
}

/** A replaced run still ends its last photo and clears the progress, so the new one waits for it. */
private val oneRun = Mutex()

/** Finds faces in new photos and saves them. Photos already in the DB are skipped, so it can stop and resume. */
class IndexWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = oneRun.withLock { scan() }

    private suspend fun scan(): Result {
        val dao = Db.get(applicationContext).index()
        val testOnly = inputData.getBoolean("testOnly", false)
        if (!testOnly) AutoIndex.missed.set(false) // the list below sees every change made so far
        // without access MediaStore lists only our own files, and every other photo would count as deleted
        if (!testOnly && listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO).any { applicationContext.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) return Result.success()
        // a video is indexed like a photo from the start (kind video), but with no tagger and no catch-up pass; the test folder has no videos
        val all = if (testOnly) testPhotos(applicationContext) else libraryPhotos(applicationContext) + libraryVideos(applicationContext)
        val total = all.size
        val done = dao.photoIds().toHashSet()
        val tagged = dao.taggedIds(Tagger.VERSION).toHashSet()
        val boxed = dao.boxedIds(ObjectDetector.VERSION).toHashSet()
        val tagging = Models.present(taggerFile(applicationContext))
        val boxing = objectsFiles(applicationContext).all { Models.present(it) }
        val plan = indexPlan(all, done, tagged, boxed, tagging, boxing)
        // photos deleted from the phone: forget them, their faces, vectors and boxes, so counts and people match the phone
        if (!testOnly) plan.gone.chunked(500).forEach { dao.deleteFaces(it); dao.deletePhotos(it); dao.deleteVectors(it); dao.deleteTags(it); dao.deleteBoxes(it) }
        if (isStopped) return Result.success()
        val todo = plan.todo
        val newPhotos = todo.filter { !it.video }
        val newVideos = todo.filter { it.video }
        val catchUp = plan.catchUp // photos indexed before the tagger or the object models, or by older ones
        if (todo.isEmpty() && catchUp.isEmpty()) {
            IndexProgress.finish(applicationContext)
            placePhotos()
            if (!testOnly) updateClusters(applicationContext, force = plan.gone.isNotEmpty())
            return savePeople() // nothing new, but the grouping code may have changed
        }
        val base = total - todo.size - catchUp.size // photos with every step done, so the bar starts there
        IndexProgress.start(applicationContext, base)
        // Foreground, or the system stops the job midway. Not allowed when started from the background (rerun after a stop), then it runs as a plain job.
        val notifications = applicationContext.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel("index", "Indexing", NotificationManager.IMPORTANCE_LOW))
        val foreground = try {
            setForeground(ForegroundInfo(1, notice(base, total), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC))
            true
        } catch (e: IllegalStateException) {
            AppLog.w("index runs as a plain job", e)
            false
        }
        AppLog.i("index run: ${todo.size} to scan, ${catchUp.size} to catch up, ${if (foreground) "foreground" else "plain job"}")
        val start = System.nanoTime()
        var count = 0
        var tagCount = 0
        var catchUpCount = 0
        var nextSave = start + 30_000_000_000L
        val prefetch = Executors.newSingleThreadExecutor() // one thread is enough: HEIC decoding tops out at ~100 ms a photo even on 4 threads
        fun prepAhead(i: Int): Future<kotlin.Result<Prepared>>? = newPhotos.getOrNull(i)?.let { p ->
            prefetch.submit(Callable { runCatching { prepare(applicationContext, p, towns, tagging) } })
        }
        val firstPrep = prepAhead(0) // the town list (~0.8 s) and the first decode run while the models load
        // a model that won't load is marked, so its photos stop starting runs on their own (AutoIndex); a run with new photos tries it again
        val prefs = applicationContext.getSharedPreferences("index", Context.MODE_PRIVATE)
        val broken = prefs.getStringSet("brokenModels", null).orEmpty().toMutableSet()
        // no tagger file, or it won't load: faces only
        val tagger = if (!tagging) null else try {
            Tagger(applicationContext).also { broken -= modelStamp(listOf(taggerFile(applicationContext))) }
        } catch (e: Exception) {
            AppLog.w("tagger not loaded", e)
            broken += modelStamp(listOf(taggerFile(applicationContext)))
            null
        }
        // no object models, or they won't load: no gate and no pets, and the photos stay unboxed for a later run
        val objects = if (!boxing) null else {
            var detector: ObjectDetector? = null
            try {
                detector = ObjectDetector(applicationContext)
                (detector to PetVectors(applicationContext)).also { broken -= modelStamp(objectsFiles(applicationContext)) }
            } catch (e: Exception) {
                AppLog.w("object models not loaded", e)
                broken += modelStamp(objectsFiles(applicationContext))
                detector?.close()
                null
            }
        }
        prefs.edit().putStringSet("brokenModels", broken).apply()
        val times = StepTimes()

        /** Adaptive scan: a warm phone gets a short pause between photos, a hot one stops until it cools. Fast never waits. */
        suspend fun coolDown() {
            if (!IndexProgress.coolWhenHot(applicationContext)) return
            when (Thermal.step(applicationContext)) {
                Thermal.Step.Cool -> Unit
                Thermal.Step.Warm -> delay(WARM_PAUSE_MS)
                Thermal.Step.Hot -> {
                    // waits for Cool, not just below Hot: resuming at the hot line would flip back within a minute
                    waitWhileHot(
                        context = applicationContext,
                        step = { Thermal.step(applicationContext) },
                        stopped = { isStopped },
                        pause = { delay(it) },
                    )
                }
            }
        }

        /** A new photo: its decode runs on the helper thread while the models work on the last one. */
        suspend fun scanPhotos(pipeline: FacePipeline) {
            var next = firstPrep
            for ((i, photo) in newPhotos.withIndex()) {
                if (isStopped) break
                coolDown()
                times.start()
                val ready = next!!.get() // decoded while the last photo ran
                next = prepAhead(i + 1)
                val tag = tagger?.takeIf { photo.id !in tagged }
                var vector: FloatArray? = null
                var boxes: List<ObjectBoxRow>? = null // null: not boxed, the object models are not here
                var pets = emptyList<FaceRow>()
                val (kind, faces) = try {
                    val prep = ready.getOrThrow() // a decode error lands in the catch below, like before
                    val kind = prep.kind
                    times.lap(Step.Wait)
                    // the tagger reads the 640 decode, a skipped photo's too (screenshots are searchable); no decode: unreadable, not tried again
                    if (tag != null) vector = prep.small?.let { s ->
                        try {
                            tag.vector(tag.input(s))
                        } catch (e: Exception) {
                            AppLog.w("tag ${photo.id}", e)
                            null
                        }
                    } ?: FloatArray(0)
                    times.lap(Step.Tag)
                    kind to if (kind == PhotoKind.skip) {
                        if (objects != null) boxes = emptyList()
                        emptyList()
                    } else {
                        // Detect on a small decode, full decode only for photos with faces (~half)
                        val photoUri = prep.uri!!
                        val small = prep.small!!
                        val w = prep.width
                        val h = prep.height
                        val lb = Letterbox(small)
                        val found = if (objects == null) pipeline.detect(lb) else {
                            val all = objects.first.detect(lb)
                            boxes = all.map { boxRow(photo.id, it, small) }
                            pets = all.filter { it.cls != PERSON && it.score >= 0.7f }.map { petFace(photo.id, it, small, objects.second, w, h) }
                            times.lap(Step.Objects)
                            // no person box, no face detection; then a face counts only inside a person box (docs/objects.md)
                            val people = all.filter { it.cls == PERSON }.map { it.box }
                            if (people.isEmpty()) emptyList() else pipeline.detect(lb).filter { inPerson(it.box, people) }
                        }
                        times.lap(Step.Faces)
                        if (found.isEmpty()) found else {
                            val image = loadPhoto(applicationContext.contentResolver, photoUri)
                            times.lap(Step.FullDecode)
                            val kx = image.width.toFloat() / small.width
                            val ky = image.height.toFloat() / small.height
                            found.onEach { f ->
                                for (a in listOf(f.box, f.landmarks)) for (i in a.indices) a[i] *= if (i % 2 == 0) kx else ky
                                pipeline.embed(image, f)
                                f.thumb = faceThumb(image, f.box)
                            }.also { times.lap(Step.Embed) }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.w("index ${photo.id}", e)
                    if (tag != null && vector == null) vector = FloatArray(0) // unreadable: not tried again
                    if (objects != null) boxes = emptyList()
                    PhotoKind.error to emptyList()
                }
                val rows = faces.map {
                    FaceRow(photoId = photo.id, box = it.box, score = it.score, landmarks = it.landmarks, vector = it.vector!!, quality = it.quality!!, thumb = it.thumb!!)
                }
                val place = ready.getOrNull() // null: not read ahead, so [placePhotos] reads its GPS later
                Db.get(applicationContext).withTransaction {
                    val row = PhotoRow(
                        photo.id, photo.path, kind, lat = place?.lat, lon = place?.lon, townId = place?.townId, town = place?.town,
                        objects = boxes?.let { ObjectDetector.VERSION },
                    )
                    dao.insert(row, rows + pets)
                    boxes?.let { dao.insertBoxes(it) }
                }
                vector?.let { dao.insertVector(PhotoVectorRow(photo.id, Tagger.VERSION, it)); tagCount++ }
                times.lap(Step.Database)
                count++
                IndexSpeed.add(base + count)
                if (count % 100 == 0) AppLog.i("per photo ms (n=$count): ${times.perPhoto(count)} · ${Thermal.describe(applicationContext)}")
                if (foreground && count % 10 == 0) notifications.notify(1, notice(base + count, total))
                // people show up while indexing; saves stay 10x their own time apart, so they never take more than ~10% of the run
                if (System.nanoTime() > nextSave) {
                    val t = System.nanoTime()
                    times.start()
                    placePhotos()
                    savePeople()
                    times.lap(Step.Save)
                    nextSave = System.nanoTime() + maxOf(30_000_000_000L, 10 * (System.nanoTime() - t))
                }
            }
        }

        /** A new video: one row per face or pet track, no tagger and no boxes. */
        suspend fun scanVideos(pipeline: FacePipeline) {
            fun ahead(i: Int): Future<kotlin.Result<VideoFrames>>? = newVideos.getOrNull(i)?.let { v ->
                prefetch.submit(Callable { runCatching { videoFrames(applicationContext, v) } })
            }
            var next = ahead(0)
            for ((i, video) in newVideos.withIndex()) {
                if (isStopped) break
                coolDown()
                times.start()
                val ready = next!!.get() // grabbed while the models ran on the last video
                next = ahead(i + 1)
                val rows = try {
                    val r = videoTracks(video.id, ready.getOrThrow(), pipeline, objects)
                    times.lap(Step.Video)
                    r
                } catch (e: Exception) {
                    AppLog.w("index video ${video.id}", e)
                    emptyList()
                }
                Db.get(applicationContext).withTransaction {
                    // no boxes: a video is no single pixel grid; objects marked so the run never boxes it again. No town yet: [placePhotos] reads its GPS
                    dao.insert(PhotoRow(video.id, video.path, PhotoKind.video, objects = ObjectDetector.VERSION), rows)
                }
                times.lap(Step.Database)
                count++
                IndexSpeed.add(base + count)
                if (foreground && count % 10 == 0) notifications.notify(1, notice(base + count, total, "Scanning videos"))
                if (System.nanoTime() > nextSave) {
                    val t = System.nanoTime()
                    times.start()
                    placePhotos()
                    savePeople()
                    times.lap(Step.Save)
                    nextSave = System.nanoTime() + maxOf(30_000_000_000L, 10 * (System.nanoTime() - t))
                }
            }
        }

        /** Photos indexed before the tagger or the object models: one 640 decode for both, made on the helper thread while the models run on the last photo. */
        suspend fun scanCatchUp() {
            // a model that didn't load leaves its photos for a later run
            val work = catchUp.filter { (tagger != null && it.id !in tagged) || (objects != null && it.id !in boxed) }
            // the user's faces stay whatever the boxes say: answered, merged, or a cover
            val kept = if (objects == null) emptySet() else
                (dao.answers().flatMap { listOf(it.faceId, it.personFace) } + dao.merges().flatMap { listOf(it.face, it.personFace) } + dao.people().mapNotNull { it.coverFaceId }).toSet()
            // the decode and its full size; no decode: unreadable
            fun ahead(i: Int): Future<Triple<Bitmap?, Int, Int>>? = work.getOrNull(i)?.let { p ->
                prefetch.submit(Callable {
                    var w = 0
                    var h = 0
                    val small = try {
                        loadPhoto(applicationContext.contentResolver, ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, p.id), 640) { pw, ph -> w = pw; h = ph }
                    } catch (e: Exception) {
                        AppLog.w("catch up ${p.id}", e)
                        null
                    }
                    Triple(small, w, h)
                })
            }
            var next = ahead(0)
            for ((i, photo) in work.withIndex()) {
                if (isStopped) break
                coolDown()
                if (foreground && i % 10 == 0) notifications.notify(1, notice(base + count + i, total, if (boxing) "Scanning photos" else "Tagging photos"))
                val (small, w, h) = next!!.get()
                next = ahead(i + 1)
                val tag = tagger?.takeIf { photo.id !in tagged }
                catchUp(photo.id, small, w, h, tag, objects?.takeIf { photo.id !in boxed }, kept)
                if (tag != null) tagCount++
                catchUpCount++
                IndexSpeed.add(base + count + i + 1)
            }
        }

        try {
            // catch-up alone needs no face models
            if (newPhotos.isNotEmpty() || newVideos.isNotEmpty()) FacePipeline(applicationContext).use { pipeline ->
                AppLog.i("models loaded in ${(System.nanoTime() - start) / 1_000_000} ms")
                scanPhotos(pipeline)
                scanVideos(pipeline)
            }
            scanCatchUp()
        } finally {
            prefetch.shutdownNow()
            tagger?.close()
            objects?.first?.close()
            objects?.second?.close()
            // a tap on the notice can drop the foreground (bugs.md), then nothing else removes our last notify()
            notifications.cancel(1)
            IndexProgress.finish(applicationContext)
            val stop = if (isStopped) ", stopped, reason $stopReason" else ""
            AppLog.i("indexed $count photos, tagged $tagCount, caught up $catchUpCount in %.0f s$stop".format((System.nanoTime() - start) / 1e9))
            if (count > 0) AppLog.i("per photo ms (n=$count): ${times.perPhoto(count)}")
        }
        if (isStopped) return Result.success()
        placePhotos()
        if (!testOnly) updateClusters(applicationContext, force = true)
        return savePeople()
    }

    /**
     * A photo indexed before the tagger or the object models: one 640 decode for both. Its old faces outside every person box are
     * dropped, except [kept] ones, and its pets are added. An unreadable photo gets an empty vector and no boxes, so it isn't tried again.
     */
    private suspend fun catchUp(id: Long, small: Bitmap?, w: Int, h: Int, tag: Tagger?, objects: Pair<ObjectDetector, PetVectors>?, kept: Set<Long>) {
        val db = Db.get(applicationContext)
        val dao = db.index()
        if (tag != null) dao.insertVector(PhotoVectorRow(id, Tagger.VERSION, small?.let {
            try {
                tag.vector(tag.input(it))
            } catch (e: Exception) {
                AppLog.w("tag $id", e)
                null
            }
        } ?: FloatArray(0)))
        if (objects == null) return
        var boxes = emptyList<ObjectBoxRow>()
        var pets = emptyList<FaceRow>()
        var drop = emptyList<Long>()
        if (small != null) try {
            val found = objects.first.detect(Letterbox(small))
            boxes = found.map { boxRow(id, it, small) }
            pets = found.filter { it.cls != PERSON && it.score >= 0.7f }.map { petFace(id, it, small, objects.second, w, h) }
            val people = found.filter { it.cls == PERSON }.map { toFull(it.box, small, w, h) }
            drop = dao.photoFaces(id).filter { it.id !in kept && !inPerson(it.box, people) }.map { it.id }
        } catch (e: Exception) {
            AppLog.w("box $id", e)
        }
        db.withTransaction {
            if (drop.isNotEmpty()) dao.deleteFaceIds(drop)
            dao.deletePets(id)
            dao.insertFaces(pets)
            dao.deleteBoxes(listOf(id))
            dao.insertBoxes(boxes)
            dao.setBoxed(id, ObjectDetector.VERSION)
        }
    }

    /** [b] as a DB row, the box as fractions of [small]. */
    private fun boxRow(photoId: Long, b: ObjectBox, small: Bitmap) =
        ObjectBoxRow(photoId = photoId, cls = b.cls, score = b.score, box = FloatArray(4) { i -> b.box[i] / if (i % 2 == 0) small.width else small.height })

    /**
     * One video's faces and pets as one row per track: frames every max(3 s, length / 10), at most 10,
     * faces 40 px+ and pets from boxes 0.7+ joined inside the video by vector at 0.68. A row keeps the top-3 vector and the best frame's box, quality and thumb.
     * Boxes come back in the video's own pixels, so the 40 px floor means the same as on a photo (a uniform scale; a rotated video still keeps the sizes right).
     */
    /** A cat or dog box with score 0.7+ (surer boxes, fewer strays among the pets) as a pet face: the DINOv2 vector, a picture cut from [small], the box in face pixels. */
    private fun petFace(photoId: Long, b: ObjectBox, small: Bitmap, pets: PetVectors, w: Int, h: Int) = FaceRow(
        photoId = photoId, box = toFull(b.box, small, w, h), score = b.score, landmarks = FloatArray(0),
        vector = pets.vector(small, b.box), quality = b.score, thumb = faceThumb(small, b.box), pet = true,
    )

    /** A box in [small]'s pixels to the pixels of loadPhoto's 4096 decode of a [w] x [h] photo, where faces are saved. */
    private fun toFull(b: FloatArray, small: Bitmap, w: Int, h: Int): FloatArray {
        val k = min(1f, 4096f / max(w, h))
        return FloatArray(4) { i -> b[i] * k * if (i % 2 == 0) w.toFloat() / small.width else h.toFloat() / small.height }
    }

    private val towns by lazy { Towns.load(applicationContext) }

    /** Reads GPS and finds the nearest town for photos and videos saved without one: videos, photos not read ahead, ones indexed before DB v9. */
    private suspend fun placePhotos() {
        val start = System.nanoTime()
        val db = Db.get(applicationContext)
        val dao = db.index()
        val prefs = applicationContext.getSharedPreferences("index", Context.MODE_PRIVATE)
        if (prefs.getInt("towns", 0) != TOWNS_VERSION) {
            val moved = if (dao.placed().isEmpty()) 0 else retown(db, towns)
            prefs.edit().putInt("towns", TOWNS_VERSION).apply()
            AppLog.i("new town list: $moved photos moved in ${(System.nanoTime() - start) / 1_000_000} ms")
        }
        val ids = dao.unplaced()
        for (id in ids) {
            if (isStopped) break
            val gps = photoGps(applicationContext, ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, id))
            val t = gps?.let { towns.nearest(it.first, it.second) }
            dao.setPlace(id, gps?.first, gps?.second, t?.let { towns.id[it] } ?: 0, t?.let { towns.name[it] })
        }
        // videos: the GPS is a location string in the file (ISO 6709), which is how the viewer reads it too
        val videos = dao.unplacedVideos()
        for (id in videos) {
            if (isStopped) break
            val gps = videoGps(id)
            val t = gps?.let { towns.nearest(it.first, it.second) }
            dao.setPlace(id, gps?.first, gps?.second, t?.let { towns.id[it] } ?: 0, t?.let { towns.name[it] })
        }
        AppLog.i("placed ${ids.size} photos and ${videos.size} videos in ${(System.nanoTime() - start) / 1_000_000} ms")
    }

    /** A video's GPS from its metadata: [iso6709], and null for 0,0 (some files carry an empty location). */
    private fun videoGps(id: Long): Pair<Double, Double>? = runCatching {
        // the original file: Android redacts the location on the ordinary URI without ACCESS_MEDIA_LOCATION
        val uri = MediaStore.setRequireOriginal(ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id))
        MediaMetadataRetriever().use { r ->
            r.setDataSource(applicationContext, uri)
            iso6709(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))?.takeIf { it.first != 0.0 || it.second != 0.0 }
        }
    }.getOrNull()

    /** Saves people (see [regroup]); a new [GROUPING_VERSION] regroups everyone once. No new faces and no fix since the last save: no regroup. */
    private suspend fun savePeople(): Result {
        val prefs = applicationContext.getSharedPreferences("index", Context.MODE_PRIVATE)
        val db = Db.get(applicationContext)
        val full = prefs.getInt("grouping", 0) != GROUPING_VERSION
        val t = System.nanoTime()
        if (full || prefs.getString("peopleStamp", null) != peopleStamp(db)) {
            // one transaction: a fix saved right after the regroup changes the next stamp
            val stamp = db.withTransaction { regroup(db, full = full); peopleStamp(db) }
            prefs.edit().putInt("grouping", GROUPING_VERSION).putString("peopleStamp", stamp).apply()
        } else AppLog.i("people unchanged, no regroup (checked in ${(System.nanoTime() - t) / 1_000_000} ms)")
        peopleSaved.value++ // new tags and towns reload Places, Categories and Search too
        return Result.success()
    }

    private fun notice(done: Int, total: Int, title: String = "Finding faces"): Notification {
        val base = IndexProgress.base(applicationContext)
        val eta = etaMillis(IndexProgress.startedAt(applicationContext), (done - base).coerceAtLeast(0), total - base)
        return Notification.Builder(applicationContext, "index")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(if (eta != null) "$done / $total photos · ${formatEta(eta)}" else "$done / $total photos")
            .setProgress(total, done, false)
            .setOngoing(true)
            // a tap opens Settings, where the run shows; the open app gets it in onNewIntent
            .setContentIntent(PendingIntent.getActivity(
                applicationContext, 0,
                Intent(applicationContext, MainActivity::class.java).putExtra("openSettings", true)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            ))
            .build()
    }
}
