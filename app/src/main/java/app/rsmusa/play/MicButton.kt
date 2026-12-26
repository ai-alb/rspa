@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewConfiguration
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaSession

/** What a double or triple press can do: the place of the choice in its box. */
const val PRESS_NOTHING = 0
const val PRESS_NEXT = 1
const val PRESS_PREVIOUS = 2

/**
 * The play button of an earphone: presses close together count as one order. One plays or pauses,
 * two and three do what the settings say, and from four on each is a step forward in the song.
 */
internal object MicButton {
    private val main = Handler(Looper.getMainLooper())
    private var presses = 0
    private var target: Player? = null

    private val act = Runnable {
        val player = target
        val count = presses
        presses = 0
        target = null
        if (player != null) run(player, count)
    }

    /** True if the event is dealt with here; else Media3 does what it always does. */
    fun handle(session: MediaSession, controller: MediaSession.ControllerInfo, intent: Intent): Boolean {
        val event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
        val button = event.keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
            event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        // Only from outside the app: the notification's own controls are not presses of a button.
        val outside = controller.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION
        // With nothing loaded Media3 has to bring the last queue back first.
        if (!button || !outside || session.player.currentMediaItem == null) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            presses++
            target = session.player
            main.removeCallbacks(act)
            main.postDelayed(act, ViewConfiguration.getDoubleTapTimeout().toLong())
        }
        return true
    }

    private fun run(player: Player, count: Int) {
        when (count) {
            1 -> Util.handlePlayPauseButtonAction(player)
            2 -> order(player, Behaviour.doublePress)
            3 -> order(player, Behaviour.triplePress)
            else -> forward(player, count - 3)
        }
    }

    private fun order(player: Player, choice: Int) {
        when (choice) {
            PRESS_NEXT -> player.seekToNext()
            PRESS_PREVIOUS -> player.seekToPrevious()
        }
    }

    private fun forward(player: Player, steps: Int) {
        val to = player.currentPosition + steps * Behaviour.forwardSeconds * 1000L
        val end = player.duration
        player.seekTo(if (end != C.TIME_UNSET && end > 0) to.coerceAtMost(end) else to)
    }
}
