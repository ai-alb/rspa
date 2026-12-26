@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.rsmusa.data.Library

/** Closer than this to its start or end, a song is not left "in the middle". */
private const val EDGE_MS = 5_000L

/** A song that has only just come on may still be moved to where it was left. */
private const val JUST_STARTED_MS = 2_000L

/**
 * Keeps the place each song was left at, and goes there when the song comes on again, if the
 * settings say so. Written when the song changes or is paused. Main thread only.
 */
class Positions(context: Context, private val player: ExoPlayer) : Player.Listener {
    private val saved = context.getSharedPreferences("positions", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    /** The song the player is on. */
    private var current: Long? = null

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        val left = id(oldPosition.mediaItem) ?: return
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
            // Played to its end, also when it now starts over.
            forget(left)
        } else if (left != id(newPosition.mediaItem)) {
            keep(left, oldPosition.positionMs)
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val next = id(mediaItem)
        // The same song loaded again, or repeated, stays where the player puts it.
        val same = next == current
        current = next
        if (next == null || same || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
        if (!Behaviour.rememberPositions) return
        val to = saved.getLong(next.toString(), 0)
        if (to <= 0 || player.currentPosition > JUST_STARTED_MS) return
        // Posted, not called from inside the player's own callback.
        handler.post {
            if (id(player.currentMediaItem) == next && player.currentPosition <= JUST_STARTED_MS) {
                player.seekTo(to)
            }
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        val song = id(player.currentMediaItem) ?: return
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
            forget(song)
        } else if (!playWhenReady) {
            keep(song, player.currentPosition)
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) id(player.currentMediaItem)?.let(::forget)
    }

    private fun keep(song: Long, at: Long) {
        if (!Behaviour.rememberPositions) return
        // Zero or less while the length is unknown.
        val length = Library.songs.value?.byId?.get(song)?.durationMs ?: 0L
        if (at < EDGE_MS || length > 0 && at > length - EDGE_MS) {
            forget(song)
        } else {
            saved.edit().putLong(song.toString(), at).apply()
        }
    }

    private fun forget(song: Long) {
        val key = song.toString()
        if (saved.contains(key)) saved.edit().remove(key).apply()
    }

    private fun id(item: MediaItem?): Long? = item?.localConfiguration?.uri?.lastPathSegment?.toLongOrNull()
}
