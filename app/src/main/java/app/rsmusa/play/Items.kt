@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.HeartRating
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import app.rsmusa.data.Song
import app.rsmusa.data.Stats
import app.rsmusa.data.asPlaying

/** What the player is given for [song], at [place] of the play order. */
fun mediaItem(song: Song, place: Int): MediaItem {
    val named = song.asPlaying()
    return MediaItem.Builder()
        .setMediaId(place.toString())
        .setUri(song.uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(named.title)
                .setArtist(named.artist)
                .setAlbumTitle(named.album)
                .setUserRating(HeartRating(Stats.all.value[song.path]?.favorite == true))
                .build(),
        )
        .build()
}

/** Offload only where the phone can also do it without gaps. */
fun offloadPreferences(on: Boolean): AudioOffloadPreferences =
    AudioOffloadPreferences.Builder()
        .setAudioOffloadMode(
            if (on) {
                AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
            } else {
                AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
            },
        )
        .setIsGaplessSupportRequired(true)
        .build()

/**
 * [target] with the skip commands of the notification and headset sent through [Playback], or,
 * if the settings say so, moving within the song.
 */
fun skipsThroughPlayback(target: Player): Player =
    object : ForwardingPlayer(target) {
        override fun seekToNext() = skipForward(target)

        override fun seekToNextMediaItem() = skipForward(target)

        override fun seekToPrevious() = skipBack(target)

        override fun seekToPreviousMediaItem() = skipBack(target)
    }

private fun skipForward(player: Player) {
    if (!Behaviour.buttonsSeek) return Playback.next()
    seekWithin(player, Behaviour.forwardSeconds * 1000L)
}

private fun skipBack(player: Player) {
    if (!Behaviour.buttonsSeek) return Playback.previous()
    seekWithin(player, -Behaviour.rewindSeconds * 1000L)
}

/** Moves [ms] within the song, back if negative, going no further than its ends. */
fun seekWithin(player: Player, ms: Long) {
    val to = (player.currentPosition + ms).coerceAtLeast(0)
    // The length is negative while unknown.
    val end = player.duration
    player.seekTo(if (end > 0) to.coerceAtMost(end) else to)
}
