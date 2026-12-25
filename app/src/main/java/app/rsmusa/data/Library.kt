package app.rsmusa.data

import android.content.Context
import android.icu.text.Collator
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** All songs, sorted by title, with lookup by id. */
class Songs(val list: List<Song>) {
    val byId: Map<Long, Song> = list.associateBy { it.id }
    val totalMs: Long = list.sumOf { it.durationMs }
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

@OptIn(ExperimentalCoroutinesApi::class)
object Library {
    private lateinit var context: Context
    private lateinit var db: Db
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanLock = Mutex()
    private val tagThreads = Dispatchers.IO.limitedParallelism(TAG_THREADS)

    private val _songs = MutableStateFlow<Songs?>(null)
    /** Null until the saved library has been loaded. */
    val songs: StateFlow<Songs?> = _songs

    private val _timings = MutableStateFlow(Timings())
    val timings: StateFlow<Timings> = _timings

    fun init(app: Context) {
        context = app
        db = Db(app)
        scope.launch {
            scanLock.withLock {
                val start = SystemClock.elapsedRealtime()
                val saved = db.all()
                if (saved.isNotEmpty()) _songs.value = sorted(saved)
                _timings.value = _timings.value.copy(loadMs = SystemClock.elapsedRealtime() - start)
            }
        }
    }

    /** Looks for added, changed and removed files. Call once file access is granted. */
    fun rescan() {
        scope.launch {
            if (!scanLock.tryLock()) {
                // The start-up load holds the lock for a moment; wait for it.
                scanLock.lock()
            }
            try {
                scan()
            } catch (e: Exception) {
                Log.e("rsmusa", "scan failed", e)
                _timings.value = _timings.value.copy(error = e.message ?: e.javaClass.simpleName)
                if (_songs.value == null) _songs.value = Songs(emptyList())
            } finally {
                scanLock.unlock()
            }
        }
    }

    private suspend fun scan() {
        val start = SystemClock.elapsedRealtime()
        val old = _songs.value?.byId.orEmpty()
        val merged = HashMap<Long, Song>()
        val pending = ArrayList<Song>()
        for (found in Scanner.list(context)) {
            val before = old[found.id]
            val same = before != null && before.path == found.path &&
                before.modified == found.modified && before.size == found.size
            val song = if (same && before != null) before else found
            merged[song.id] = song
            if (!song.tagged) pending.add(song)
        }
        val removed = old.keys.filter { it !in merged }
        if (removed.isNotEmpty() || pending.isNotEmpty() || merged.size != old.size || _songs.value == null) {
            _songs.value = sorted(merged.values)
        }
        db.apply(pending, removed)
        _timings.value = _timings.value.copy(
            listMs = SystemClock.elapsedRealtime() - start,
            tagged = 0,
            toTag = pending.size,
            error = null,
        )

        val tagStart = SystemClock.elapsedRealtime()
        var done = 0
        for (batch in pending.chunked(BATCH)) {
            val read = coroutineScope {
                batch.map { async(tagThreads) { Scanner.readTags(it) } }.awaitAll()
            }
            db.apply(read, emptyList())
            for (song in read) merged[song.id] = song
            done += read.size
            _timings.value = _timings.value.copy(
                tagged = done,
                tagMs = SystemClock.elapsedRealtime() - tagStart,
            )
            // Re-sorting is costly for a big library, so publish now and then.
            if (done % PUBLISH_EVERY == 0 || done == pending.size) _songs.value = sorted(merged.values)
        }
    }

    private fun sorted(songs: Collection<Song>): Songs {
        val collator = Collator.getInstance()
        val keyed = songs.map { collator.getCollationKey(it.title) to it }
        return Songs(keyed.sortedBy { it.first }.map { it.second })
    }

    private const val TAG_THREADS = 8
    private const val BATCH = 200
    private const val PUBLISH_EVERY = 1000
}
