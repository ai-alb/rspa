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

data class Stat(val favorite: Boolean = false, val plays: Int = 0, val lastPlayed: Long = 0)

/** What the user did with each song: heart, plays, last play. Kept by file path, apart from the library. */
@OptIn(ExperimentalCoroutinesApi::class)
object Stats {
    private lateinit var db: StatsDb
    private lateinit var app: Context
    // One thread, so that the load and every change happen in the order asked for.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val _all = MutableStateFlow<Map<String, Stat>>(emptyMap())
    val all: StateFlow<Map<String, Stat>> = _all

    fun init(context: Context) {
        app = context.applicationContext
        db = StatsDb(context)
        scope.launch {
            try {
                _all.value = db.all()
            } catch (e: Exception) {
            }
        }
    }

    fun toggleFavorite(path: String) = change(path) { it.copy(favorite = !it.favorite) }

    fun setFavorite(paths: List<String>, on: Boolean) {
        scope.launch {
            try {
                val changed = paths.associateWith { (_all.value[it] ?: Stat()).copy(favorite = on) }
                db.putAll(changed)
                _all.value = _all.value + changed
            } catch (e: Exception) {
                app.saveFailed("Play data")
            }
        }
    }

    /** Forgets the plays of [paths]: count, last play and dated plays. Hearts stay. */
    fun clearHistory(paths: List<String>) {
        scope.launch {
            try {
                val changed = paths.mapNotNull { path ->
                    _all.value[path]?.let { path to it.copy(plays = 0, lastPlayed = 0) }
                }.toMap()
                db.clearHistory(paths, changed)
                _all.value = _all.value + changed
            } catch (e: Exception) {
                app.saveFailed("Play data")
            }
        }
    }

    /** Carries hearts and plays over to the new paths of moved files ([paths]: old to new). */
    fun moved(paths: Map<String, String>) {
        val kept = HashMap(paths)
        scope.launch {
            try {
                db.moved(kept)
                _all.value = db.all()
            } catch (e: Exception) {
            }
        }
    }

    /** As [moved], written before it returns and not yet shown. Not for the main thread. */
    fun carry(paths: Map<String, String>) {
        try {
            db.moved(paths)
        } catch (e: Exception) {
        }
    }

    fun started(path: String) = change(path) { it.copy(lastPlayed = System.currentTimeMillis()) }

    fun finished(path: String) {
        val at = System.currentTimeMillis()
        // Logged before the count changes, so whoever sees the new count also finds the play.
        scope.launch {
            try {
                db.addPlay(path, at)
            } catch (e: Exception) {
            }
        }
        change(path) { it.copy(plays = it.plays + 1) }
    }

    /** How often each song was played to its end at or after [from]. Plays are dated from v0.37 on. */
    suspend fun playsSince(from: Long): Map<String, Int> = withContext(Dispatchers.IO) {
        try {
            db.playsSince(from)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun change(path: String, edit: (Stat) -> Stat) {
        scope.launch {
            try {
                val new = edit(_all.value[path] ?: Stat())
                db.put(path, new)
                _all.value = _all.value + (path to new)
            } catch (e: Exception) {
                app.saveFailed("Play data")
            }
        }
    }
}

private class StatsDb(context: Context) : SQLiteOpenHelper(context, "stats.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE stats(path TEXT PRIMARY KEY, favorite INTEGER NOT NULL, " +
                "plays INTEGER NOT NULL, last_played INTEGER NOT NULL)",
        )
        createPlays(db)
    }

    /** Moved files are looked up by path. Without the index that is only slower. */
    override fun onOpen(db: SQLiteDatabase) {
        if (db.isReadOnly) return
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS plays_path ON plays(path)")
        } catch (e: SQLException) {
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createPlays(db)
    }

    private fun createPlays(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE plays(path TEXT NOT NULL, at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX plays_at ON plays(at)")
    }

    fun addPlay(path: String, at: Long) {
        val v = ContentValues()
        v.put("path", path)
        v.put("at", at)
        writableDatabase.insertOrThrow("plays", null, v)
    }

    fun playsSince(from: Long): Map<String, Int> =
        readableDatabase.rawQuery(
            "SELECT path, COUNT(*) FROM plays WHERE at >= ? GROUP BY path",
            arrayOf(from.toString()),
        ).use { c ->
            val out = HashMap<String, Int>(c.count)
            while (c.moveToNext()) out[c.getString(0)] = c.getInt(1)
            out
        }

    fun all(): Map<String, Stat> =
        readableDatabase.rawQuery("SELECT path, favorite, plays, last_played FROM stats", null).use { c ->
            val out = HashMap<String, Stat>(c.count)
            while (c.moveToNext()) out[c.getString(0)] = Stat(c.getInt(1) != 0, c.getInt(2), c.getLong(3))
            out
        }

    fun putAll(changed: Map<String, Stat>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((path, stat) in changed) put(path, stat)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearHistory(paths: List<String>, changed: Map<String, Stat>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // In batches: the table has no index by path, so one statement per song would be slow.
            for (batch in paths.chunked(500)) {
                val marks = batch.joinToString(",") { "?" }
                db.delete("plays", "path IN ($marks)", batch.toTypedArray())
            }
            for ((path, stat) in changed) put(path, stat)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun moved(paths: Map<String, String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val v = ContentValues()
            for ((old, new) in paths) {
                v.put("path", new)
                db.updateWithOnConflict("stats", v, "path = ?", arrayOf(old), SQLiteDatabase.CONFLICT_REPLACE)
                db.update("plays", v, "path = ?", arrayOf(old))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun put(path: String, stat: Stat) {
        val v = ContentValues()
        v.put("path", path)
        v.put("favorite", if (stat.favorite) 1 else 0)
        v.put("plays", stat.plays)
        v.put("last_played", stat.lastPlayed)
        writableDatabase.insertWithOnConflict("stats", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }
}
