package app.rsmusa.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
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
    val tagMs: Long = 0,
    val tagged: Int = 0,
    val toTag: Int = 0,
    val error: String? = null,
)

/**
 * How far a running scan is: [found] of [total] files are done. [path] is the folder last read,
 * empty before the first.
 */
data class ScanProgress(val found: Int = 0, val total: Int = 0, val path: String = "")

@OptIn(ExperimentalCoroutinesApi::class)
object Library {
    private lateinit var context: Context
    private lateinit var db: Db
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Scans only, so that they can be stopped without the rest. */
    private val scans = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanLock = Mutex()
    private val tagThreads = Dispatchers.IO.limitedParallelism(TAG_THREADS)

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
                if (saved.isNotEmpty()) publish(sorted(saved))
                _timings.value = _timings.value.copy(loadMs = SystemClock.elapsedRealtime() - start)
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

    /** Stops the running scan. Files whose tags were not read yet are read by the next one. */
    fun cancelScan() {
        scans.coroutineContext.cancelChildren()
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
        val merged = HashMap<Long, Song>()
        val pending = ArrayList<Song>()
        val listed = Scanner.list(context)
        currentCoroutineContext().ensureActive()
        for (found in listed) {
            val before = old[found.id]
            val same = before != null && before.path == found.path &&
                before.modified == found.modified && before.size == found.size
            val song = if (same) before else found
            merged[song.id] = song
            if (!song.tagged) pending.add(song)
        }
        val removed = old.keys.filter { it !in merged }
        if (removed.isNotEmpty() || pending.isNotEmpty() || merged.size != old.size || _songs.value == null) {
            publish(sorted(merged.values))
        }
        db.apply(pending, removed)
        _timings.value = _timings.value.copy(
            listMs = SystemClock.elapsedRealtime() - start,
            tagged = 0,
            toTag = pending.size,
            error = null,
        )

        val tagStart = SystemClock.elapsedRealtime()
        // Files that need no reading count as found from the start.
        val known = merged.size - pending.size
        _scanning.value = ScanProgress(known, merged.size, listed.lastOrNull()?.path.orEmpty().substringBeforeLast('/'))
        var done = 0
        try {
            for (batch in pending.chunked(BATCH)) {
                val read = coroutineScope {
                    batch.map { async(tagThreads) { Scanner.readTags(it) } }.awaitAll()
                }
                db.apply(read, emptyList())
                for (song in read) merged[song.id] = song
                done += read.size
                _scanning.value = ScanProgress(known + done, merged.size, read.last().path.substringBeforeLast('/'))
                _timings.value = _timings.value.copy(
                    tagged = done,
                    tagMs = SystemClock.elapsedRealtime() - tagStart,
                )
                // Re-sorting is costly for a big library, so publish now and then.
                if (done % PUBLISH_EVERY == 0 || done == pending.size) publish(sorted(merged.values))
            }
        } finally {
            // A stopped scan keeps what it has read.
            if (done < pending.size && done % PUBLISH_EVERY != 0) publish(sorted(merged.values))
        }
    }

    private fun sorted(songs: Collection<Song>): List<Song> {
        val collator = nameOrder()
        val keyed = songs.map { collator.getCollationKey(it.title) to it }
        return keyed.sortedBy { it.first }.map { it.second }
    }

    private const val TAG_THREADS = 8
    private const val BATCH = 200
    private const val PUBLISH_EVERY = 1000
    private const val MIN_SCAN_MS = 1000L
}
