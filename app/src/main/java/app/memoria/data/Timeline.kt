package app.memoria.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import app.memoria.AppLog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.min

/** A row of the Photos grid: a month or day [Header], or a [Tile]. */
sealed interface TimelineItem

/** A photo or video in the timeline. duration is set for videos only. favorite is MediaStore's own flag. motion: a photo with its clip inside. stack: the cluster this tile stands for in the Days grid (its photos, oldest first, this one among them); empty for a plain photo. modified: MediaStore's DATE_MODIFIED in seconds, so an edited file is a new thumbnail. real: the file has an EXIF date (MediaStore's DATE_TAKEN) and is not in a Screenshots folder, so chat images, memes and screenshots are not; set by the timeline only. */
data class Tile(val id: Long, val uri: Uri, val date: Long, val duration: Long?, val favorite: Boolean = false, val vault: Boolean = false, val motion: Boolean = false, val modified: Long = 0, val real: Boolean = true, val stack: List<Tile> = emptyList()) : TimelineItem

/** The folder of a screenshot or a screen recording, on any storage (`DCIM/Screenshots/`, `Pictures/Screenshots/`). */
fun isScreenshotPath(relativePath: String?): Boolean = relativePath?.contains("screenshots", ignoreCase = true) == true

class Header(val key: String, val text: String, val month: Boolean) : TimelineItem

private val nameDate = Regex("(?<!\\d)((?:19|20)\\d{6})(?:[_-](\\d{6}))?(?!\\d)")
private val nameFormat = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
private val timeFormat = DateTimeFormatter.ofPattern("HHmmss")

/** No EXIF date: the day from the file name, the time from the name (IMG_20250901_003222) or else from the file (IMG-20250308-WA0005). No date in the name: the older of added and modified. */
fun fallbackDate(name: String, added: Long, modified: Long, zone: ZoneId): Long {
    val file = min(added, modified) * 1000
    val m = nameDate.find(name) ?: return file
    val time = m.groupValues[2].ifEmpty { timeFormat.format(Instant.ofEpochMilli(file).atZone(zone)) }
    return runCatching { LocalDateTime.parse(m.groupValues[1] + time, nameFormat).atZone(zone).toInstant().toEpochMilli() }
        .getOrDefault(file)
}

/**
 * All photos and videos, newest first, with month and day headers between them.
 * App folders (`Android/media`, `Android/data`: WhatsApp, Telegram) show only in Albums and Favorites.
 * favoritesOnly keeps MediaStore's own favorite flag (`QUERY_ARG_MATCH_FAVORITE`), so nothing is copied.
 */
fun timeline(context: Context, favoritesOnly: Boolean = false): List<TimelineItem> {
    val zone = ZoneId.systemDefault()
    val tiles = mutableListOf<Tile>()
    val cols = arrayOf(FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DATE_TAKEN, FileColumns.DATE_ADDED, FileColumns.DURATION, FileColumns.DATE_MODIFIED, FileColumns.DISPLAY_NAME, FileColumns.IS_FAVORITE, FileColumns.RELATIVE_PATH)
    val where = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})" +
        if (favoritesOnly) "" else " AND ${FileColumns.RELATIVE_PATH} NOT LIKE 'Android/media/%' AND ${FileColumns.RELATIVE_PATH} NOT LIKE 'Android/data/%'"
    val args = Bundle().apply {
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where)
        if (favoritesOnly) putInt(MediaStore.QUERY_ARG_MATCH_FAVORITE, MediaStore.MATCH_ONLY)
    }
    val motion = traced("motionQuery") { motion(context) }
    traced("mediaQuery") {
        context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, args, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getLong(0) in motion.clips) continue
                val video = c.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO
                val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val date = if (c.isNull(2)) fallbackDate(c.getString(6), c.getLong(3), c.getLong(5), zone) else c.getLong(2)
                tiles += Tile(c.getLong(0), ContentUris.withAppendedId(base, c.getLong(0)), date, if (video) c.getLong(4) else null, c.getInt(7) != 0, motion = c.getLong(0) in motion.photos, modified = c.getLong(5), real = !c.isNull(2) && !isScreenshotPath(c.getString(8)))
            }
        }
    }
    val today = LocalDate.now()
    val monthName = DateTimeFormatter.ofPattern("LLLL yyyy")
    val dayName = DateTimeFormatter.ofPattern("EEE, d MMM")
    val out = mutableListOf<TimelineItem>()
    var month: YearMonth? = null
    var day: LocalDate? = null
    traced("dayGroups") {
        for (t in tiles.sortedByDescending { it.date }) {
            val d = Instant.ofEpochMilli(t.date).atZone(zone).toLocalDate()
            if (YearMonth.from(d) != month) {
                month = YearMonth.from(d)
                out += Header("m$month", monthName.format(d), true)
            }
            if (d != day) {
                day = d
                out += Header("d$d", if (d == today) "Today" else if (d == today.minusDays(1)) "Yesterday" else dayName.format(d), false)
            }
            out += t
        }
    }
    return out
}

/**
 * Motion photos and the separate copies of their clips (Google Photos exports one as `x.jpg` + `x.mp4`, often in another
 * folder). A clip is a video of 4 s or less named like a photo that holds its own clip. [clips] maps a clip to its photo.
 */
class Motion(val photos: Set<Long>, val clips: Map<Long, Long>)

fun motion(context: Context, trashed: Boolean = false): Motion {
    val photos = HashMap<String, Long>()
    val videos = mutableListOf<Pair<String, Long>>()
    // MediaStore's hidden flag: 2 is a photo with its clip inside. Only the files URI reads it; a MediaStore that refuses it marks nothing.
    val where = "_special_format = 2 OR (${FileColumns.MEDIA_TYPE} = ${FileColumns.MEDIA_TYPE_VIDEO} AND ${FileColumns.DURATION} <= 4000)"
    val args = Bundle().apply {
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where)
        if (trashed) putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
    }
    runCatching {
        context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf(FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DISPLAY_NAME), args, null)?.use { c ->
            while (c.moveToNext()) {
                val stem = c.getString(2)?.substringBeforeLast('.')?.lowercase() ?: continue
                if (c.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO) videos += stem to c.getLong(0) else photos[stem] = c.getLong(0)
            }
        }
    }.onFailure { AppLog.w("motion photos", it) }
    return Motion(photos.values.toSet(), videos.mapNotNull { (stem, id) -> photos[stem]?.let { id to it } }.toMap())
}

/** The tiles' uris plus the separate clips of the motion photos among them: a clip goes where its photo goes (trash, restore, delete, move). */
fun withClips(context: Context, tiles: List<Tile>, trashed: Boolean = false): List<Uri> {
    if (tiles.none { it.motion }) return tiles.map { it.uri }
    val ids = tiles.mapTo(HashSet()) { it.id }
    return tiles.map { it.uri } + motion(context, trashed).clips.filterValues { it in ids }.keys.map { ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, it) }
}

/** A trashed photo or video, and the days it has left before Android deletes it for good. */
class Trashed(val tile: Tile, val daysLeft: Int)

/** Everything in the phone's own trash, the fewest days left last. Our app never keeps its own trash. */
fun trash(context: Context): List<Trashed> {
    val cols = arrayOf(FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DURATION, FileColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_EXPIRES, FileColumns.DATE_MODIFIED)
    val args = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY) }
    val out = mutableListOf<Pair<Long, Trashed>>()
    val now = System.currentTimeMillis()
    val motion = motion(context, trashed = true) // a trashed photo's clip went with it, and comes back with it
    context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, args, null)?.use { c ->
        while (c.moveToNext()) {
            if (c.getLong(0) in motion.clips) continue
            val video = c.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val id = c.getLong(0)
            // DATE_EXPIRES is in seconds, every other MediaStore date is in milliseconds
            val expires = if (c.isNull(4)) 0L else c.getLong(4)
            val daysLeft = ((expires * 1000 - now).coerceAtLeast(0) / 86_400_000L).toInt()
            out += expires to Trashed(Tile(id, ContentUris.withAppendedId(base, id), c.getLong(3), if (video) c.getLong(2) else null, motion = id in motion.photos, modified = c.getLong(5)), daysLeft)
        }
    }
    // whole days tie for a day of deletes, so the exact expiry breaks the tie: the newest delete first
    return out.sortedByDescending { it.first }.map { it.second }
}

/** The given MediaStore ids as tiles, photos and videos, newest first, with the same date rules as the timeline. Ids MediaStore no longer has are dropped. */
fun photosByIds(context: Context, ids: List<Long>): List<Tile> {
    if (ids.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val out = mutableListOf<Tile>()
    val cols = arrayOf(FileColumns._ID, FileColumns.DATE_TAKEN, FileColumns.DATE_ADDED, FileColumns.DURATION, FileColumns.DATE_MODIFIED, FileColumns.DISPLAY_NAME, FileColumns.IS_FAVORITE, FileColumns.MEDIA_TYPE)
    // videos too: a person, pet or place grid shows the videos they are in
    val where = "${FileColumns._ID} IN (${ids.joinToString(",")}) AND ${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})"
    val args = Bundle().apply { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where) }
    val motion = motion(context).photos
    context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, args, null)?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            val collection = if (c.getInt(7) == FileColumns.MEDIA_TYPE_VIDEO) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val date = if (c.isNull(1)) fallbackDate(c.getString(5), c.getLong(2), c.getLong(4), zone) else c.getLong(1)
            out += Tile(id, ContentUris.withAppendedId(collection, id), date, if (c.isNull(3)) null else c.getLong(3), c.getInt(6) != 0, motion = id in motion, modified = c.getLong(4))
        }
    }
    return out.sortedByDescending { it.date }
}

/** Total bytes of the given MediaStore ids, for the select top bar's "18.4 MB" (one small query). */
fun selectedSize(context: Context, ids: Collection<Long>): Long {
    if (ids.isEmpty()) return 0L
    var total = 0L
    val args = Bundle().apply { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${FileColumns._ID} IN (${ids.joinToString(",")})") }
    context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf(MediaStore.MediaColumns.SIZE), args, null)?.use { c ->
        while (c.moveToNext()) if (!c.isNull(0)) total += c.getLong(0)
    }
    return total
}

/**
 * Writes MediaStore's own favorite flag. Throws SecurityException for photos the app does not own:
 * the caller then asks the user once through MediaStore.createFavoriteRequest.
 */
fun writeFavorite(context: Context, tile: Tile, favorite: Boolean) {
    context.contentResolver.update(tile.uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_FAVORITE, if (favorite) 1 else 0) }, null, null)
}
