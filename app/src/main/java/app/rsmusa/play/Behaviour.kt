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
    private const val BACK_THROUGH_TABS = "back_through_tabs"
    private const val CONFIRM_EXIT = "confirm_exit"
    private const val RESUME_AFTER_DISCONNECT_ONLY = "resume_after_disconnect_only"
    private const val RESUME_ON_BLUETOOTH = "resume_on_bluetooth"
    private const val RESUME_ON_WIRED = "resume_on_wired"

    private lateinit var prefs: SharedPreferences

    var pauseOnDisconnect by mutableStateOf(true)
        private set
    var stopOnSwipe by mutableStateOf(false)
        private set

    /** Previous goes back a song even late in one, instead of starting it again. */
    var previousAlways by mutableStateOf(false)
        private set

    /** Back returns to the tabs seen before; else to the player, and from there leaves. */
    var backThroughTabs by mutableStateOf(true)
        private set

    /** A Back that would leave the app asks for a second one. */
    var confirmExit by mutableStateOf(true)
        private set

    /** A connect only resumes what a disconnect paused. */
    var resumeAfterDisconnectOnly by mutableStateOf(false)
        private set
    var resumeOnBluetooth by mutableStateOf(false)
        private set
    var resumeOnWired by mutableStateOf(false)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("behaviour", Context.MODE_PRIVATE)
        pauseOnDisconnect = prefs.getBoolean(PAUSE_ON_DISCONNECT, true)
        stopOnSwipe = prefs.getBoolean(STOP_ON_SWIPE, false)
        previousAlways = prefs.getBoolean(PREVIOUS_ALWAYS, false)
        backThroughTabs = prefs.getBoolean(BACK_THROUGH_TABS, true)
        confirmExit = prefs.getBoolean(CONFIRM_EXIT, true)
        resumeAfterDisconnectOnly = prefs.getBoolean(RESUME_AFTER_DISCONNECT_ONLY, false)
        resumeOnBluetooth = prefs.getBoolean(RESUME_ON_BLUETOOTH, false)
        resumeOnWired = prefs.getBoolean(RESUME_ON_WIRED, false)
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

    fun useBackThroughTabs(on: Boolean) {
        backThroughTabs = on
        prefs.edit().putBoolean(BACK_THROUGH_TABS, on).apply()
    }

    fun useConfirmExit(on: Boolean) {
        confirmExit = on
        prefs.edit().putBoolean(CONFIRM_EXIT, on).apply()
    }

    fun useResumeAfterDisconnectOnly(on: Boolean) {
        resumeAfterDisconnectOnly = on
        prefs.edit().putBoolean(RESUME_AFTER_DISCONNECT_ONLY, on).apply()
    }

    fun useResumeOnBluetooth(on: Boolean) {
        resumeOnBluetooth = on
        prefs.edit().putBoolean(RESUME_ON_BLUETOOTH, on).apply()
    }

    fun useResumeOnWired(on: Boolean) {
        resumeOnWired = on
        prefs.edit().putBoolean(RESUME_ON_WIRED, on).apply()
    }
}
