package app.rsmusa.play

import android.os.SystemClock
import androidx.media3.common.C
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** How long the last song takes to fade out. */
private const val FADE_MS = 30_000f
private const val TICK_MS = 250L

/** When playing is to stop. */
sealed interface Sleep {
    val fade: Boolean

    /** [endsAt] is on the clock that runs on while the phone sleeps. */
    data class Time(val endsAt: Long, val lastToEnd: Boolean, override val fade: Boolean) : Sleep

    /** [left] songs still to end, the one playing among them. */
    data class Songs(val left: Int, override val fade: Boolean) : Sleep
}

/** The one sleep timer. Not saved. Use from the main thread only, like [Playback]. */
object SleepTimer {
    private val main = MainScope()
    private var job: Job? = null
    private val _state = MutableStateFlow<Sleep?>(null)
    val state: StateFlow<Sleep?> = _state

    fun set(sleep: Sleep) {
        reset()
        _state.value = sleep
        Playback.applyRules()
        job = main.launch {
            while (true) {
                tick()
                delay(TICK_MS)
            }
        }
    }

    fun reset() {
        job?.cancel()
        job = null
        _state.value = null
        Playback.player.volume = 1f
        Playback.applyRules()
    }

    /** Whether playing stops when the song now playing ends. */
    fun lastSong(): Boolean = when (val sleep = _state.value) {
        null -> false
        is Sleep.Time -> sleep.lastToEnd && SystemClock.elapsedRealtime() >= sleep.endsAt
        is Sleep.Songs -> sleep.left <= 1
    }

    /** A song has played to its end and playing goes on or could go on. */
    fun songPlayed() {
        val sleep = _state.value as? Sleep.Songs ?: return
        if (sleep.left <= 1) return
        _state.value = sleep.copy(left = sleep.left - 1)
        Playback.applyRules()
    }

    private fun tick() {
        val sleep = _state.value ?: return
        val player = Playback.player
        if (sleep is Sleep.Time && SystemClock.elapsedRealtime() >= sleep.endsAt) {
            if (!sleep.lastToEnd) {
                player.pause()
                reset()
                return
            }
            Playback.applyRules()
        }
        val length = player.duration
        player.volume = if (sleep.fade && lastSong() && length != C.TIME_UNSET) {
            ((length - player.currentPosition) / FADE_MS).coerceIn(0f, 1f)
        } else {
            1f
        }
    }
}
