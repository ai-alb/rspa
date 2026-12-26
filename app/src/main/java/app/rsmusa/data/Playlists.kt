package app.rsmusa.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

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

    /** Makes a playlist called [name], holding [paths]. */
    fun create(name: String, paths: List<String> = emptyList()) = change("playlist not saved") {
        db.create(name, paths)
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

    fun create(name: String, paths: List<String>) = inOneGo { db ->
        val v = ContentValues()
        v.put("name", name)
        insert(db, db.insertOrThrow("lists", null, v), paths)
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
