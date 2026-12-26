package app.rsmusa.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import java.io.IOException

/** A file another app has handed over. All of this reads the file: not for the main thread. */
object Outside {
    /** What the file says about itself, for a song the library does not have. */
    class Tags(val title: String, val artist: String, val album: String, val durationMs: Long, val picture: ByteArray?)

    /**
     * The library's song for [uri], or null. Other apps name files in their own ways, so this
     * tries Android's media id, then the path behind the opened file, then name and size.
     */
    fun find(context: Context, uri: Uri, songs: Songs): Song? {
        if (uri.authority == MediaStore.AUTHORITY) {
            // Its picker and download ids are not the audio ids, so the path is checked first.
            val byId = runCatching { ContentUris.parseId(uri) }.getOrNull()?.let { songs.byId[it] }
            if (byId != null && uri.pathSegments.contains("audio")) return byId
        }
        val path = if (uri.scheme == "file") uri.path else openedPath(context, uri)
        if (path != null) songs.all.firstOrNull { it.path == path }?.let { return it }
        val (name, size) = nameAndSize(context, uri) ?: return null
        val same = songs.all.filter { it.path.substringAfterLast('/') == name && (size <= 0 || it.size == size) }
        // Copies of one file are as good as each other; a name alone is not proof.
        return if (size > 0) same.firstOrNull() else same.singleOrNull()
    }

    fun tags(context: Context, uri: Uri): Tags {
        val name = nameAndSize(context, uri)?.first ?: uri.lastPathSegment.orEmpty()
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(context, uri)
            fun tag(key: Int) = reader.extractMetadata(key).orEmpty()
            Tags(
                tag(MediaMetadataRetriever.METADATA_KEY_TITLE).ifEmpty { name },
                tag(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                tag(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                tag(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull() ?: 0L,
                reader.embeddedPicture,
            )
        } catch (e: RuntimeException) {
            ErrorLog.add("preview: tags not read: $uri", e)
            Tags(name, "", "", 0L, null)
        } finally {
            reader.release()
        }
    }

    /** Where the opened file really is, if the other app handed over a plain file. */
    private fun openedPath(context: Context, uri: Uri): String? = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { Os.readlink("/proc/self/fd/${it.fd}") }
    } catch (_: IOException) {
        null
    } catch (_: ErrnoException) {
        null
    } catch (_: RuntimeException) {
        // The other app's provider can refuse in many ways; name and size are still to try.
        null
    }

    private fun nameAndSize(context: Context, uri: Uri): Pair<String, Long>? {
        if (uri.scheme == "file") {
            val file = java.io.File(uri.path ?: return null)
            return file.name to file.length()
        }
        return try {
            val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            context.contentResolver.query(uri, columns, null, null, null)?.use {
                if (!it.moveToFirst()) return@use null
                val name = it.getString(0) ?: return@use null
                name to if (it.isNull(1)) 0L else it.getLong(1)
            }
        } catch (_: RuntimeException) {
            null
        }
    }
}
