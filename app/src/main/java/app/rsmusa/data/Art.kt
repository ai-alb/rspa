package app.rsmusa.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Cover pictures, shrunk while decoding and kept in memory. */
object Art {
    private val thumbs = object : LruCache<Long, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: Bitmap) = value.allocationByteCount
    }
    private val none = HashSet<Long>()

    private fun key(song: Song) = if (song.albumId != 0L) song.albumId else -song.id

    fun cached(song: Song): Bitmap? = thumbs.get(key(song))

    suspend fun thumbnail(context: Context, song: Song, px: Int): Bitmap? {
        val key = key(song)
        thumbs.get(key)?.let { return it }
        synchronized(none) { if (key in none) return null }
        return withContext(Dispatchers.IO) {
            val bitmap = load(context, song, px)
            if (bitmap == null) synchronized(none) { none.add(key) } else thumbs.put(key, bitmap)
            bitmap
        }
    }

    /** The large player cover: the embedded picture if there is one. */
    suspend fun full(context: Context, song: Song, px: Int): Bitmap? = withContext(Dispatchers.IO) {
        embedded(song.path, px) ?: load(context, song, px)
    }

    private fun load(context: Context, song: Song, px: Int): Bitmap? = try {
        context.contentResolver.loadThumbnail(song.uri, Size(px, px), null)
    } catch (_: IOException) {
        null
    }

    private fun embedded(path: String, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            val bytes = r.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (_: RuntimeException) {
            null
        } finally {
            r.release()
        }
    }
}
