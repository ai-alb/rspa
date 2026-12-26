package app.rsmusa.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * The library, sorted by title. [list] is what is shown: the songs in [folders] and below, or all of
 * them when [folders] is null. [all] and [byId] keep every song, so a playing queue stays whole.
 */
class Songs(val all: List<Song>, val folders: Set<String>?) {
    val list: List<Song> = if (folders == null) all else all.filter { inFolders(it.path, folders) }
    val byId: Map<Long, Song> = all.associateBy { it.id }
    val totalMs: Long = list.sumOf { it.durationMs }
}

/** Whether the file at [path] is in one of [folders] or in a folder below one. */
fun inFolders(path: String, folders: Set<String>): Boolean {
    var end = path.lastIndexOf('/')
    while (end > 0) {
        if (path.substring(0, end) in folders) return true
        end = path.lastIndexOf('/', end - 1)
    }
    return false
}

/** How long the last start and scan took, shown to the user. */
data class Timings(
    val loadMs: Long = 0,
    val listMs: Long = 0,
    val error: String? = null,
)

/**
 * How far a running scan is: [found] of [total] files are done. [path] is the folder last read,
 * empty before the first.
 */
data class ScanProgress(val found: Int = 0, val total: Int = 0, val path: String = "")

object Library {
    private lateinit var context: Context
    private lateinit var db: Db
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Scans only, so that they can be stopped without the rest. */
    private val scans = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanLock = Mutex()

    private val _songs = MutableStateFlow<Songs?>(null)
    /** Null until the saved library has been loaded. */
    val songs: StateFlow<Songs?> = _songs

    private val _timings = MutableStateFlow(Timings())
    val timings: StateFlow<Timings> = _timings

    private val _scanning = MutableStateFlow<ScanProgress?>(null)
    /** Null while no scan runs. */
    val scanning: StateFlow<ScanProgress?> = _scanning

    private lateinit var prefs: SharedPreferences
    /** The chosen folders, or null for all. Guarded by this object's lock. */
    private var folders: Set<String>? = null
    /** Kept while all folders are shown, so that the choice is still there later. */
    var chosenFolders: Set<String> = emptySet()
        private set

    fun init(app: Context) {
        context = app
        prefs = app.getSharedPreferences("library", Context.MODE_PRIVATE)
        chosenFolders = prefs.getStringSet("folders", null)?.toSet().orEmpty()
        folders = if (prefs.getBoolean("chosen", false)) chosenFolders else null
        db = Db(app)
        // Taken here, not inside the coroutine, so that a scan cannot start before the load.
        scanLock.tryLock()
        scope.launch {
            try {
                val start = SystemClock.elapsedRealtime()
                val saved = db.all()
                val read = SystemClock.elapsedRealtime() - start
                if (saved.isNotEmpty()) publish(sorted(saved))
                val load = SystemClock.elapsedRealtime() - start
                _timings.value = _timings.value.copy(loadMs = load)
                ErrorLog.add(
                    "library load: ${saved.size} songs from the app's saved copy, " +
                        "read $read ms, sorted and shown $load ms",
                )
            } finally {
                scanLock.unlock()
            }
        }
    }

    /** Looks for added, changed and removed files. Call once file access is granted. */
    fun rescan() {
        scans.launch {
            scanLock.lock()
            try {
                val start = SystemClock.elapsedRealtime()
                _scanning.value = ScanProgress()
                scan()
                // A scan with nothing new ends at once; its box stays long enough to be seen.
                delay(MIN_SCAN_MS - (SystemClock.elapsedRealtime() - start))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ErrorLog.add("scan failed", e)
                _timings.value = _timings.value.copy(error = e.message ?: e.javaClass.simpleName)
            } finally {
                // Lists wait for a first library, also after a scan that failed or was stopped.
                if (_songs.value == null) publish(emptyList())
                _scanning.value = null
                scanLock.unlock()
            }
        }
    }

    /** Stops the running scan. */
    fun cancelScan() {
        scans.coroutineContext.cancelChildren()
    }

    /**
     * Deletes the files of [songs] for good and drops them from the library. [onDone] runs on the
     * main thread with the ids that are gone and the number of files that could not be deleted.
     */
    fun delete(songs: List<Song>, onDone: (Set<Long>, Int) -> Unit) {
        scope.launch {
            val gone = HashSet<Long>()
            scanLock.lock()
            try {
                for (song in songs) if (deleteFile(song)) gone.add(song.id)
                if (gone.isNotEmpty()) {
                    synchronized(this@Library) {
                        _songs.value?.let { now -> publish(now.all.filter { it.id !in gone }) }
                    }
                    db.apply(emptyList(), gone.toList())
                }
            } catch (e: Exception) {
                ErrorLog.add("delete not saved", e)
            } finally {
                scanLock.unlock()
            }
            val failed = songs.count { it.id !in gone }
            withContext(Dispatchers.Main) { onDone(gone, failed) }
        }
    }

    /** True once the file is not there any more. Android's index row goes with it. */
    private fun deleteFile(song: Song): Boolean = try {
        val file = File(song.path)
        // The path in the condition guards against a stale id naming another file.
        context.contentResolver.delete(song.uri, "${MediaStore.Audio.Media.DATA} = ?", arrayOf(song.path))
        !file.exists() || file.delete()
    } catch (e: Exception) {
        ErrorLog.add("delete failed: ${song.path}", e)
        false
    }

    /** Shows only the chosen folders ([only]) or all of them. No file is touched. */
    @Synchronized
    fun chooseFolders(only: Boolean, chosen: Set<String>) {
        chosenFolders = chosen
        folders = if (only) chosen else null
        prefs.edit().putBoolean("chosen", only).putStringSet("folders", chosen).apply()
        _songs.value?.let { _songs.value = Songs(it.all, folders) }
    }

    @Synchronized
    private fun publish(all: List<Song>) {
        _songs.value = Songs(all, folders)
    }

    private suspend fun scan() {
        val start = SystemClock.elapsedRealtime()
        val old = _songs.value?.byId.orEmpty()
        val listed = Scanner.list(context)
        val queried = SystemClock.elapsedRealtime() - start
        currentCoroutineContext().ensureActive()
        val merged = listed.associateBy { it.id }
        val changed = merged.values.filter { old[it.id] != it }
        val removed = old.keys.filter { it !in merged }
        _scanning.value = ScanProgress(merged.size, merged.size, listed.lastOrNull()?.path.orEmpty().substringBeforeLast('/'))
        if (removed.isNotEmpty() || changed.isNotEmpty() || _songs.value == null) {
            publish(sorted(merged.values))
        }
        val shown = SystemClock.elapsedRealtime() - start
        db.apply(changed, removed)
        val total = SystemClock.elapsedRealtime() - start
        _timings.value = _timings.value.copy(listMs = total, error = null)
        // Counts of tags too, so that a fast scan can be seen to have read them.
        ErrorLog.add(
            "scan: ${merged.size} songs from Android's media index in $queried ms, no song file opened; " +
                "${changed.size} new or changed, ${removed.size} gone; sorted $shown ms, saved $total ms; " +
                "with artist ${merged.values.count { it.artist.isNotEmpty() }}, " +
                "album ${merged.values.count { it.album.isNotEmpty() }}, " +
                "genre ${merged.values.count { it.genre.isNotEmpty() }}, " +
                "composer ${merged.values.count { it.composer.isNotEmpty() }}",
        )
    }

    private fun sorted(songs: Collection<Song>): List<Song> {
        val collator = nameOrder()
        val keyed = songs.map { collator.getCollationKey(it.title) to it }
        return keyed.sortedBy { it.first }.map { it.second }
    }

    private const val MIN_SCAN_MS = 1000L
}
