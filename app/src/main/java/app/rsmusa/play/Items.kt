@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import app.rsmusa.data.Song

/** What the player is given for [song], at [place] of the play order. */
fun mediaItem(song: Song, place: Int): MediaItem =
    MediaItem.Builder()
        .setMediaId(place.toString())
        .setUri(song.uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                .build(),
        )
        .build()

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

/** [player] with the skip commands of the notification and headset sent through [Playback]. */
fun skipsThroughPlayback(player: Player): Player =
    object : ForwardingPlayer(player) {
        override fun seekToNext() = Playback.next()

        override fun seekToNextMediaItem() = Playback.next()

        override fun seekToPrevious() = Playback.previous()

        override fun seekToPreviousMediaItem() = Playback.previous()
    }
