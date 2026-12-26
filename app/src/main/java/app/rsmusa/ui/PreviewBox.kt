@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.ui

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.rsmusa.data.Art
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Song
import app.rsmusa.play.Playback
import kotlinx.coroutines.delay

/** The song being listened to in the "Preview" box, if it is open. */
object Previewing {
    var song by mutableStateOf<Song?>(null)
}

private const val TICK_MS = 200L

/** Plays one song on a player of its own; the queue is left as it was. */
@Composable
fun PreviewBox() {
    val song = Previewing.song ?: return
    key(song.id) { Preview(song) }
}

@Composable
private fun Preview(song: Song) {
    // Whether the queue was playing, to carry on with it once the box is closed.
    val resume = remember { Playback.state.value.playing }

    fun close() {
        Previewing.song = null
        if (resume && !Playback.state.value.playing) Playback.toggle()
    }

    val player = rememberPreviewPlayer(song.uri, song.path, ::close)
    // Leaving the app ends the preview, and the queue stays paused.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { Previewing.song = null }
    val cover = rememberPreviewCover(song)

    Popup(::close) {
        PreviewHead(::close) {
            Image(Icons.Preview, null, Modifier.size(shot(62f)))
            Label("Preview", Modifier.padding(start = shot(60f)), size = shotText(48f), medium = true)
        }
        PreviewSong(cover, song.title, song.artist, song.album)
        PreviewSeek(player, song.durationMs)
    }
}

/** A player of the box's own, playing [uri] from the start. The queue pauses meanwhile. */
@Composable
internal fun rememberPreviewPlayer(uri: Uri, name: String, onError: () -> Unit): ExoPlayer {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context.applicationContext).build() }
    val failed by rememberUpdatedState(onError)
    DisposableEffect(player) {
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        player.setHandleAudioBecomingNoisy(true)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                ErrorLog.add("preview: ${error.errorCodeName}, file=$name", error)
                Toast.makeText(context, "Cannot play this file", Toast.LENGTH_SHORT).show()
                failed()
            }
        })
        if (Playback.state.value.playing) Playback.player.pause()
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        onDispose { player.release() }
    }
    return player
}

@Composable
internal fun rememberPreviewCover(song: Song): Bitmap? {
    val context = LocalContext.current
    val side = shot(COVER)
    val px = with(LocalDensity.current) { side.roundToPx() }
    val cover by produceState(Art.cached(song), song.id, song.modified) {
        value = Art.thumbnail(context, song, px)
    }
    return cover
}

internal const val COVER = 154f

/** The box's top line: what [title] draws at the left, and the close cross. */
@Composable
internal fun PreviewHead(onClose: () -> Unit, title: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().height(shot(158f))) {
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = shot(40f)),
            verticalAlignment = Alignment.CenterVertically,
            content = title,
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = shot(11f), top = shot(11f))
                .size(shot(100f))
                .clickable(onClickLabel = "Close", onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Image(Icons.Close, "Close", Modifier.size(shot(60f)), colorFilter = ColorFilter.tint(Color.White))
        }
    }
}

@Composable
internal fun PreviewSong(art: Bitmap?, title: String, artist: String, album: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = shot(40f), vertical = shot(8f))) {
        Box(Modifier.size(shot(COVER)).background(Panel), contentAlignment = Alignment.Center) {
            if (art != null) {
                Image(art.asImageBitmap(), "Album art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                NoArt()
            }
        }
        Column(Modifier.padding(start = shot(40f))) {
            Label(title, size = shotText(36f), bold = true, lineHeight = shotText(51f))
            Label(artist, size = shotText(36f), color = Grey, lineHeight = shotText(51f))
            Label(album, size = shotText(36f), color = Grey, lineHeight = shotText(51f))
        }
    }
}

/** The time, then the pause or play button with the seek bar. [durationMs] can be 0 for unknown. */
@Composable
internal fun PreviewSeek(player: ExoPlayer, durationMs: Long) {
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var known by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player) {
        while (true) {
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            position = player.currentPosition
            known = player.duration.coerceAtLeast(0)
            delay(TICK_MS)
        }
    }
    val total = if (durationMs > 0) durationMs else known
    val length = total.coerceAtLeast(1)
    Box(Modifier.fillMaxWidth().padding(end = shot(43f), top = shot(12f)), contentAlignment = Alignment.CenterEnd) {
        Label("${time(position)}/${time(total)}", size = shotText(34f), color = Grey)
    }
    Row(
        Modifier.fillMaxWidth().padding(start = shot(31f), end = shot(40f), top = shot(12f), bottom = shot(23f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val name = if (playing) "Pause" else "Play"
        Box(
            Modifier.size(shot(100f)).clickable(onClickLabel = name) {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0)
                    player.play()
                } else if (player.playWhenReady) {
                    player.pause()
                } else {
                    player.play()
                }
                playing = player.playWhenReady
            },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                if (playing) Icons.Pause else Icons.Play,
                name,
                Modifier.size(shot(70f)),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }
        Bar(
            fraction = position.toFloat() / length,
            color = Green,
            modifier = Modifier.padding(start = shot(24f)),
            height = shot(100f),
            thickness = shot(5f),
            radius = shot(15f),
        ) {
            position = (it * length).toLong()
            player.seekTo(position)
        }
    }
}
