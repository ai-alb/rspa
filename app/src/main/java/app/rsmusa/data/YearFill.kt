package app.rsmusa.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Reads from the files the years Android's index does not have. Opening thousands of files takes
 * long, so it is done after the library is shown, never as a part of listing it.
 */
object YearFill {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var last: Job? = null

    /** [done] gets the years found, by path, after any earlier call has finished. */
    @Synchronized
    fun start(paths: List<String>, done: suspend (Map<String, Int>) -> Unit) {
        val before = last
        last = scope.launch {
            before?.join()
            val years = HashMap<String, Int>()
            for (path in paths) {
                ensureActive()
                val year = Scanner.year(path)
                if (year != 0) years[path] = year
            }
            done(years)
        }
    }
}
