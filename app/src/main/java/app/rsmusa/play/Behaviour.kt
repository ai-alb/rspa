package app.rsmusa.play

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How the app behaves towards the phone, as chosen in the settings. Saved. */
object Behaviour {
    private const val PAUSE_ON_DISCONNECT = "pause_on_disconnect"
    private const val STOP_ON_SWIPE = "stop_on_swipe"
    private const val PREVIOUS_ALWAYS = "previous_always"

    private lateinit var prefs: SharedPreferences

    var pauseOnDisconnect by mutableStateOf(true)
        private set
    var stopOnSwipe by mutableStateOf(false)
        private set

    /** Previous goes back a song even late in one, instead of starting it again. */
    var previousAlways by mutableStateOf(false)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("behaviour", Context.MODE_PRIVATE)
        pauseOnDisconnect = prefs.getBoolean(PAUSE_ON_DISCONNECT, true)
        stopOnSwipe = prefs.getBoolean(STOP_ON_SWIPE, false)
        previousAlways = prefs.getBoolean(PREVIOUS_ALWAYS, false)
    }

    /** The player is told by [Playback.setPauseOnDisconnect]. */
    fun usePauseOnDisconnect(on: Boolean) {
        pauseOnDisconnect = on
        prefs.edit().putBoolean(PAUSE_ON_DISCONNECT, on).apply()
    }

    fun useStopOnSwipe(on: Boolean) {
        stopOnSwipe = on
        prefs.edit().putBoolean(STOP_ON_SWIPE, on).apply()
    }

    fun usePreviousAlways(on: Boolean) {
        previousAlways = on
        prefs.edit().putBoolean(PREVIOUS_ALWAYS, on).apply()
    }
}
