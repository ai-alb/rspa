package app.rsmusa.data

import android.content.ContentValues
import android.content.Context
import android.database.SQLException
import android.database.DatabaseUtils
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
    private lateinit var app: Context
    // One thread, so that the load and every change happen in the order asked for.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val _all = MutableStateFlow<List<Playlist>>(emptyList())
    val all: StateFlow<List<Playlist>> = _all

    fun init(context: Context) {
        app = context.applicationContext
        db = PlaylistDb(context)
        change {}
    }

    /** Makes a playlist called [name], holding [paths]. [onMade] gets its id, on the main thread. */
    fun create(name: String, paths: List<String> = emptyList(), onMade: (Long) -> Unit = {}) {
        scope.launch {
            try {
                val id = db.create(name, paths)
                _all.value = db.all()
                withContext(Dispatchers.Main) { onMade(id) }
            } catch (e: SQLException) {
                app.saveFailed("Playlists")
            }
        }
    }

    fun rename(id: Long, name: String) = change {
        db.rename(id, name)
    }

    fun remove(id: Long) = change {
        db.remove(id)
    }

    /** Takes [paths] out of the playlist. The files stay. */
    fun take(id: Long, paths: Set<String>) = change {
        db.take(id, paths)
    }

    /** Points every playlist at the new paths of moved files ([paths]: old to new). */
    fun moved(paths: Map<String, String>) {
        val kept = HashMap(paths)
        change { db.moved(kept) }
    }

    /** As [moved], written before it returns and not yet shown. Not for the main thread. */
    fun carry(paths: Map<String, String>) {
        try {
            db.moved(paths)
        } catch (e: Exception) {
        }
    }

    /**
     * Gives the playlist the order [paths]. [seen] are the songs that were on screen: one of them
     * missing from [paths] was taken out. The others, such as files not on the phone now, stay, at the end.
     */
    fun order(id: Long, paths: List<String>, seen: Set<String>) = change {
        db.order(id, paths, seen)
    }

    /** Swaps the playlist with its neighbour, on screen only; [saveOrder] keeps it. False at an end. */
    fun move(id: Long, down: Boolean): Boolean {
        val list = _all.value.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = if (down) from + 1 else from - 1
        if (from < 0 || to !in list.indices) return false
        list[from] = list[to].also { list[to] = list[from] }
        _all.value = list
        return true
    }

    /** Keeps the playlists in the order they are in now. */
    fun saveOrder() {
        val ids = _all.value.map { it.id }
        change { db.sequence(ids) }
    }

    /** Puts [paths] at the end of each playlist in [ids]; a song already there stays where it is. */
    fun add(ids: Set<Long>, paths: List<String>) = change {
        db.add(ids, paths)
    }

    private fun change(edit: () -> Unit) {
        scope.launch {
            try {
                edit()
                _all.value = db.all()
            } catch (e: Exception) {
                app.saveFailed("Playlists")
            }
        }
    }
}

private class PlaylistDb(context: Context) : SQLiteOpenHelper(context, "playlists.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE lists(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, pos INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE entries(list INTEGER NOT NULL, path TEXT NOT NULL, UNIQUE(list, path))")
    }

    /** Moved files are looked up by path. Without the index that is only slower. */
    override fun onOpen(db: SQLiteDatabase) {
        if (db.isReadOnly) return
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS entries_path ON entries(path)")
        } catch (e: SQLException) {
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 2 added the user's own order. All zero leaves them as they were, by id.
        if (oldVersion < 2) db.execSQL("ALTER TABLE lists ADD COLUMN pos INTEGER NOT NULL DEFAULT 0")
    }

    fun create(name: String, paths: List<String>): Long {
        var id = 0L
        inOneGo { db ->
            val v = ContentValues()
            v.put("name", name)
            // After the last one.
            v.put("pos", DatabaseUtils.longForQuery(db, "SELECT IFNULL(MAX(pos), 0) + 1 FROM lists", null))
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

    fun sequence(ids: List<Long>) = inOneGo { db ->
        val v = ContentValues()
        ids.forEachIndexed { i, id ->
            v.put("pos", i + 1)
            db.update("lists", v, "id = ?", arrayOf(id.toString()))
        }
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

    fun moved(paths: Map<String, String>) = inOneGo { db ->
        val v = ContentValues()
        for ((old, new) in paths) {
            v.put("path", new)
            db.updateWithOnConflict("entries", v, "path = ?", arrayOf(old), SQLiteDatabase.CONFLICT_IGNORE)
            // Left over only where the list already had the new path.
            db.delete("entries", "path = ?", arrayOf(old))
        }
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
        return readableDatabase.rawQuery("SELECT id, name FROM lists ORDER BY pos, id", null).use { c ->
            val out = ArrayList<Playlist>(c.count)
            while (c.moveToNext()) out.add(Playlist(c.getLong(0), c.getString(1), paths[c.getLong(0)].orEmpty()))
            out
        }
    }
}
