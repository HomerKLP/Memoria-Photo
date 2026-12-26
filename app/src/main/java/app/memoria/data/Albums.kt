package app.memoria.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A device folder (MediaStore bucket) with its photos and videos, newest first. */
class Album(val id: Long, val name: String, val tiles: List<Tile>)

/** Device folders, biggest first. [bucket] keeps only that folder. Same date rules as the timeline. */
fun albums(context: Context, bucket: Long? = null): List<Album> {
    val zone = ZoneId.systemDefault()
    val rows = mutableListOf<Triple<Long, String, Tile>>()
    val cols = arrayOf(
        FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DATE_TAKEN, FileColumns.DATE_ADDED, FileColumns.DURATION, FileColumns.DATE_MODIFIED,
        FileColumns.DISPLAY_NAME, FileColumns.IS_FAVORITE, FileColumns.BUCKET_ID, FileColumns.BUCKET_DISPLAY_NAME,
    )
    var where = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})"
    if (bucket != null) where += " AND ${FileColumns.BUCKET_ID} = $bucket"
    val args = Bundle().apply { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where) }
    val motion = motion(context)
    context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, args, null)?.use { c ->
        while (c.moveToNext()) {
            if (c.getLong(0) in motion.clips) continue
            val video = c.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val date = if (c.isNull(2)) fallbackDate(c.getString(6), c.getLong(3), c.getLong(5), zone) else c.getLong(2)
            val tile = Tile(c.getLong(0), ContentUris.withAppendedId(base, c.getLong(0)), date, if (video) c.getLong(4) else null, c.getInt(7) != 0, motion = c.getLong(0) in motion.photos, modified = c.getLong(5))
            rows += Triple(c.getLong(8), c.getString(9) ?: "Other", tile)
        }
    }
    return rows.groupBy { it.first }
        .map { (id, r) -> Album(id, r[0].second, r.map { it.third }.sortedByDescending { it.date }) }
        .sortedByDescending { it.tiles.size }
}

/** The device folder (bucket) a photo or video sits in, with its display name, for the viewer's More. */
class TileAlbum(val id: Long, val name: String)

fun albumOf(context: Context, id: Long): TileAlbum? {
    val cols = arrayOf(FileColumns.BUCKET_ID, FileColumns.BUCKET_DISPLAY_NAME)
    val args = Bundle().apply { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${FileColumns._ID} = $id") }
    context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, args, null)?.use { c ->
        if (c.moveToFirst()) return TileAlbum(c.getLong(0), c.getString(1) ?: "Other")
    }
    return null
}

/** An album a photo can be moved to: its name, its MediaStore RELATIVE_PATH, a cover and a count. */
class MoveTarget(val name: String, val path: String, val cover: Tile?, val count: Int)

/**
 * The folders "Move to album" can offer: only DCIM and Pictures, where Android lets a move land, biggest
 * first, without [except] (the photo's own album, since moving there would do nothing). The path is the
 * folder's RELATIVE_PATH, which the move writes back.
 */
fun moveTargets(context: Context, except: Long): List<MoveTarget> {
    val zone = ZoneId.systemDefault()
    val cols = arrayOf(
        FileColumns._ID, FileColumns.MEDIA_TYPE, FileColumns.DATE_TAKEN, FileColumns.DATE_ADDED, FileColumns.DURATION, FileColumns.DATE_MODIFIED,
        FileColumns.IS_FAVORITE, FileColumns.BUCKET_ID, FileColumns.BUCKET_DISPLAY_NAME, FileColumns.RELATIVE_PATH, FileColumns.DISPLAY_NAME,
    )
    val where = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})" +
        " AND ${FileColumns.BUCKET_ID} != $except" +
        " AND (${FileColumns.RELATIVE_PATH} LIKE 'DCIM/%' OR ${FileColumns.RELATIVE_PATH} LIKE 'Pictures/%')"
    val args = Bundle().apply { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where) }
    val rows = mutableListOf<Triple<Long, Pair<String, String>, Tile>>()
    val clips = motion(context).clips
    context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, args, null)?.use { c ->
        while (c.moveToNext()) {
            if (c.getLong(0) in clips) continue
            val video = c.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val date = if (c.isNull(2)) fallbackDate(c.getString(10) ?: "", c.getLong(3), c.getLong(5), zone) else c.getLong(2)
            val tile = Tile(c.getLong(0), ContentUris.withAppendedId(base, c.getLong(0)), date, if (video) c.getLong(4) else null, c.getInt(6) != 0, modified = c.getLong(5))
            rows += Triple(c.getLong(7), (c.getString(8) ?: "Other") to (c.getString(9) ?: ""), tile)
        }
    }
    return rows.groupBy { it.first }
        .map { (_, r) -> MoveTarget(r[0].second.first, r[0].second.second, r.maxByOrNull { it.third.date }?.third, r.size) }
        .sortedByDescending { it.count }
}

/** Moves a photo or video into the folder at [path] (a MediaStore RELATIVE_PATH). Throws SecurityException when the file belongs to another app, so the caller asks Android for consent. */
fun movePhoto(context: Context, tile: Tile, path: String) {
    val values = ContentValues().apply { put(MediaStore.MediaColumns.RELATIVE_PATH, path) }
    context.contentResolver.update(tile.uri, values, null, null)
    // a motion photo's clip goes along; one the app may not write stays where it is, hidden all the same
    withClips(context, listOf(tile)).drop(1).forEach { runCatching { context.contentResolver.update(it, values, null, null) } }
}

/** [movePhoto] for each. Returns the ones Android must ask about first. Off the main thread: a few hundred take seconds. */
suspend fun movePhotos(context: Context, tiles: List<Tile>, path: String): List<Tile> =
    withContext(Dispatchers.IO) { tiles.filter { runCatching { movePhoto(context, it, path) }.isFailure } }

/** The display names of the device's folders (buckets), for the New album "this name is taken" check. */
fun albumNames(context: Context): Set<String> {
    val names = mutableSetOf<String>()
    val cols = arrayOf(FileColumns.BUCKET_DISPLAY_NAME)
    val where = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})"
    val args = Bundle().apply { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where) }
    context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, args, null)?.use { c ->
        while (c.moveToNext()) c.getString(0)?.let { names += it }
    }
    return names
}

/** Device folders in the user's order (a drag on Albums), then biggest first. */
suspend fun albumsInOrder(context: Context): List<Album> =
    withContext(Dispatchers.IO) { albums(context).byItemOrder(Db.get(context).index().itemOrder("albums")) { "${it.id}" } }

/** Every video, newest first, grouped by month name, and their total size in bytes. */
class Videos(val months: Map<String, List<Tile>>, val all: List<Tile>, val bytes: Long)

/** The videos in [albums], with their size from MediaStore. */
suspend fun videosIn(context: Context, albums: List<Album>): Videos = withContext(Dispatchers.IO) {
    val all = albums.flatMap { it.tiles }.filter { it.duration != null }.sortedByDescending { it.date }
    var bytes = 0L
    val clips = motion(context).clips
    context.contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.SIZE), null, null, null)?.use { c ->
        while (c.moveToNext()) if (c.getLong(0) !in clips) bytes += c.getLong(1)
    }
    val month = DateTimeFormatter.ofPattern("LLLL yyyy")
    val zone = ZoneId.systemDefault()
    Videos(all.groupBy { month.format(Instant.ofEpochMilli(it.date).atZone(zone)) }, all, bytes)
}
