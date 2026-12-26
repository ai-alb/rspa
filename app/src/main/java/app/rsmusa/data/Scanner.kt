package app.rsmusa.data

import android.content.Context
import android.provider.MediaStore

/**
 * Lists audio and its tags from Android's index. Android fills the index with the same platform reader
 * the app would use, so no file is opened to list them.
 */
object Scanner {
    private const val PROGRESS_EVERY = 100

    /** [onRow] is told every so often how far the listing is: songs read, songs in all, one's path. */
    fun list(context: Context, onRow: (Int, Int, String) -> Unit): List<Song> {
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
            MediaStore.Audio.Media.ALBUM_ARTIST,
            MediaStore.Audio.Media.COMPOSER,
            MediaStore.Audio.Media.GENRE,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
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
                        title = c.getString(2)?.trim()?.takeIf { it.isNotEmpty() } ?: fileName,
                        artist = known(c.getString(3)),
                        album = known(c.getString(4)),
                        albumId = c.getLong(5),
                        durationMs = c.getLong(6),
                        modified = c.getLong(7),
                        size = c.getLong(8),
                        tagged = true,
                        albumArtist = known(c.getString(9)),
                        composer = known(c.getString(10)),
                        genre = known(c.getString(11)),
                        track = c.getInt(12),
                        year = c.getInt(13),
                        added = c.getLong(14),
                    ),
                )
                if (out.size % PROGRESS_EVERY == 0) onRow(out.size, c.count, path)
            }
            out
        }
    }

    /** Android's index has no year for an ID3 2.4 tag: an MP3 file's own year, or 0. Reads the disk. */
    fun year(path: String): Int =
        if (!path.endsWith(".mp3", ignoreCase = true)) 0
        else Id3Art.text(path).date?.take(4)?.toIntOrNull() ?: 0

    private fun known(value: String?): String =
        if (value == null || value == MediaStore.UNKNOWN_STRING) "" else value.trim()
}
