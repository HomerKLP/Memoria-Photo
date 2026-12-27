package app.memoria.ui.viewer

import android.content.ContentUris
import android.content.Context
import androidx.exifinterface.media.ExifInterface
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.memoria.R
import app.memoria.data.FaceVec
import app.memoria.data.ObjectBoxRow
import app.memoria.data.PhotoRow
import app.memoria.data.Tag
import app.memoria.data.Tile
import app.memoria.data.VaultStore
import app.memoria.ml.CAT
import app.memoria.ml.DOG
import app.memoria.ml.PERSON
import app.memoria.ui.common.onViewer
import app.memoria.ui.people.FaceImage
import app.memoria.ui.people.NamePersonSheet
import app.memoria.ui.people.WhoIsThisSheet
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** What the details panel shows. [place] is the nearest town, [city] its landmark if it has one; coordinates are never shown. */
class PhotoInfo(
    val name: String,
    val folder: String,
    val size: Long,
    val width: Int,
    val height: Int,
    val place: String?,
    val camera: String?,
    val settings: String?,
    val mime: String = "",
    val orientation: Int = 0, // EXIF, 0 = none
    val city: ImageVector? = null,
    val townId: Int? = null,
)

/** Reads MediaStore columns and the camera EXIF. [place] and [townId] are the town the index saved. Blocking: call from IO. */
fun loadInfo(context: Context, tile: Tile, place: String? = null, townId: Int? = null): PhotoInfo {
    // A locked photo is not in MediaStore: the vault's own record has everything the panel shows but EXIF
    if (tile.vault) {
        val item = VaultStore.item(context, tile.id) ?: error("no locked item for ${tile.id}")
        return PhotoInfo(item.name, item.folder.trimEnd('/'), item.size, item.width, item.height, null, null, null, item.type)
    }
    var name = ""
    var folder = ""
    var size = 0L
    var width = 0
    var height = 0
    var mime = ""
    val base = if (tile.duration == null) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    val cols = arrayOf(
        MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH,
        MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT,
        MediaStore.MediaColumns.MIME_TYPE,
    )
    // the item URI, not the collection: a trashed photo's row is hidden from a collection query
    context.contentResolver.query(ContentUris.withAppendedId(base, tile.id), cols, null, null, null)?.use { c ->
        if (c.moveToNext()) {
            name = c.getString(0).orEmpty()
            folder = c.getString(1).orEmpty().trimEnd('/')
            size = c.getLong(2)
            width = c.getInt(3)
            height = c.getInt(4)
            mime = c.getString(5).orEmpty()
        }
    }
    // another app's file (ViewActivity) has no MediaStore row: that app gives the name and size
    if (name.isEmpty()) runCatching {
        context.contentResolver.query(tile.uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToNext()) { name = c.getString(0).orEmpty(); size = c.getLong(1) }
        }
        mime = context.contentResolver.getType(tile.uri).orEmpty()
    }
    val original = runCatching { MediaStore.setRequireOriginal(tile.uri) }.getOrDefault(tile.uri)
    // Videos have no camera EXIF
    val exif = if (tile.duration != null) null
    else runCatching { context.contentResolver.openInputStream(original)?.use { ExifInterface(it) } }.getOrNull()
        ?: runCatching { context.contentResolver.openInputStream(tile.uri)?.use { ExifInterface(it) } }.getOrNull()
    val captureFps = if (tile.duration == null) null else runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, original)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
        }
    }.getOrNull()
    val f = exif?.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0) ?: 0.0
    val exposure = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0) ?: 0.0
    val iso = exif?.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0) ?: 0
    val focal = exif?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0) ?: 0.0
    val settings = buildList {
        if (f > 0) add("f/%.1f".format(f))
        if (exposure > 0) add(if (exposure < 1) "1/%.0f s".format(1 / exposure) else "%.1f s".format(exposure))
        if (iso > 0) add("ISO $iso")
        if (focal > 0) add("%.0f mm".format(focal))
    }.joinToString(" · ").takeIf { it.isNotEmpty() }
    // Videos have no camera EXIF: their camera line comes from the tracks.
    val video = if (tile.duration == null) null else runCatching {
        val ex = MediaExtractor()
        try {
            runCatching { ex.setDataSource(context, original, null) }
                .recoverCatching { ex.setDataSource(context, tile.uri, null) }
                .getOrThrow()
            val tracks = (0 until ex.trackCount).map { ex.getTrackFormat(it) }
            val videoTracks = tracks.filter { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            val dolby = videoTracks.any { it.getString(MediaFormat.KEY_MIME) == "video/dolby-vision" }
            val codec = videoTracks.firstOrNull { it.getString(MediaFormat.KEY_MIME) != "video/dolby-vision" } ?: videoTracks.firstOrNull()
            val fps = videoTracks.firstNotNullOfOrNull { f ->
                if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) f.getNumber(MediaFormat.KEY_FRAME_RATE)?.toFloat() else null
            }
            val transfer = videoTracks.firstNotNullOfOrNull { f ->
                if (f.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else null
            }
            val audio = tracks.firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            videoLines(
                width, height, fps, captureFps, codec?.getString(MediaFormat.KEY_MIME),
                if (codec?.containsKey(MediaFormat.KEY_PROFILE) == true) codec.getInteger(MediaFormat.KEY_PROFILE) else null,
                transfer, dolby, size, tile.duration,
                audio?.getString(MediaFormat.KEY_MIME),
                if (audio?.containsKey(MediaFormat.KEY_CHANNEL_COUNT) == true) audio.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else null,
                if (audio?.containsKey(MediaFormat.KEY_SAMPLE_RATE) == true) audio.getInteger(MediaFormat.KEY_SAMPLE_RATE) else null,
            )
        } finally {
            ex.release()
        }
    }.getOrNull()
    return PhotoInfo(
        name, folder, size, width, height, place,
        if (tile.duration != null) video?.first else listOfNotNull(
            exif?.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() },
            // an Ultra HDR JPEG names its gain map in the XMP
            "Ultra HDR".takeIf { exif?.getAttributeBytes(ExifInterface.TAG_XMP)?.decodeToString()?.contains("hdrgm:Version") == true },
        ).joinToString(" · ").ifEmpty { null },
        if (tile.duration != null) video?.second else settings,
        mime, exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) ?: 0,
        townId?.let { cityIcon(context, it) }, townId,
    )
}

/**
 * The five rows (title, subtitle) of the debug section, per docs/design.html "viewer-debug": file, faces, tags, objects, index.
 * [photo] null = not indexed (videos too). [tags]: "id score;id score" from [photoTags]; [tagNames] maps a tag id to its name.
 */
internal fun debugRows(
    id: Long, info: PhotoInfo?, photo: PhotoRow?, faces: List<FaceVec>,
    vectorBytes: Int?, tags: String?, tagNames: Map<String, String>, boxes: List<ObjectBoxRow>,
): List<Pair<String, String>> {
    val file = "${info?.mime?.takeIf { it.isNotEmpty() } ?: "–"} · orientation ${info?.orientation?.takeIf { it > 0 } ?: "–"}" to "MediaStore id $id"
    if (photo == null) return listOf(file) + List(4) { "Not indexed" to "–" }
    val people = faces.filter { !it.pet }
    val ids = people.mapNotNull { it.personId }.distinct()
    val faceRow = (if (people.isEmpty()) "No faces" else "${people.size} ${if (people.size == 1) "face" else "faces"} · quality " + people.joinToString(", ") { "%.2f".format(it.quality) }) to
        if (ids.isEmpty()) "No person yet" else "People " + ids.joinToString(", ") { "#$it" }
    val tagRow = when (vectorBytes) {
        null -> "Tag vector: none yet" to "–"
        0 -> "Tag vector: empty" to "The photo could not be read"
        else -> "Tag vector: yes" to (tags.orEmpty().split(';').filter { it.isNotEmpty() }.map { it.split(' ') }
            .sortedByDescending { it[1].toFloat() }.take(3)
            .joinToString(" · ") { "${tagNames[it[0]] ?: it[0]} %.2f".format(it[1].toFloat()) }.ifEmpty { "No tags yet" })
    }
    val objectRow = if (photo.objects == null) "Not boxed yet" to "–" else
        listOf(PERSON to "person", CAT to "cat", DOG to "dog").mapNotNull { (cls, name) -> boxes.count { it.cls == cls }.takeIf { it > 0 }?.let { "$it $name" } }
            .joinToString(" · ").ifEmpty { "No boxes" } to
            (boxes.sortedByDescending { it.score }.joinToString(", ") { "%.2f".format(it.score) }.takeIf { it.isNotEmpty() }?.let { "Box scores $it" } ?: "–")
    val indexRow = "Indexed · ${photo.kind} photo" to (photo.objects?.let { "Objects model v$it" } ?: "Objects not run")
    return listOf(file, faceRow, tagRow, objectRow, indexRow)
}

/** Video GPS, ISO 6709 like "+37.4219-122.0840/" (an altitude may follow). */
internal fun iso6709(s: String?): Pair<Double, Double>? {
    val m = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""").find(s ?: return null) ?: return null
    return m.groupValues[1].toDouble() to m.groupValues[2].toDouble()
}

internal fun sizeLabel(bytes: Long) = when {
    bytes >= 100_000_000 -> "%.0f MB".format(bytes / 1e6)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "%.0f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

/**
 * A video's camera line, per docs/design.html "viewer-video-details": size, speed, HDR kind;
 * then codec, bitrate and sound. A part the file does not tell is left out.
 */
internal fun videoLines(
    width: Int, height: Int, fps: Float?, captureFps: Float?,
    videoMime: String?, profile: Int?, transfer: Int?, dolby: Boolean,
    bytes: Long, durationMs: Long,
    audioMime: String?, channels: Int?, sampleRate: Int?,
): Pair<String?, String?> {
    val short = minOf(width, height)
    val size = when {
        short <= 0 -> null
        short >= 4320 -> "8K"
        short >= 2160 -> "4K"
        else -> "${short}p"
    }
    val speed = when {
        fps == null -> null
        captureFps == null -> "${Math.round(fps)} fps"
        captureFps >= 2 * fps -> "Slow motion · ${Math.round(captureFps)} fps"
        captureFps > 0 && captureFps <= fps / 2 -> "Time-lapse"
        else -> "${Math.round(fps)} fps"
    }
    val hdr = when {
        dolby -> "HDR Dolby Vision"
        transfer == MediaFormat.COLOR_TRANSFER_HLG -> "HDR HLG"
        transfer == MediaFormat.COLOR_TRANSFER_ST2084 -> "HDR10"
        else -> null
    }
    val codec = when (videoMime) {
        "video/avc" -> "H.264" + tenBit(profile, CodecProfileLevel.AVCProfileHigh10)
        "video/hevc" -> "HEVC" + tenBit(
            profile,
            CodecProfileLevel.HEVCProfileMain10, CodecProfileLevel.HEVCProfileMain10HDR10, CodecProfileLevel.HEVCProfileMain10HDR10Plus,
        )
        "video/dolby-vision" -> "HEVC 10-bit"
        "video/x-vnd.on2.vp9" -> "VP9" + tenBit(
            profile,
            CodecProfileLevel.VP9Profile2, CodecProfileLevel.VP9Profile3, CodecProfileLevel.VP9Profile2HDR,
            CodecProfileLevel.VP9Profile3HDR, CodecProfileLevel.VP9Profile2HDR10Plus, CodecProfileLevel.VP9Profile3HDR10Plus,
        )
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/av01" -> "AV1" + tenBit(
            profile,
            CodecProfileLevel.AV1ProfileMain10, CodecProfileLevel.AV1ProfileMain10HDR10, CodecProfileLevel.AV1ProfileMain10HDR10Plus,
        )
        "video/mp4v-es" -> "MPEG-4"
        "video/3gpp" -> "H.263"
        "video/mpeg2" -> "MPEG-2"
        "video/apv" -> "APV"
        else -> null
    }
    val bitrate = if (bytes > 0 && durationMs > 0) {
        val bps = bytes * 8 / (durationMs / 1000.0)
        when {
            bps >= 10_000_000 -> "${Math.round(bps / 1e6)} Mbps"
            bps >= 1_000_000 -> "%.1f Mbps".format(Locale.ROOT, bps / 1e6)
            else -> "${Math.round(bps / 1e3)} kbps"
        }
    } else null
    val sound = if (audioMime == null) "No sound" else listOfNotNull(
        when (audioMime) {
            "audio/mp4a-latm" -> "AAC"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/mpeg" -> "MP3"
            "audio/flac" -> "FLAC"
            "audio/raw" -> "PCM"
            "audio/3gpp" -> "AMR"
            "audio/amr-wb" -> "AMR-WB"
            "audio/ac3" -> "AC-3"
            "audio/eac3" -> "E-AC-3"
            "audio/vnd.dts" -> "DTS"
            else -> null
        },
        when (channels) {
            1 -> "mono"
            2 -> "stereo"
            6 -> "5.1"
            8 -> "7.1"
            null -> null
            else -> "$channels ch"
        },
        sampleRate?.takeIf { it > 0 }?.let { if (it % 1000 == 0) "${it / 1000} kHz" else "%.1f kHz".format(Locale.ROOT, it / 1000.0) },
    ).joinToString(" ").takeIf { it.isNotEmpty() }
    val title = listOfNotNull(size, speed, hdr).joinToString(" · ").takeIf { it.isNotEmpty() }
    val subtitle = listOfNotNull(codec, bitrate, sound).joinToString(" · ").takeIf { it.isNotEmpty() }
    return title to subtitle
}

private fun tenBit(profile: Int?, vararg profiles: Int) = if (profile != null && profile in profiles) " 10-bit" else ""

/** "GMT+1", like the mockup. */
internal fun zoneLabel(offset: ZoneOffset): String {
    val seconds = offset.totalSeconds
    // parentheses: without them Kotlin's `if` swallows the rest of the line and a western zone prints "GMT-"
    return "GMT" + (if (seconds < 0) "-" else "+") + abs(seconds / 3600) + if (seconds % 3600 == 0) "" else ":%02d".format(abs(seconds % 3600) / 60)
}

/**
 * Viewer details, per docs/design.html "Viewer, swiped up": the panel under the photo.
 * A face of a named person or of no one opens Who is this?; a face of an unnamed person ("Add name") names that person. Pets the same way.
 */
@Composable
fun DetailsPanel(tile: Tile, model: DetailsViewModel, modifier: Modifier = Modifier, onOpenPlace: ((Int) -> Unit)? = null) {
    LaunchedEffect(model) { model.load() }
    val all = model.people
    if (all != null) model.fixing?.let { f ->
        val p = all.firstOrNull { it.id == f.personId }
        if (p != null && p.name.isNullOrBlank()) NamePersonSheet(p, onDismiss = model::cancelFix) { model.name(p, it) }
        else WhoIsThisSheet(
            f, p, all,
            onDismiss = model::cancelFix,
            onPick = { model.move(f, p, it) },
            onRemove = p?.let { { model.remove(f, it) } },
        ) { model.startPerson(f, p, it) }
    }
    // "…" rows hold the space while the debug rows load, so nothing moves when they fill in
    DetailsContent(tile, model.info, model.faces, model.names, modifier = modifier, onFixFace = model::fix, onOpenPlace = onOpenPlace, debug = if (model.debuggable) model.debug ?: List(5) { "…" to "…" } else null)
}

/** The panel's body, split from the load so previews and layout tests can render it. Light text for the viewer's black. */
@Composable
fun DetailsContent(
    tile: Tile,
    info: PhotoInfo?,
    faces: List<FaceVec>,
    names: Map<Long, String?>,
    modifier: Modifier = Modifier,
    onFixFace: (FaceVec) -> Unit = {},
    onOpenPlace: ((Int) -> Unit)? = null, // null: the Place row is plain text
    debug: List<Pair<String, String>>? = null, // debug builds only, five rows from [debugRows]; null = no section
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val time = Instant.ofEpochMilli(tile.date).atZone(zone)
    CompositionLocalProvider(LocalContentColor provides onViewer) { Column(modifier.navigationBarsPadding().padding(bottom = 24.dp)) {
        Box(
            Modifier.padding(top = 12.dp).size(32.dp, 4.dp).align(Alignment.CenterHorizontally)
                .background(detailsMuted.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
        )
        Text(
            // date 0: another app's file without a date of its own
            if (tile.date == 0L) "No date" else DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy").format(time),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        if (tile.date != 0L) Text(
            "${DateTimeFormatter.ofPattern("HH:mm").format(time)} · ${zoneLabel(time.offset)}",
            color = detailsMuted, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp),
        )
        if (faces.isNotEmpty()) {
            Section(if (faces.none { it.pet }) "People" else if (faces.all { it.pet }) "Pets" else "People & pets", "Tap one to fix it")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                faces.forEach { f ->
                    val name = f.personId?.let { names[it] }?.takeIf { it.isNotBlank() }
                    Column(Modifier.width(72.dp).clickable { onFixFace(f) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        FaceImage(f, Modifier.size(72.dp).clip(CircleShape))
                        Text(name ?: "Add name", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = if (name == null) detailsMuted else Color.Unspecified, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        info?.let { i ->
            i.place?.let {
                Section("Place")
                Line(R.drawable.ic_pin, it, city = i.city, onClick = if (onOpenPlace != null && i.townId != null) ({ onOpenPlace(i.townId) }) else null)
            }
            Section("Details")
            i.camera?.let { Line(R.drawable.ic_camera, it, i.settings) }
            if (i.name.isNotEmpty()) {
                val facts = if (tile.duration != null) listOfNotNull(
                    clock(tile.duration),
                    "${i.width} × ${i.height}".takeIf { i.width > 0 },
                    sizeLabel(i.size).takeIf { i.size > 0 },
                ) else listOfNotNull(
                    "%.1f MP".format(i.width * i.height / 1e6).takeIf { i.width > 0 },
                    "${i.width} × ${i.height}".takeIf { i.width > 0 },
                    sizeLabel(i.size).takeIf { i.size > 0 },
                )
                Line(if (tile.duration != null) R.drawable.ic_video else R.drawable.ic_photo, i.name, facts.joinToString(" · "))
            }
            if (i.folder.isNotEmpty()) Line(R.drawable.ic_folder, i.folder.substringAfterLast('/'), i.folder)
        }
        debug?.let { rows ->
            Section("Debug", "Debug builds only")
            listOf(R.drawable.ic_photo, R.drawable.ic_person, R.drawable.ic_search, R.drawable.ic_paw, R.drawable.ic_history)
                .zip(rows).forEach { (icon, row) -> Line(icon, row.first, row.second) }
        }
    } }
}

private val detailsMuted = onViewer.copy(alpha = 0.62f)

@Composable
private fun Section(title: String, hint: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = detailsMuted)
    }
}

@Composable
private fun Line(icon: Int, title: String, subtitle: String? = null, city: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val two = !subtitle.isNullOrEmpty()
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick).heightIn(min = 48.dp) else Modifier).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = if (two) Alignment.Top else Alignment.CenterVertically,
    ) {
        // 40 dp in the 24 dp icon column, centered, so the text stays in line with the other rows
        if (city != null) Icon(city, null, Modifier.testTag("cityIcon").width(24.dp).requiredSize(40.dp))
        else Icon(painterResource(icon), null, Modifier.padding(top = if (two) 2.dp else 0.dp), tint = detailsMuted)
        Column(Modifier.weight(1f)) {
            Text(title)
            if (two) Text(subtitle!!, color = detailsMuted, style = MaterialTheme.typography.labelMedium)
        }
        if (onClick != null) Icon(painterResource(R.drawable.ic_chevron), null, tint = detailsMuted)
    }
}
