package app.memoria

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.Db
import app.memoria.data.FaceRow
import app.memoria.data.ObjectBoxRow
import app.memoria.data.PhotoClusterRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.PhotoTagRow
import app.memoria.data.PhotoVectorRow
import app.memoria.data.Tile
import app.memoria.data.Vault
import app.memoria.data.VaultItem
import app.memoria.data.VaultKeys
import app.memoria.data.VaultStore
import app.memoria.data.photosByIds
import app.memoria.data.thumbFile
import app.memoria.data.thumbKey
import app.memoria.data.thumbs
import app.memoria.data.vaultKeys
import app.memoria.data.writeThumb
import app.memoria.ui.people.faceBitmaps
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The locked folder's store against the emulator's MediaStore, with a random key in place of the phone's lock.
 * Runs on an emulator like `BehaviorTest`, never on the phone.
 */
class VaultStoreTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private val added = mutableListOf<Uri>()

    @Before fun unlock() {
        VaultStore.dir(context).run { deleteRecursively(); mkdirs() } // the key's first save makes it in the app
        vaultKeys = VaultKeys(VaultKeys.random())
    }

    @After fun clean() {
        added.forEach { runCatching { resolver.delete(it, null, null) } }
        VaultStore.dir(context).deleteRecursively()
        VaultStore.shareDir(context).deleteRecursively()
        vaultKeys = null
    }

    /** A locked photo holding [bytes], locked from the gallery as the app does it. */
    private fun lockedPhoto(name: String, bytes: ByteArray): VaultItem = runBlocking {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/VaultStoreTest/")
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!.also { added += it }
        resolver.openOutputStream(uri)!!.use { it.write(bytes) }
        VaultStore.lock(context, listOf(Tile(ContentUris.parseId(uri), uri, 0L, null))).items.single()
    }

    // Share hands out a plain copy of each locked file (mockup "Preparing to share"): its own name, type and bytes
    @Test fun share_givesEachFileWithItsNameAndBytes() = runBlocking {
        val files = listOf("vaultstore-a-${System.nanoTime()}.jpg", "vaultstore-b-${System.nanoTime()}.jpg")
            .associateWith { n -> ByteArray(200_000) { (it * 31 + n.length).toByte() } }
        val items = files.map { (name, bytes) -> lockedPhoto(name, bytes) }

        val uris = VaultStore.share(context, items)
        val got = uris.associate { uri ->
            assertEquals("image/jpeg", resolver.getType(uri))
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }
            name to resolver.openInputStream(uri)!!.use { it.readBytes() }
        }
        assertEquals(files.keys, got.keys)
        files.forEach { (name, bytes) -> assertArrayEquals(name, bytes, got[name]) }
    }

    // Cancel while preparing: the copies made so far are deleted, none is left in the cache
    @Test fun share_cancelled_leavesNoCopy() = runBlocking {
        val item = lockedPhoto("vaultstore-${System.nanoTime()}.jpg", ByteArray(1 shl 20) { it.toByte() })
        var reports = 0

        val result = runCatching { VaultStore.share(context, listOf(item), progress = { _, _ -> reports++ }, cancelled = { reports > 3 }) }
        assertTrue(result.exceptionOrNull() is IOException)
        assertTrue(VaultStore.shareDir(context).walk().none { it.isFile })
    }

    // Cancel while moving out: the file stays locked, and no copy, whole or half, is left in the gallery
    @Test fun moveOut_cancelled_keepsItLocked() = runBlocking {
        val name = "vaultstore-${System.nanoTime()}.jpg"
        val item = lockedPhoto(name, ByteArray(1 shl 20) { it.toByte() })
        resolver.delete(added.last(), null, null) // Android said yes: only the vault holds it
        var reports = 0

        val result = runCatching { VaultStore.moveOut(context, listOf(item), progress = { _, _ -> reports++ }, cancelled = { reports > 3 }) }
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(1, VaultStore.items(context).size)
        val byName = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.DISPLAY_NAME} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(name))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, byName, null)!!.use { assertEquals(0, it.count) }
    }

    // A browser download sits in Download/, a folder the gallery's photo table refuses for a new file
    @Test fun moveOut_photoFromDownload_landsInPictures() = runBlocking {
        val name = "vaultstore-${System.nanoTime()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/")
        }
        val download = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!.also { added += it }
        resolver.openOutputStream(download)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val id = ContentUris.parseId(download)
        val batch = VaultStore.lock(context, listOf(Tile(id, ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id), 0L, null)))
        assertEquals("Download/", batch.items.single().folder)

        assertEquals(1, VaultStore.moveOut(context, batch.items))
        val back = resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns._ID} != ?", arrayOf(name, "$id"), null,
        )!!.use { c -> List(c.count) { c.moveToNext(); ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)) to c.getString(1) } }
        added += back.map { it.first }
        assertEquals(listOf("Pictures/Download/"), back.map { it.second })
    }

    // A photo with no EXIF date and none in its name is dated by its file: Move out must keep that date
    @Test fun moveOut_photoWithoutExif_keepsItsDate() = runBlocking {
        val name = "vaultstore-${System.nanoTime()}.png"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/VaultStoreTest/")
        }
        val photo = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!.also { added += it }
        resolver.openOutputStream(photo)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val taken = 1_500_000_000_000L
        val batch = VaultStore.lock(context, listOf(Tile(ContentUris.parseId(photo), photo, taken, null)))
        resolver.delete(photo, null, null)

        assertEquals(1, VaultStore.moveOut(context, batch.items))
        val back = resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf(name), null,
        )!!.use { c -> List(c.count) { c.moveToNext(); c.getLong(0) } }
        added += back.map { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it) }
        // The date the grid shows, by the timeline's own rules
        assertEquals(listOf(taken), photosByIds(context, back).map { it.date })
    }

    // The grid saved this photo's tile in the cache folder (and memory): once it is locked, no plain picture of it may stay outside the vault
    @Test fun commit_removesTheGridTileOfALockedPhoto() = runBlocking {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "vaultstore-${System.nanoTime()}.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/VaultStoreTest/")
        }
        val photo = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!.also { added += it }
        resolver.openOutputStream(photo)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val tile = Tile(ContentUris.parseId(photo), photo, 0L, null, modified = 5)
        val tileFile = thumbFile(context, tile, 100)
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        writeThumb(context, tileFile, bitmap)
        thumbs.put(tile.thumbKey, bitmap)
        try {
            VaultStore.commit(context, VaultStore.lock(context, listOf(tile)))

            assertFalse("the tile file of a locked photo is still in the cache folder", tileFile.exists())
            assertNull("the tile of a locked photo is still in memory", thumbs.get(tile.thumbKey))
        } finally {
            tileFile.delete()
            thumbs.remove(tile.thumbKey)
        }
    }

    // Locking drops every index row of the photo and its face crops, not only its face and photo rows
    @Test fun commit_removesAllIndexRowsAndFaceCrops() = runBlocking {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "vaultstore-${System.nanoTime()}.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/VaultStoreTest/")
        }
        val photo = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!.also { added += it }
        resolver.openOutputStream(photo)!!.use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val id = ContentUris.parseId(photo)
        val dao = Db.get(context).index()
        val face = FaceRow(id = 999_000_000L + id, photoId = id, box = FloatArray(4), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(4), quality = 0.9f, thumb = ByteArray(1))
        dao.insert(PhotoRow(id, photo.toString(), PhotoKind.camera, objects = 1), listOf(face))
        dao.insertVector(PhotoVectorRow(id, 1, floatArrayOf(1f, 0f)))
        dao.insertTags(listOf(PhotoTagRow(id, 7, "a 0.9")))
        dao.insertBoxes(listOf(ObjectBoxRow(photoId = id, cls = 16, score = 0.7f, box = FloatArray(4))))
        dao.replaceClusters(emptyList(), listOf(PhotoClusterRow(id, id, 900)))
        faceBitmaps.put(face.id, Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImageBitmap())
        try {
            VaultStore.commit(context, VaultStore.lock(context, listOf(Tile(id, photo, 0L, null))))

            assertNull(dao.photoRow(id))
            assertNull(dao.thumb(face.id))
            assertNull(dao.vectorBytes(id))
            assertNull(dao.tagsOf(id, 7))
            assertTrue(dao.boxesOf(id).isEmpty())
            assertTrue(dao.clusters().none { it.photoId == id })
            assertNull(faceBitmaps.get(face.id))
        } finally {
            dao.deleteFaces(listOf(id))
            dao.deletePhotos(listOf(id))
            dao.deleteVectors(listOf(id))
            dao.deleteTags(listOf(id))
            dao.deleteBoxes(listOf(id))
            dao.deleteClusters(listOf(id))
            faceBitmaps.evictAll()
        }
    }

    // MediaStore's thumbnail is the camera's 320x240 preview: a locked tile showed it stretched and blurry
    @Test fun lock_photoWithSmallPreview_savesSharpThumb() {
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets.open("fixtures/jpg_o1_prev.jpg").use { it.readBytes() }
        val item = lockedPhoto("vaultstore-${System.nanoTime()}.jpg", bytes)

        val thumb = VaultStore.thumb(context, item.id)!!
        val tile = context.resources.displayMetrics.widthPixels / 3
        assertTrue("${thumb.width}x${thumb.height} for a $tile px tile", minOf(thumb.width, thumb.height) >= tile / 1.2f)
    }

    // Locked before the fix: the small stored thumbnail is made again from the locked photo and saved
    @Test fun thumb_smallStoredThumb_isMadeAgainFromThePhoto() {
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets.open("fixtures/jpg_o1_prev.jpg").use { it.readBytes() }
        val item = lockedPhoto("vaultstore-${System.nanoTime()}.jpg", bytes)
        val small = ByteArrayOutputStream().also { Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val file = VaultStore.thumbFile(context, item.n)
        Vault.encrypt(small.toByteArray().inputStream(), file, vaultKeys!!)
        val before = file.length()

        val thumb = VaultStore.thumb(context, item.id)!!
        val tile = context.resources.displayMetrics.widthPixels / 3
        assertTrue("${thumb.width}x${thumb.height} for a $tile px tile", minOf(thumb.width, thumb.height) >= tile / 1.2f)
        assertTrue("the new thumbnail is saved", file.length() > before)
    }
}
