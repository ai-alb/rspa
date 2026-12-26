package app.rsmusa.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executors

/** Crashes and failures, kept in a private file on the phone until the user copies them out. */
object ErrorLog {
    private const val MAX_BYTES = 200_000
    private const val MAX_TRACE = 8_000

    private lateinit var file: File
    private var header = ""
    private val disk = Executors.newSingleThreadExecutor()
    private val seen = HashSet<String>()

    fun init(context: Context) {
        file = File(context.filesDir, "errors.log")
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        header = "v${info.versionName}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}"
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Written here and now: the process is about to end.
            try {
                write(entry(System.currentTimeMillis(), "crash on thread ${thread.name}", error))
            } finally {
                previous?.uncaughtException(thread, error)
            }
        }
        disk.execute { exits(context) }
    }

    fun add(message: String, error: Throwable? = null) {
        Log.w("rsmusa", message, error)
        val text = entry(System.currentTimeMillis(), message, error)
        disk.execute { write(text) }
    }

    /** For a failure that would otherwise repeat each time a song is shown. Once per app start. */
    fun addOnce(message: String, error: Throwable? = null) {
        val fresh = synchronized(seen) { seen.add(message) }
        if (fresh) add(message, error)
    }

    @Synchronized
    fun read(): String = try {
        if (file.isFile) file.readText() else ""
    } catch (e: IOException) {
        "Log not read: ${e.message}"
    }

    @Synchronized
    fun clear() {
        if (file.exists() && !file.delete()) Log.w("rsmusa", "log not cleared")
        synchronized(seen) { seen.clear() }
    }

    private fun entry(at: Long, message: String, error: Throwable?, head: String = header): String {
        val time = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val trace = error?.stackTraceToString()?.take(MAX_TRACE).orEmpty()
        return "$time, $head\n$message\n$trace\n"
    }

    @Synchronized
    private fun write(text: String) {
        try {
            // Full: the older half goes.
            if (file.length() > MAX_BYTES) {
                val old = file.readText()
                file.writeText(old.substring(old.length / 2))
            }
            file.appendText(text)
        } catch (e: IOException) {
            Log.w("rsmusa", "log not written", e)
        }
    }

    /** Ends the app could not record itself: not responding, native crash, killed by Android. */
    private fun exits(context: Context) {
        val manager = context.getSystemService(ActivityManager::class.java)
        val store = context.getSharedPreferences("log", Context.MODE_PRIVATE)
        val last = store.getLong("exit", 0)
        val exits = manager.getHistoricalProcessExitReasons(context.packageName, 0, 10)
        for (exit in exits.asReversed()) {
            if (exit.timestamp <= last) continue
            val kind = when (exit.reason) {
                ApplicationExitInfo.REASON_ANR -> "not responding"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
                ApplicationExitInfo.REASON_SIGNALED -> "killed by signal ${exit.status}"
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "used too much"
                else -> continue
            }
            // Android keeps these, also over a clearing of the app's storage, without the app's
            // version: the running one is not to be put on them.
            val message = "earlier run ended: $kind ${exit.description.orEmpty()}"
            write(entry(exit.timestamp, message, null, "from Android's history"))
        }
        exits.firstOrNull()?.let { store.edit().putLong("exit", it.timestamp).apply() }
    }
}
