@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException

private var retried: String? = null

/**
 * A decoder that gave up may work when started afresh without offload, so a song gets one more
 * try before it is skipped. Offload then stays off until the app starts again.
 */
internal fun retryDecoding(player: Player, error: PlaybackException): Boolean {
    if (error.errorCode != PlaybackException.ERROR_CODE_DECODING_FAILED) return false
    val item = player.currentMediaItem?.mediaId ?: return false
    if (item == retried) return false
    retried = item
    player.trackSelectionParameters = player.trackSelectionParameters
        .buildUpon()
        .setAudioOffloadPreferences(offloadPreferences(false))
        .build()
    player.prepare()
    return true
}

/** The error's name, with the kind of sound it failed on when that is known. */
internal fun errorName(error: PlaybackException): String {
    val kind = (error as? ExoPlaybackException)?.takeIf { it.type == ExoPlaybackException.TYPE_RENDERER }
        ?.rendererFormat?.sampleMimeType
    return if (kind == null) error.errorCodeName else "${error.errorCodeName} ($kind)"
}
