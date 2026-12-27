package app.memoria.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.room.withTransaction
import app.memoria.AppLog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos

/** Bump when `towns.tsv` changes: the next run gives saved photos their new town once. */
const val TOWNS_VERSION = 1

/** GeoNames towns of 1000+ people; a town near a big city has the city's id and name (decisions.md). `assets/towns.tsv` comes from `bench/places.py towns`. */
class Towns(val id: IntArray, val name: Array<String>, val lat: FloatArray, val lon: FloatArray) {
    /** Index of the nearest town. */
    fun nearest(la: Double, lo: Double): Int {
        val k = cos(Math.toRadians(la)) // flat-earth distance: fine at town distances, and only the order matters
        var best = 0
        var bestD = Double.MAX_VALUE
        for (i in id.indices) {
            val dy = lat[i] - la
            if (dy * dy >= bestD) continue // too far north or south already: skips most of the list
            val dx = abs(lon[i] - lo).let { if (it > 180) 360 - it else it } * k
            val d = dy * dy + dx * dx
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    companion object {
        fun parse(lines: List<String>): Towns {
            val rows = lines.filter { it.isNotEmpty() }.map { it.split('\t') }
            return Towns(
                IntArray(rows.size) { rows[it][0].toInt() }, Array(rows.size) { rows[it][1] },
                FloatArray(rows.size) { rows[it][2].toFloat() }, FloatArray(rows.size) { rows[it][3].toFloat() },
            )
        }

        @Volatile private var loaded: Towns? = null

        /** Parsed once per process (~140k towns), kept for the next index run. Slow: never call it for a screen. */
        fun load(context: Context) = loaded ?: synchronized(this) {
            loaded ?: run {
                val start = System.nanoTime()
                parse(context.assets.open("towns.tsv").bufferedReader().readLines()).also {
                    loaded = it
                    AppLog.i("town list loaded in ${(System.nanoTime() - start) / 1_000_000} ms")
                }
            }
        }
    }
}

/** Gives placed photos and videos their town from [towns] again, from the saved GPS. Returns how many changed. */
suspend fun retown(db: Db, towns: Towns): Int {
    val dao = db.index()
    val moved = dao.placed().mapNotNull { p ->
        val t = towns.nearest(p.lat ?: return@mapNotNull null, p.lon ?: return@mapNotNull null)
        if (towns.id[t] == p.townId && towns.name[t] == p.town) null else p to t
    }
    db.withTransaction { for ((p, t) in moved) dao.setPlace(p.id, p.lat, p.lon, towns.id[t], towns.name[t]) }
    return moved.size
}

/** Photo GPS from the original file (MediaStore hides it since Android 10), null if it has none. Blocking. */
fun photoGps(context: Context, uri: Uri): Pair<Double, Double>? =
    runCatching { context.contentResolver.openInputStream(MediaStore.setRequireOriginal(uri))!!.use { ExifInterface(it) } }.getOrNull()?.let { photoGps(it) }

/** GPS from [exif], null if it has none. */
fun photoGps(exif: ExifInterface): Pair<Double, Double>? {
    val ll = exif.latLong ?: return null
    if (ll[0] == 0.0 && ll[1] == 0.0) return null // some cameras write 0,0 when they have no GPS
    return ll[0] to ll[1]
}

/** A town and its photos, newest first. [cover] is the photo the tagger finds most like a nice place, else the newest. */
class Place(val id: Int, val name: String, val tiles: List<Tile>, val cover: Tile? = null)

/** Towns of the indexed photos, most photos first. Photos only: videos have no town yet. [tiles] drops photos gone from the phone. */
fun places(rows: List<PhotoRow>, tiles: List<Tile>, scores: Map<Long, Float> = emptyMap()): List<Place> {
    val byId = tiles.associateBy { it.id }
    return rows.groupBy { it.townId!! }
        .mapNotNull { (id, r) -> r.mapNotNull { byId[it.id] }.takeIf { it.isNotEmpty() }?.let { t ->
            val sorted = t.sortedByDescending { it.date }
            Place(id, r[0].town!!, sorted, sorted.maxByOrNull { scores[it.id] ?: Float.NEGATIVE_INFINITY })
        } }
        .sortedByDescending { it.tiles.size }
}

/** A visit to a town: [tiles] are its photos, newest first. */
class Visit(val place: Place, val tiles: List<Tile>)

private fun Tile.day(zone: ZoneId) = Instant.ofEpochMilli(date).atZone(zone).toLocalDate()

/** The town with photos on the most days: the latest visit is never there. */
fun homeOf(places: List<Place>, zone: ZoneId = ZoneId.systemDefault()): Int? =
    places.maxWithOrNull(compareBy({ p -> p.tiles.distinctBy { it.day(zone) }.size }, { it.tiles.size }, { it.id }))?.id

/** The newest run of at least 10 photos in one town but [home], with no gap over 3 days. Never called a trip: photos can't tell one from a new home. */
fun latestVisit(places: List<Place>, home: Int?, zone: ZoneId = ZoneId.systemDefault()): Visit? {
    fun last(p: Place): Visit? {
        var from = 0
        for (i in 1..p.tiles.size) {
            if (i < p.tiles.size && p.tiles[i].day(zone) >= p.tiles[i - 1].day(zone).minusDays(3)) continue
            if (i - from >= 10) return Visit(p, p.tiles.subList(from, i))
            from = i
        }
        return null
    }
    return places.filter { it.id != home }.mapNotNull { last(it) }.maxByOrNull { it.tiles.first().date }
}

/** The line under a town's name on its scene: "240 photos · 6 videos · 2023 to 2026". */
fun placeNote(p: Place, zone: ZoneId = ZoneId.systemDefault()): String {
    val years = p.tiles.filter { it.date > 0 }.map { it.day(zone).year } // 0: no date
    val span = if (years.isEmpty()) "" else if (years.last() == years.first()) " · ${years.first()}" else " · ${years.last()} to ${years.first()}"
    return placeCounts(p) + span
}

fun placeCounts(p: Place): String {
    val videos = p.tiles.count { it.duration != null }
    return photosAndVideos(p.tiles.size - videos, videos)
}

/** Named people in at least 3 photos of [p], most photos first. No pets, nobody hidden, and not "Me": the row reads "With …". */
fun peopleIn(p: Place, people: List<Person>): List<Person> {
    val ids = p.tiles.mapTo(HashSet()) { it.id }
    return people.filter { !it.name.isNullOrBlank() && !it.name.equals("me", ignoreCase = true) && !it.hidden && !it.pet }
        .map { who -> who to who.faces.filter { it.sure && it.photoId in ids }.distinctBy { it.photoId }.size }
        .filter { it.second >= 3 }.sortedByDescending { it.second }.map { it.first }
}

/** "14 to 22 November"; the year only when it is not this one. */
fun Visit.dates(zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
    val from = tiles.last().day(zone)
    val to = tiles.first().day(zone)
    fun text(d: LocalDate, pattern: String) = DateTimeFormatter.ofPattern(pattern).format(d)
    val end = text(to, if (to.year == today.year && from.year == to.year) "d MMMM" else "d MMMM yyyy")
    return when {
        from == to -> end
        from.year != to.year -> "${text(from, "d MMMM yyyy")} to $end"
        from.month != to.month -> "${text(from, "d MMMM")} to $end"
        else -> "${from.dayOfMonth} to $end"
    }
}
