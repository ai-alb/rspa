package app.rsmusa.data

import android.content.Context
import android.provider.MediaStore

/**
 * Lists audio and its tags from Android's index. Android fills the index with the same platform reader
 * the app would use, so no file is opened here.
 */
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
            MediaStore.Audio.Media.ALBUM_ARTIST,
            MediaStore.Audio.Media.COMPOSER,
            MediaStore.Audio.Media.GENRE,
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
                    ),
                )
            }
            out
        }
    }

    private fun known(value: String?): String =
        if (value == null || value == MediaStore.UNKNOWN_STRING) "" else value.trim()
}
