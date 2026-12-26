@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.rsmusa.data.Library
import app.rsmusa.data.Stats

/**
 * Notes when a song starts to play, and counts it once enough of it has been heard: the share of
 * its length chosen in the settings. Looked at when playing stops or moves on, so no timer runs.
 */
class PlayCounter(private val player: ExoPlayer) : Player.Listener {
    // The song being listened to.
    private var song: String? = null
    private var length = 0L
    private var heard = 0L
    /** When the playing now going on was last added up, or -1 while nothing plays. */
    private var since = -1L
    private var counted = false

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val next = path(mediaItem)
        // The queue loaded again around the same song is not another play of it.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && next == song) return
        addUp()
        song = next
        length = lengthOf(mediaItem)
        heard = 0
        counted = false
        since = -1
        if (player.isPlaying) start()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            start()
        } else {
            addUp()
            since = -1
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) reachedEnd(oldPosition.mediaItem)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) over()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        // With stop-at-end on, the end has already been seen above.
        if (playbackState == Player.STATE_ENDED && !player.pauseAtEndOfMediaItems) over()
    }

    private fun start() {
        addUp()
        since = SystemClock.elapsedRealtime()
        song?.let(Stats::started)
    }

    /** Stopped at its end: playing it from here is another play. */
    private fun over() {
        addUp()
        reachedEnd(player.currentMediaItem)
        heard = 0
        counted = false
        since = -1
    }

    private fun addUp() {
        if (since >= 0) {
            val now = SystemClock.elapsedRealtime()
            heard += now - since
            since = now
        }
        val path = song ?: return
        if (!counted && length > 0 && heard * 100 >= length * Behaviour.playPercent) {
            counted = true
            Stats.finished(path)
        }
    }

    // A song of unknown length can only be counted by reaching its end.
    private fun reachedEnd(item: MediaItem?) {
        if (lengthOf(item) <= 0) path(item)?.let(Stats::finished)
    }

    private fun songOf(item: MediaItem?) =
        item?.localConfiguration?.uri?.lastPathSegment?.toLongOrNull()?.let { Library.songs.value?.byId?.get(it) }

    private fun path(item: MediaItem?): String? = songOf(item)?.path

    private fun lengthOf(item: MediaItem?): Long = songOf(item)?.durationMs ?: 0L
}
