package app.rsmusa.data

import android.content.ContentValues
import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A list the user made: its songs by file path, in the order they were added. */
data class Playlist(val id: Long, val name: String, val paths: List<String>)

/** The user's own playlists, kept by file path, apart from the library. */
@OptIn(ExperimentalCoroutinesApi::class)
object Playlists {
    private lateinit var db: PlaylistDb
    // One thread, so that the load and every change happen in the order asked for.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val _all = MutableStateFlow<List<Playlist>>(emptyList())
    val all: StateFlow<List<Playlist>> = _all

    fun init(context: Context) {
        db = PlaylistDb(context)
        change("playlists not read") {}
    }

    /** Makes a playlist called [name], holding [paths]. [onMade] gets its id, on the main thread. */
    fun create(name: String, paths: List<String> = emptyList(), onMade: (Long) -> Unit = {}) {
        scope.launch {
            try {
                val id = db.create(name, paths)
                _all.value = db.all()
                withContext(Dispatchers.Main) { onMade(id) }
            } catch (e: SQLException) {
                ErrorLog.add("playlist not saved", e)
            }
        }
    }

    fun rename(id: Long, name: String) = change("playlist not renamed") {
        db.rename(id, name)
    }

    fun remove(id: Long) = change("playlist not removed") {
        db.remove(id)
    }

    /** Takes [paths] out of the playlist. The files stay. */
    fun take(id: Long, paths: Set<String>) = change("playlist not saved") {
        db.take(id, paths)
    }

    /**
     * Gives the playlist the order [paths]. [seen] are the songs that were on screen: one of them
     * missing from [paths] was taken out. The others, such as files not on the phone now, stay, at the end.
     */
    fun order(id: Long, paths: List<String>, seen: Set<String>) = change("playlist not saved") {
        db.order(id, paths, seen)
    }

    /** Puts [paths] at the end of each playlist in [ids]; a song already there stays where it is. */
    fun add(ids: Set<Long>, paths: List<String>) = change("playlist not saved") {
        db.add(ids, paths)
    }

    private fun change(failed: String, edit: () -> Unit) {
        scope.launch {
            try {
                edit()
                _all.value = db.all()
            } catch (e: Exception) {
                ErrorLog.add(failed, e)
            }
        }
    }
}

private class PlaylistDb(context: Context) : SQLiteOpenHelper(context, "playlists.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE lists(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE entries(list INTEGER NOT NULL, path TEXT NOT NULL, UNIQUE(list, path))")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun create(name: String, paths: List<String>): Long {
        var id = 0L
        inOneGo { db ->
            val v = ContentValues()
            v.put("name", name)
            id = db.insertOrThrow("lists", null, v)
            insert(db, id, paths)
        }
        return id
    }

    fun rename(id: Long, name: String) = inOneGo { db ->
        val v = ContentValues()
        v.put("name", name)
        db.update("lists", v, "id = ?", arrayOf(id.toString()))
    }

    fun remove(id: Long) = inOneGo { db ->
        db.delete("entries", "list = ?", arrayOf(id.toString()))
        db.delete("lists", "id = ?", arrayOf(id.toString()))
    }

    fun take(id: Long, paths: Set<String>) = inOneGo { db ->
        for (path in paths) db.delete("entries", "list = ? AND path = ?", arrayOf(id.toString(), path))
    }

    fun order(id: Long, paths: List<String>, seen: Set<String>) = inOneGo { db ->
        val kept = ArrayList<String>()
        db.rawQuery("SELECT path FROM entries WHERE list = ? ORDER BY rowid", arrayOf(id.toString())).use { c ->
            while (c.moveToNext()) c.getString(0).let { if (it !in seen) kept.add(it) }
        }
        db.delete("entries", "list = ?", arrayOf(id.toString()))
        insert(db, id, paths + kept)
    }

    fun add(ids: Set<Long>, paths: List<String>) = inOneGo { db ->
        for (id in ids) insert(db, id, paths)
    }

    private fun insert(db: SQLiteDatabase, list: Long, paths: List<String>) {
        val v = ContentValues()
        v.put("list", list)
        for (path in paths) {
            v.put("path", path)
            db.insertWithOnConflict("entries", null, v, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    private fun inOneGo(work: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            work(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun all(): List<Playlist> {
        val paths = HashMap<Long, ArrayList<String>>()
        readableDatabase.rawQuery("SELECT list, path FROM entries ORDER BY rowid", null).use { c ->
            while (c.moveToNext()) paths.getOrPut(c.getLong(0)) { ArrayList() }.add(c.getString(1))
        }
        return readableDatabase.rawQuery("SELECT id, name FROM lists ORDER BY id", null).use { c ->
            val out = ArrayList<Playlist>(c.count)
            while (c.moveToNext()) out.add(Playlist(c.getLong(0), c.getString(1), paths[c.getLong(0)].orEmpty()))
            out
        }
    }
}
