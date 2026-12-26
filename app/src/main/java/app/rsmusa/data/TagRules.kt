package app.rsmusa.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The settings of the `Song library and tags` page. */
object TagRules {
    private const val AUTO_SCAN = "auto_scan"
    private const val EMBEDDED_FIRST = "embedded_lyrics_first"

    private lateinit var prefs: SharedPreferences

    /** Look for changed files whenever the app is opened. */
    var autoScan by mutableStateOf(true)
        private set

    /** Which words win where a song has both: those in its tag, or its `.lrc` file. */
    var embeddedFirst by mutableStateOf(true)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
        autoScan = prefs.getBoolean(AUTO_SCAN, true)
        embeddedFirst = prefs.getBoolean(EMBEDDED_FIRST, true)
    }

    fun useAutoScan(on: Boolean) {
        autoScan = on
        prefs.edit().putBoolean(AUTO_SCAN, on).apply()
    }

    fun useEmbeddedFirst(on: Boolean) {
        embeddedFirst = on
        prefs.edit().putBoolean(EMBEDDED_FIRST, on).apply()
    }
}
