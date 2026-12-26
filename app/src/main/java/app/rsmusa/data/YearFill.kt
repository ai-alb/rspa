package app.rsmusa.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reads from the files the years Android's index does not have. Opening thousands of files takes
 * long, so it is done after the library is shown, never as a part of listing it.
 */
object YearFill {
    /** The readers wait on the disk, so there are more of them than processor cores. */
    private val READERS = (Runtime.getRuntime().availableProcessors() * 2).coerceIn(8, 32)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var last: Job? = null

    /** [done] gets the years found, by path, after any earlier call has finished. */
    @Synchronized
    fun start(paths: List<String>, done: suspend (Map<String, Int>) -> Unit) {
        val before = last
        last = scope.launch {
            before?.join()
            val years = ConcurrentHashMap<String, Int>()
            val next = AtomicInteger()
            // Returns once every reader has run out of files.
            coroutineScope {
                repeat(READERS) {
                    launch {
                        while (true) {
                            val path = paths.getOrNull(next.getAndIncrement()) ?: break
                            ensureActive()
                            val year = Scanner.year(path)
                            if (year != 0) years[path] = year
                        }
                    }
                }
            }
            done(years)
        }
    }
}
