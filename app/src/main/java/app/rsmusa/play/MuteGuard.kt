package app.rsmusa.play

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.widget.Toast
import androidx.media3.common.Player

/** Holds playback back while the media volume is at zero, as far as the settings ask for it. */
object MuteGuard {
    private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

    /** The last stop was made here, because the volume was at zero. */
    private var pausedByMute = false

    /** Call once, from the main thread. Lives as long as the process. */
    fun watch(context: Context, player: Player) {
        val audio = context.getSystemService(AudioManager::class.java)
        fun muted() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (!playWhenReady) return
                    pausedByMute = false
                    if (!Behaviour.noPlayAtZero || !muted()) return
                    pausedByMute = true
                    player.pause()
                    Toast.makeText(context, "Volume is 0", Toast.LENGTH_SHORT).show()
                }
            },
        )
        context.registerReceiver(
            object : BroadcastReceiver() {
                // Sent for every stream, so the media volume is read again each time.
                override fun onReceive(context: Context, intent: Intent) {
                    if (muted()) {
                        if (!Behaviour.pauseOnMute || !player.playWhenReady) return
                        player.pause()
                        pausedByMute = true
                    } else if (pausedByMute) {
                        pausedByMute = false
                        if (Behaviour.resumeOnUnmute) resume(player)
                    }
                }
            },
            IntentFilter(VOLUME_CHANGED),
            Context.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun resume(player: Player) {
        if (player.playWhenReady) return
        // As on connect: Android may refuse the service from the background.
        try {
            Playback.toggle()
        } catch (e: Exception) {
        }
    }
}
