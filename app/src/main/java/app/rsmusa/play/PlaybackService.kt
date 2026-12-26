@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.rsmusa.ui.MainActivity

/** Keeps playback alive in the background and shows the media notification. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val created = MediaSession.Builder(this, Playback.sessionPlayer)
            .setSessionActivity(open)
            .setCallback(OutsideHeart)
            .build()
        session = created
        addSession(created)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Else playing goes on, and a service that is not playing stops.
        if (Behaviour.stopOnSwipe) pauseAllPlayersAndStopSelf() else super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        // The player belongs to Playback and lives as long as the process.
        session?.release()
        session = null
        super.onDestroy()
    }
}
