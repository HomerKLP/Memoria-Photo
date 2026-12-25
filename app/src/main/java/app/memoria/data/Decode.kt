package app.memoria.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import app.memoria.ml.plainSource
import app.memoria.ml.turnedBy

/** The photo's halving step for the viewer: the short side stays at least the [screen]'s, the long side within the 4096 px GPU limit. */
internal fun viewerSample(w: Int, h: Int, screen: Int): Int {
    var s = 1
    while (minOf(w, h) / (s * 2) >= screen || maxOf(w, h) / s > 4096) s *= 2
    return s
}

/**
 * The photo at about screen size, as a hardware bitmap so it uploads here, not on the render thread mid-animation.
 * Halving lets the JPEG decoder skip work; the old exact 2560 px decoded a 12 MP photo whole (250 ms).
 */
internal fun viewerPhoto(context: Context, tile: Tile): Bitmap {
    if (tile.vault) return VaultStore.photo(context, tile.id) ?: error("no locked photo for ${tile.id}")
    val (source, turn) = plainSource(context.contentResolver, tile.uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val screen = context.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }
        decoder.setTargetSampleSize(viewerSample(info.size.width, info.size.height, screen))
    }.turnedBy(turn)
}

/**
 * A sharp first frame of the video: the poster the player starts over. The first, not "any" (-1), which may be
 * another frame, so the picture does not change when playback takes over.
 */
internal fun videoPoster(context: Context, tile: Tile, box: Int = 1440): Bitmap? = runCatching {
    MediaMetadataRetriever().use {
        if (tile.vault) {
            val keys = vaultKeys ?: error("the locked folder is locked")
            it.setDataSource(VaultMediaSource(Vault.open(VaultStore.file(context, -tile.id), keys)))
        } else it.setDataSource(context, tile.uri)
        it.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, box, box)
    }
}.getOrNull()

/** A video's width / height as the player shows it, its pixel ratio applied. 0: nothing known yet. */
internal fun videoAspectOf(width: Int, height: Int, pixelRatio: Float = 1f): Float =
    if (width <= 0 || height <= 0) 0f else width * pixelRatio / height
