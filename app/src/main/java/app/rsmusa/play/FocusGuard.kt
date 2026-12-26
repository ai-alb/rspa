package app.rsmusa.play

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * How playback gives way to other sound, by the chosen level: 0 never; 1 for calls; 2 also when
 * another app takes over for long; 3 also lower for short sounds; 4 pause for those instead.
 * Level 3 with resume after calls is the player library's own handling, and is left to it.
 */
object FocusGuard {
    private lateinit var player: ExoPlayer
    private lateinit var audio: AudioManager
    private var request: AudioFocusRequest? = null

    /** The last stop was made here, for a sound that will end. */
    private var pausedByFocus = false
    private var pausedForCall = false

    private val level get() = Behaviour.focusLevel
    private val byLibrary get() = level == 3 && Behaviour.resumeAfterCall

    /** Call once, from the main thread. Lives as long as the process. */
    fun watch(context: Context, player: ExoPlayer) {
        this.player = player
        audio = context.getSystemService(AudioManager::class.java)
        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    pausedByFocus = false
                    // Another listener may have paused again already.
                    if (playWhenReady && player.playWhenReady && !byLibrary) ask()
                }
            },
        )
        audio.addOnModeChangedListener(context.mainExecutor, ::modeChanged)
        apply()
    }

    /** Takes up the chosen level. */
    fun apply() {
        request?.let(audio::abandonAudioFocusRequest)
        request = null
        pausedByFocus = false
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            byLibrary,
        )
        if (!byLibrary && player.playWhenReady) ask()
    }

    /** A call starting or ending, which may not show as a change of audio focus. */
    private fun modeChanged(mode: Int) {
        when {
            mode == AudioManager.MODE_NORMAL -> if (pausedForCall) resume()
            level == 0 || byLibrary -> return
            player.playWhenReady -> pause(call = true)
            // Paused for the ringing before the call was known to be one.
            pausedByFocus -> pausedForCall = true
        }
    }

    private fun inCall() = audio.mode != AudioManager.MODE_NORMAL

    private fun ask() {
        if (level == 0) return
        val wanted = request ?: build().also { request = it }
        if (audio.requestAudioFocus(wanted) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) player.pause()
    }

    private fun build(): AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            // Level 3 lets the system lower the volume by itself; the others decide here.
            .setWillPauseWhenDucked(level != 3)
            .setOnAudioFocusChangeListener(::changed)
            .build()

    private fun changed(change: Int) {
        val call = inCall()
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> resume()
            AudioManager.AUDIOFOCUS_LOSS -> {
                if ((level >= 2 || call) && player.playWhenReady) pause(call)
                if (!call) pausedByFocus = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ->
                if ((level >= 3 || call) && player.playWhenReady) pause(call)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                if ((level == 4 || call) && player.playWhenReady) pause(call)
        }
    }

    private fun pause(call: Boolean) {
        player.pause()
        // Set afterwards: the pause itself clears it.
        pausedByFocus = true
        pausedForCall = call
    }

    private fun resume() {
        if (!pausedByFocus) return
        if (inCall()) {
            pausedForCall = true
            return
        }
        pausedByFocus = false
        if (pausedForCall && !Behaviour.resumeAfterCall) return
        if (player.playWhenReady) return
        // As on connect: Android may refuse the service from the background.
        try {
            Playback.toggle()
        } catch (e: Exception) {
        }
    }
}
