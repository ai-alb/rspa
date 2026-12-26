package app.rsmusa.play

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player

/** Plays again when headphones or a speaker are connected, as far as the settings ask for it. */
object ResumeOnConnect {
    // The sound may still go to the phone's speaker right after a device appears.
    private const val SETTLE_MS = 1000L

    /** The last stop was the player's own, because an output went away. */
    private var pausedByDisconnect = false

    /** Call once, from the main thread. Lives as long as the process. */
    fun watch(context: Context, player: Player) {
        val audio = context.getSystemService(AudioManager::class.java)
        val handler = Handler(Looper.getMainLooper())
        // The callback reports what is already connected first: that is not a connect.
        val known = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapTo(HashSet()) { it.id }
        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    pausedByDisconnect = !playWhenReady &&
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                }
            },
        )
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    val added = addedDevices.filter { it.isSink && known.add(it.id) && wanted(it.type) }
                    if (added.isEmpty()) return
                    val ids = added.map { it.id }
                    handler.postDelayed({ if (ids.any { it in known }) resume(player) }, SETTLE_MS)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    removedDevices.forEach { known.remove(it.id) }
                }
            },
            handler,
        )
    }

    private fun wanted(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_HEARING_AID,
        -> Behaviour.resumeOnBluetooth

        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_AUX_LINE,
        -> Behaviour.resumeOnWired

        else -> false
    }

    private fun resume(player: Player) {
        if (Behaviour.resumeAfterDisconnectOnly && !pausedByDisconnect) return
        val stopped = player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED
        if (player.playWhenReady && !stopped) return
        // Android refuses to start a service from the background. The player has been told to
        // play by then, and a service that is still running takes over.
        try {
            Playback.toggle()
        } catch (e: Exception) {
        }
    }
}
