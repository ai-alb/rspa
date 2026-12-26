package app.rsmusa.play

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player

/**
 * Some cars and headsets send "play" by themselves. Says when such an order from outside the app
 * is to be ignored, as far as the settings ask for it. Main thread only.
 */
object AutoplayGuard {
    private const val QUIET_MS = 3000L

    private var changedAt = -QUIET_MS

    /** The app has been opened, or has played, since its process started. */
    private var running = false

    fun opened() {
        running = true
    }

    /** Call once, from the main thread. Lives as long as the process. */
    fun watch(context: Context, player: Player) {
        val audio = context.getSystemService(AudioManager::class.java)
        // The callback reports what is already connected first: that is not a connect.
        val known = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapTo(HashSet()) { it.id }
        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (playWhenReady) running = true
                }
            },
        )
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    addedDevices.forEach { if (it.isSink && known.add(it.id)) changed() }
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    removedDevices.forEach { if (known.remove(it.id)) changed() }
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    private fun changed() {
        changedAt = SystemClock.elapsedRealtime()
    }

    /** Whether an outside order to play is to be ignored now. */
    fun blocks(): Boolean {
        if (!Behaviour.preventAutoplay) return false
        if (Behaviour.strictAutoplay && !running) return true
        return SystemClock.elapsedRealtime() - changedAt < QUIET_MS
    }
}
