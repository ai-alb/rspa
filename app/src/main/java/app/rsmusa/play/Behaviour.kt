package app.rsmusa.play

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
    private const val NO_PLAY_AT_ZERO = "no_play_at_zero"
    private const val PAUSE_ON_MUTE = "pause_on_mute"
    private const val RESUME_ON_UNMUTE = "resume_on_unmute"
    private const val FOCUS_LEVEL = "focus_level"
    private const val RESUME_AFTER_CALL = "resume_after_call"
    private const val SHUFFLE_BELOW = "shuffle_below"
    private const val RANDOMIZE_BELOW = "randomize_below"
    private const val MERGE_QUEUES = "merge_queues"
    private const val SHUFFLE_SORT = "shuffle_sort_"
    private const val PLAY_PERCENT = "play_percent"
    private const val PLAY_ON_START = "play_on_start"
    private const val LOAD_ART = "load_art"
    private const val IDLE_CLOSE = "idle_close_minutes"
    private const val BUTTONS_SEEK = "buttons_seek"
    private const val FORWARD_SECONDS = "forward_seconds"
    private const val REWIND_SECONDS = "rewind_seconds"
    private const val REMEMBER_POSITIONS = "remember_positions"
    private const val EXTERNAL_CONTROL = "external_control"

    private const val PREVENT_AUTOPLAY = "prevent_autoplay"
    private const val STRICT_AUTOPLAY = "strict_autoplay"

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

    /** At volume zero: playing does not start, playback pauses, and a later turn up resumes it. */
    var noPlayAtZero by mutableStateOf(true)
        private set
    var pauseOnMute by mutableStateOf(true)
        private set
    var resumeOnUnmute by mutableStateOf(true)
        private set

    /** How far playback gives way to other sound, 0 to 4; see [FocusGuard]. */
    var focusLevel by mutableStateOf(3)
        private set
    var resumeAfterCall by mutableStateOf(true)
        private set

    /** Shuffle mode, and Randomize, leave what is before the current song as it is. */
    var shuffleBelow by mutableStateOf(false)
        private set
    var randomizeBelow by mutableStateOf(false)
        private set

    /** Playing a list again adds to its queue instead of replacing it. */
    var mergeQueues by mutableStateOf(false)
        private set

    /** How much of a song, in percent of its length, has to be heard for it to count as played. */
    var playPercent by mutableStateOf(30)
        private set
    var playOnStart by mutableStateOf(false)
        private set

    /** Off: no cover is read or drawn anywhere in the app. */
    var loadArt by mutableStateOf(true)
        private set

    /** Minutes without playing after which the app closes itself; 0 is never. */
    var idleCloseMinutes by mutableStateOf(5)
        private set

    /** Next and Previous outside the app move within the song. */
    var buttonsSeek by mutableStateOf(false)
        private set
    var forwardSeconds by mutableStateOf(10)
        private set
    var rewindSeconds by mutableStateOf(10)
        private set

    /** A song left in the middle starts there the next time; see [Positions]. */
    var rememberPositions by mutableStateOf(false)
        private set

    /** Other apps and devices may change repeat, shuffle and the heart; see [OutsideModes]. */
    var externalControl by mutableStateOf(true)
        private set

    /** What two and three presses of an earphone's button do: see [PRESS_NEXT] and its like. */
    var doublePress by mutableIntStateOf(PRESS_NEXT)
        private set
    var triplePress by mutableIntStateOf(PRESS_PREVIOUS)
        private set

    /** "Play" from outside the app is ignored at times; see [AutoplayGuard]. */
    var preventAutoplay by mutableStateOf(false)
        private set
    var strictAutoplay by mutableStateOf(false)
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
        doublePress = prefs.getInt("double_press", PRESS_NEXT)
        triplePress = prefs.getInt("triple_press", PRESS_PREVIOUS)
        noPlayAtZero = prefs.getBoolean(NO_PLAY_AT_ZERO, true)
        pauseOnMute = prefs.getBoolean(PAUSE_ON_MUTE, true)
        resumeOnUnmute = prefs.getBoolean(RESUME_ON_UNMUTE, true)
        focusLevel = prefs.getInt(FOCUS_LEVEL, 3)
        resumeAfterCall = prefs.getBoolean(RESUME_AFTER_CALL, true)
        shuffleBelow = prefs.getBoolean(SHUFFLE_BELOW, false)
        randomizeBelow = prefs.getBoolean(RANDOMIZE_BELOW, false)
        mergeQueues = prefs.getBoolean(MERGE_QUEUES, false)
        playPercent = prefs.getInt(PLAY_PERCENT, 30)
        playOnStart = prefs.getBoolean(PLAY_ON_START, false)
        loadArt = prefs.getBoolean(LOAD_ART, true)
        idleCloseMinutes = prefs.getInt(IDLE_CLOSE, 5)
        buttonsSeek = prefs.getBoolean(BUTTONS_SEEK, false)
        forwardSeconds = prefs.getInt(FORWARD_SECONDS, 10)
        rewindSeconds = prefs.getInt(REWIND_SECONDS, 10)
        rememberPositions = prefs.getBoolean(REMEMBER_POSITIONS, false)
        externalControl = prefs.getBoolean(EXTERNAL_CONTROL, true)
        preventAutoplay = prefs.getBoolean(PREVENT_AUTOPLAY, false)
        strictAutoplay = prefs.getBoolean(STRICT_AUTOPLAY, false)
    }

    fun usePreventAutoplay(on: Boolean) {
        preventAutoplay = on
        prefs.edit().putBoolean(PREVENT_AUTOPLAY, on).apply()
    }

    fun useStrictAutoplay(on: Boolean) {
        strictAutoplay = on
        prefs.edit().putBoolean(STRICT_AUTOPLAY, on).apply()
    }

    fun useExternalControl(on: Boolean) {
        externalControl = on
        prefs.edit().putBoolean(EXTERNAL_CONTROL, on).apply()
    }

    fun useRememberPositions(on: Boolean) {
        rememberPositions = on
        prefs.edit().putBoolean(REMEMBER_POSITIONS, on).apply()
    }

    fun useLoadArt(on: Boolean) {
        loadArt = on
        prefs.edit().putBoolean(LOAD_ART, on).apply()
    }

    fun useButtonsSeek(on: Boolean) {
        buttonsSeek = on
        prefs.edit().putBoolean(BUTTONS_SEEK, on).apply()
    }

    fun useForwardSeconds(seconds: Int) {
        forwardSeconds = seconds
        prefs.edit().putInt(FORWARD_SECONDS, seconds).apply()
    }

    fun useRewindSeconds(seconds: Int) {
        rewindSeconds = seconds
        prefs.edit().putInt(REWIND_SECONDS, seconds).apply()
    }

    fun useIdleCloseMinutes(minutes: Int) {
        idleCloseMinutes = minutes
        prefs.edit().putInt(IDLE_CLOSE, minutes).apply()
    }

    fun usePlayPercent(percent: Int) {
        playPercent = percent
        prefs.edit().putInt(PLAY_PERCENT, percent).apply()
    }

    fun usePlayOnStart(on: Boolean) {
        playOnStart = on
        prefs.edit().putBoolean(PLAY_ON_START, on).apply()
    }

    fun useNoPlayAtZero(on: Boolean) {
        noPlayAtZero = on
        prefs.edit().putBoolean(NO_PLAY_AT_ZERO, on).apply()
    }

    fun usePauseOnMute(on: Boolean) {
        pauseOnMute = on
        prefs.edit().putBoolean(PAUSE_ON_MUTE, on).apply()
    }

    fun useResumeOnUnmute(on: Boolean) {
        resumeOnUnmute = on
        prefs.edit().putBoolean(RESUME_ON_UNMUTE, on).apply()
    }

    fun useFocusLevel(level: Int) {
        focusLevel = level
        prefs.edit().putInt(FOCUS_LEVEL, level).apply()
    }

    fun useResumeAfterCall(on: Boolean) {
        resumeAfterCall = on
        prefs.edit().putBoolean(RESUME_AFTER_CALL, on).apply()
    }

    fun useShuffleBelow(on: Boolean) {
        shuffleBelow = on
        prefs.edit().putBoolean(SHUFFLE_BELOW, on).apply()
    }

    fun useRandomizeBelow(on: Boolean) {
        randomizeBelow = on
        prefs.edit().putBoolean(RANDOMIZE_BELOW, on).apply()
    }

    /** The order inside one group of an advanced shuffle, [otherwise] until one is chosen. */
    fun shuffleSort(kind: String, otherwise: Int): Int = prefs.getInt(SHUFFLE_SORT + kind, otherwise)

    fun useShuffleSort(kind: String, choice: Int) {
        prefs.edit().putInt(SHUFFLE_SORT + kind, choice).apply()
    }

    fun useMergeQueues(on: Boolean) {
        mergeQueues = on
        prefs.edit().putBoolean(MERGE_QUEUES, on).apply()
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

    fun useDoublePress(choice: Int) {
        doublePress = choice
        prefs.edit().putInt("double_press", choice).apply()
    }

    fun useTriplePress(choice: Int) {
        triplePress = choice
        prefs.edit().putInt("triple_press", choice).apply()
    }

    fun useResumeOnWired(on: Boolean) {
        resumeOnWired = on
        prefs.edit().putBoolean(RESUME_ON_WIRED, on).apply()
    }
}
