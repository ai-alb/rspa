package app.rsmusa.data

import android.content.SharedPreferences
import android.database.sqlite.SQLiteException
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Reads from the files the years Android's index does not have. Opening thousands of files takes
 * long, so it is done after the library is shown, never as a part of listing it.
 */
object YearFill {
    /** The readers wait on the disk, so there are more of them than processor cores. */
    private val READERS = (Runtime.getRuntime().availableProcessors() * 2).coerceIn(8, 32)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var last: Job? = null

    /** Set in the preferences while no read is waiting; a scan after a cut-short one reads again. */
    // A new name makes every library read once more, for years only the old tag has.
    const val DONE = "years_read_v1"

    /** The calls of [start] that have not finished. */
    private var waiting = 0

    private const val EVERY = 50
    private const val SHOWN_MS = 8_000L

    private val _status = MutableStateFlow<String?>(null)

    /** Words for the screen while years are being read and shortly after, else null. */
    val status: StateFlow<String?> = _status

    /**
     * [done] gets the years found, by path, after any earlier call has finished. Call before the
     * songs of [paths] are saved, so that [DONE] is already cleared if the app dies from then on.
     */
    @Synchronized
    fun start(paths: List<String>, prefs: SharedPreferences, done: suspend (Map<String, Int>) -> Unit) {
        if (paths.isNotEmpty()) prefs.edit().putBoolean(DONE, false).commit()
        waiting++
        val before = last
        last = scope.launch {
            before?.join()
            val start = SystemClock.elapsedRealtime()
            // Only MP3 files are opened, so only they are counted.
            val files = paths.filter { it.endsWith(".mp3", ignoreCase = true) }
            if (files.isNotEmpty()) _status.value = "Reading years: 0 / ${files.size}"
            val read = AtomicInteger()
            val years = ConcurrentHashMap<String, Int>()
            val next = AtomicInteger()
            // Returns once every reader has run out of files.
            coroutineScope {
                repeat(READERS) {
                    launch {
                        while (true) {
                            val path = files.getOrNull(next.getAndIncrement()) ?: break
                            ensureActive()
                            val year = Scanner.year(path)
                            if (year != 0) years[path] = year
                            val n = read.incrementAndGet()
                            if (n % EVERY == 0) _status.value = "Reading years: $n / ${files.size}"
                        }
                    }
                }
            }
            try {
                done(years)
                finished(prefs)
            } catch (e: SQLiteException) {
                // Disk full, say. Not marked as done, so the years are read again at the next start.
            }
            if (files.isNotEmpty()) {
                val seconds = "%.1f".format((SystemClock.elapsedRealtime() - start) / 1000f)
                val words = "Years read: ${files.size} MP3s, ${years.size} with a year, $seconds s"
                _status.value = words
                // Aside, so that a later read does not wait for the words to go.
                scope.launch {
                    delay(SHOWN_MS)
                    _status.compareAndSet(words, null)
                }
            }
        }
    }

    @Synchronized
    private fun finished(prefs: SharedPreferences) {
        if (--waiting == 0) prefs.edit().putBoolean(DONE, true).apply()
    }
}
