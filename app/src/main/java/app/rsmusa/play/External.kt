@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.HeartRating
import androidx.media3.common.Player
import androidx.media3.common.Rating
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionResult
import app.rsmusa.data.Stats
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/*
 * What other apps and devices (car, headset, watch) may see and change besides the transport:
 * the repeat option, shuffle mode and the current song's heart. Their "play" passes here too.
 */

/**
 * [target] with the app's own repeat and shuffle in place of the player's: the player only holds
 * a few songs of the queue, so its own two modes say nothing about the queue.
 */
internal class OutsideModes(private val target: Player) : ForwardingPlayer(target) {
    private val listeners = mutableSetOf<Player.Listener>()
    private val main = Handler(Looper.getMainLooper())

    init {
        // The player's own repeat mode changes reach the session too: put ours back after them.
        target.addListener(object : Player.Listener {
            override fun onRepeatModeChanged(repeatMode: Int) = announceLater()

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = announceLater()

            // These arrive without Next added: send the full set after them.
            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) = announceLater()
        })
        MainScope().launch {
            Playback.state.map { it.shuffle to it.rules }.distinctUntilChanged().collect { announce() }
        }
    }

    override fun play() {
        if (!AutoplayGuard.blocks()) super.play()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        // A pause always passes.
        if (!playWhenReady || !AutoplayGuard.blocks()) super.setPlayWhenReady(playWhenReady)
    }

    override fun addListener(listener: Player.Listener) {
        super.addListener(listener)
        listeners.add(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        super.removeListener(listener)
        listeners.remove(listener)
    }

    // The player offers Next only with a song loaded after this one. At the end of a queue Next
    // can still reshuffle it or go to the next queue, so it is offered whenever there is a song.
    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        if (target.mediaItemCount == 0) return commands
        return commands.buildUpon()
            .addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean = getAvailableCommands().contains(command)

    override fun getRepeatMode(): Int {
        val rules = Playback.state.value.rules
        return when {
            rules.songEnd == SongEnd.ONE -> Player.REPEAT_MODE_ONE
            rules.queueEnd == QueueEnd.REPEAT -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun setRepeatMode(repeatMode: Int) {
        if (Behaviour.externalControl && repeatMode != getRepeatMode()) {
            val rules = Playback.state.value.rules
            val song = if (rules.songEnd == SongEnd.ONE) SongEnd.NEXT else rules.songEnd
            Playback.setRules(
                when (repeatMode) {
                    Player.REPEAT_MODE_ONE -> rules.copy(songEnd = SongEnd.ONE)
                    Player.REPEAT_MODE_ALL -> rules.copy(songEnd = SongEnd.NEXT, queueEnd = QueueEnd.REPEAT)
                    else -> rules.copy(
                        songEnd = song,
                        queueEnd = if (rules.queueEnd == QueueEnd.REPEAT) QueueEnd.STOP else rules.queueEnd,
                    )
                },
            )
        }
        // Also after a refusal: the other side may already show what it asked for.
        announceLater()
    }

    override fun getShuffleModeEnabled(): Boolean = Playback.state.value.shuffle

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        if (Behaviour.externalControl && shuffleModeEnabled != Playback.state.value.shuffle) {
            Playback.toggleShuffle()
        }
        announceLater()
    }

    private fun announceLater() {
        main.post { announce() }
    }

    private fun announce() {
        val repeat = getRepeatMode()
        val shuffle = getShuffleModeEnabled()
        val commands = getAvailableCommands()
        listeners.toList().forEach {
            it.onAvailableCommandsChanged(commands)
            it.onRepeatModeChanged(repeat)
            it.onShuffleModeEnabledChanged(shuffle)
        }
    }
}

/** Keeps the heart that the current item of [player] carries equal to the song's. */
internal fun watchHeart(player: ExoPlayer) {
    MainScope().launch {
        combine(Playback.state, Stats.all) { state, stats -> state.song to stats }.collect { (song, stats) ->
            val item = player.currentMediaItem ?: return@collect
            if (song == null || item.localConfiguration?.uri != song.uri) return@collect
            val heart = HeartRating(stats[song.path]?.favorite == true)
            if (item.mediaMetadata.userRating == heart) return@collect
            val metadata = item.mediaMetadata.buildUpon().setUserRating(heart).build()
            // Same address: the player takes the new item without reloading the song.
            player.replaceMediaItem(
                player.currentMediaItemIndex,
                item.buildUpon().setMediaMetadata(metadata).build(),
            )
        }
    }
}

/** A heart set from outside the app. */
internal object OutsideHeart : MediaSession.Callback {
    override fun onMediaButtonEvent(
        session: MediaSession,
        controllerInfo: MediaSession.ControllerInfo,
        intent: Intent,
    ): Boolean = MicButton.handle(session, controllerInfo, intent)

    override fun onSetRating(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        rating: Rating,
    ): ListenableFuture<SessionResult> = favour(rating)

    override fun onSetRating(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaId: String,
        rating: Rating,
    ): ListenableFuture<SessionResult> =
        if (mediaId == session.player.currentMediaItem?.mediaId) favour(rating) else refused()

    private fun favour(rating: Rating): ListenableFuture<SessionResult> {
        val song = Playback.state.value.song
        if (!Behaviour.externalControl || song == null || rating !is HeartRating || !rating.isRated) {
            return refused()
        }
        Stats.setFavorite(listOf(song.path), rating.isHeart)
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    private fun refused(): ListenableFuture<SessionResult> =
        Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
}
