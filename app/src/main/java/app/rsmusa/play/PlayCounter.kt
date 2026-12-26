@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.rsmusa.data.Library
import app.rsmusa.data.Stats

/** Notes when a song starts to play, and counts it when it plays to its end. A skip counts nothing. */
class PlayCounter(private val player: ExoPlayer) : Player.Listener {

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = started()

    override fun onIsPlayingChanged(isPlaying: Boolean) = started()

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) finished(oldPosition.mediaItem)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) finished(player.currentMediaItem)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        // With stop-at-end on, the end has already been counted above.
        if (playbackState == Player.STATE_ENDED && !player.pauseAtEndOfMediaItems) {
            finished(player.currentMediaItem)
        }
    }

    private fun started() {
        if (player.isPlaying) path(player.currentMediaItem)?.let(Stats::started)
    }

    private fun finished(item: MediaItem?) {
        path(item)?.let(Stats::finished)
    }

    private fun path(item: MediaItem?): String? {
        val id = item?.localConfiguration?.uri?.lastPathSegment?.toLongOrNull() ?: return null
        return Library.songs.value?.byId?.get(id)?.path
    }
}
