package app.rsmusa.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.provider.MediaStore

/** Lists audio from Android's index, then reads each new file's own tags. */
object Scanner {

    fun list(context: Context): List<Song> {
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.SIZE,
        )
        val cursor = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        ) ?: error("Android returned no media list")
        return cursor.use { c ->
            val out = ArrayList<Song>(c.count)
            while (c.moveToNext()) {
                val path = c.getString(1) ?: continue
                val fileName = path.substringAfterLast('/').substringBeforeLast('.')
                out.add(
                    Song(
                        id = c.getLong(0),
                        path = path,
                        title = c.getString(2)?.takeIf { it.isNotBlank() } ?: fileName,
                        artist = known(c.getString(3)),
                        album = known(c.getString(4)),
                        albumId = c.getLong(5),
                        durationMs = c.getLong(6),
                        modified = c.getLong(7),
                        size = c.getLong(8),
                        tagged = false,
                    ),
                )
            }
            out
        }
    }

    private fun known(value: String?): String =
        if (value == null || value == MediaStore.UNKNOWN_STRING) "" else value

    /** Returns the song corrected by the file's tags. A file that cannot be read keeps the index values. */
    fun readTags(song: Song): Song {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(song.path)
            fun tag(key: Int) = r.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
            song.copy(
                title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: song.title,
                artist = tag(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: song.artist,
                album = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: song.album,
                albumArtist = tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST).orEmpty(),
                composer = tag(MediaMetadataRetriever.METADATA_KEY_COMPOSER).orEmpty(),
                genre = tag(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty(),
                durationMs = tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: song.durationMs,
                tagged = true,
            )
        } catch (e: RuntimeException) {
            ErrorLog.add("tags not read: ${song.path}", e)
            song.copy(tagged = true)
        } finally {
            r.release()
        }
    }
}
