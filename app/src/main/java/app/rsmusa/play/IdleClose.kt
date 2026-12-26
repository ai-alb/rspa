package app.rsmusa.play

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import app.rsmusa.data.Library
import app.rsmusa.ui.MainActivity

/**
 * Closes the app once it has neither played nor been looked at for as long as the settings say.
 * The wait does not run while the phone sleeps, so closing can come late. Main thread only.
 */
object IdleClose {
    private const val BUSY_RETRY_MS = 60_000L
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var context: Context
    private lateinit var player: Player
    private var inView = false
    private var waiting = false
    private val close = Runnable {
        waiting = false
        closeApp()
    }

    fun watch(app: Context, watched: Player) {
        context = app
        player = watched
        watched.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = check()
        })
        check()
    }

    fun inView(now: Boolean) {
        inView = now
        check()
    }

    /** After the chosen time has changed. */
    fun restart() {
        handler.removeCallbacks(close)
        waiting = false
        check()
    }

    /** Starts the wait when the app falls idle, and drops it when it no longer is. */
    private fun check() {
        val playing = player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        val minutes = Behaviour.idleCloseMinutes
        if (playing || inView || minutes == 0) {
            handler.removeCallbacks(close)
            waiting = false
        } else if (!waiting) {
            waiting = true
            handler.postDelayed(close, minutes * 60_000L)
        }
    }

    private fun closeApp() {
        // A move, copy or tag write is not cut off; asked again a little later.
        if (Library.moving.value != null) {
            waiting = true
            handler.postDelayed(close, BUSY_RETRY_MS)
            return
        }
        context.stopService(Intent(context, PlaybackService::class.java))
        // The app's own window only: a preview over a file manager is left alone.
        context.getSystemService(ActivityManager::class.java).appTasks
            .filter { it.taskInfo?.baseIntent?.component?.className == MainActivity::class.java.name }
            .forEach { it.finishAndRemoveTask() }
    }
}
