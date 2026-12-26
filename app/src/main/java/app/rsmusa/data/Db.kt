package app.rsmusa.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** The saved library. Read whole at start, written in batches. */
class Db(context: Context) : SQLiteOpenHelper(context, "library.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE songs(id INTEGER PRIMARY KEY, path TEXT NOT NULL, title TEXT NOT NULL, " +
                "artist TEXT NOT NULL, album TEXT NOT NULL, album_id INTEGER NOT NULL, " +
                "duration INTEGER NOT NULL, modified INTEGER NOT NULL, size INTEGER NOT NULL, " +
                "tagged INTEGER NOT NULL)",
        )
        addTagColumns(db)
        addNumberColumns(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            addTagColumns(db)
            // Every file is read once more, for the new tags.
            db.execSQL("UPDATE songs SET tagged = 0")
        }
        // Left at zero until the scan at this start fills them.
        if (oldVersion < 3) addNumberColumns(db)
    }

    private fun addTagColumns(db: SQLiteDatabase) {
        for (name in listOf("album_artist", "composer", "genre")) {
            db.execSQL("ALTER TABLE songs ADD COLUMN $name TEXT NOT NULL DEFAULT ''")
        }
    }

    private fun addNumberColumns(db: SQLiteDatabase) {
        for (name in listOf("track", "year", "added")) {
            db.execSQL("ALTER TABLE songs ADD COLUMN $name INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun all(): List<Song> =
        readableDatabase.rawQuery(
            "SELECT id, path, title, artist, album, album_id, duration, modified, size, tagged, " +
                "album_artist, composer, genre, track, year, added FROM songs",
            null,
        ).use { c ->
            val out = ArrayList<Song>(c.count)
            while (c.moveToNext()) {
                out.add(
                    Song(
                        c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4),
                        c.getLong(5), c.getLong(6), c.getLong(7), c.getLong(8), c.getInt(9) != 0,
                        c.getString(10), c.getString(11), c.getString(12),
                        c.getInt(13), c.getInt(14), c.getLong(15),
                    ),
                )
            }
            out
        }

    fun apply(changed: List<Song>, removed: List<Long>) {
        if (changed.isEmpty() && removed.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val v = ContentValues()
            for (shown in changed) {
                val s = shown.asTagged()
                v.put("id", s.id)
                v.put("path", s.path)
                v.put("title", s.title)
                v.put("artist", s.artist)
                v.put("album", s.album)
                v.put("album_id", s.albumId)
                v.put("duration", s.durationMs)
                v.put("modified", s.modified)
                v.put("size", s.size)
                v.put("tagged", if (s.tagged) 1 else 0)
                v.put("album_artist", s.albumArtist)
                v.put("composer", s.composer)
                v.put("genre", s.genre)
                v.put("track", s.track)
                v.put("year", s.year)
                v.put("added", s.added)
                db.insertWithOnConflict("songs", null, v, SQLiteDatabase.CONFLICT_REPLACE)
            }
            for (id in removed) db.delete("songs", "id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
