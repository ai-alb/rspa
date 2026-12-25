package app.rsmusa.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.rsmusa.data.Art
import app.rsmusa.data.Song
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import app.rsmusa.play.Repeat
import kotlinx.coroutines.delay

private const val COVER_PX = 1080

/** The cover's average colour, used to tint the background. */
private fun tint(bitmap: Bitmap): Color {
    val soft = if (bitmap.config == Bitmap.Config.HARDWARE) {
        bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return Color.DarkGray
    } else {
        bitmap
    }
    return Color(Bitmap.createScaledBitmap(soft, 1, 1, true).getPixel(0, 0))
}

@Composable
fun PlayerPage(state: PlayState, bar: @Composable () -> Unit) {
    val context = LocalContext.current
    val song = state.song
    val cover by produceState<Bitmap?>(null, song?.id) {
        value = null
        if (song != null) value = Art.full(context, song, COVER_PX)
    }
    val base = remember(cover) { cover?.let { tint(it) } ?: Color.DarkGray }
    var volumeOpen by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(lerp(base, Color.Black, 0.6f), lerp(base, Color.Black, 0.4f), lerp(base, Color.Black, 0.8f)),
                ),
            ),
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Cover(cover)
            Spacer(Modifier.weight(1f))
            Titles(song, state.message)
            Actions(state)
            Seek(song)
            Transport(state) { volumeOpen = !volumeOpen }
            bar()
        }
        if (volumeOpen) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { volumeOpen = false } })
            VolumeCard(
                Modifier.align(Alignment.BottomCenter).safeDrawingPadding().offset(y = (-154).dp),
            ) { volumeOpen = false }
        }
    }
}

@Composable
private fun Cover(cover: Bitmap?) {
    val context = LocalContext.current
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Panel)
            .clickable { later(context) },
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(
                cover.asImageBitmap(),
                "Album art",
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
private fun Titles(song: Song?, message: String?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val scroll = Modifier.padding(vertical = 2.dp).basicMarquee(iterations = Int.MAX_VALUE)
        Label(song?.title ?: "Nothing playing", scroll, size = 18.sp, bold = true)
        Label(song?.artist ?: "", scroll, color = Grey)
        Label(song?.album ?: "", scroll, color = Grey)
        if (message != null) Label(message, color = Color(0xFFFF8080), lines = 2)
    }
}

@Composable
private fun Actions(state: PlayState) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Icons.Heart, "Favourite") { later(context) }
        Spacer(Modifier.width(6.dp))
        IconButton(Icons.Info, "Song info") { later(context) }
        Spacer(Modifier.width(6.dp))
        IconButton(Icons.PlaylistAdd, "Add to playlist") { later(context) }
        Spacer(Modifier.width(6.dp))
        IconButton(Icons.Sleep, "Sleep timer") { later(context) }
        Spacer(Modifier.width(6.dp))
        IconButton(Icons.MoreBox, "More") { later(context) }
        Spacer(Modifier.weight(1f))
        val repeatIcon = when (state.repeat) {
            Repeat.OFF -> Icons.RepeatOff
            Repeat.ALL -> Icons.RepeatAll
            Repeat.ONE -> Icons.RepeatOne
        }
        IconButton(repeatIcon, "Repeat", tint = if (state.repeat == Repeat.OFF) Grey else Green) {
            Playback.cycleRepeat()
        }
        IconButton(
            if (state.shuffle) Icons.Shuffle else Icons.ShuffleOff,
            "Shuffle",
            tint = if (state.shuffle) Green else Grey,
        ) { Playback.toggleShuffle() }
    }
}

@Composable
private fun Seek(song: Song?) {
    var position by remember(song?.id) { mutableLongStateOf(0L) }
    var shown by remember(song?.id) { mutableStateOf<Long?>(null) }
    val owner = LocalLifecycleOwner.current
    val duration = song?.durationMs ?: 0L
    LaunchedEffect(song?.id, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                position = Playback.player.currentPosition
                delay(250)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(time(shown ?: position), Modifier.width(48.dp), size = 12.sp)
        Bar(
            fraction = if (duration > 0) position.toFloat() / duration else 0f,
            color = Color.White,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            onChange = { shown = (it * duration).toLong() },
        ) {
            shown = null
            if (duration > 0) {
                position = (it * duration).toLong()
                Playback.seekTo(position)
            }
        }
        BasicDuration(duration)
    }
}

@Composable
private fun BasicDuration(duration: Long) {
    Box(Modifier.width(48.dp), contentAlignment = Alignment.CenterEnd) {
        Label(time(duration), size = 12.sp)
    }
}

@Composable
private fun Transport(state: PlayState, onVolume: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Icons.Volume, "Volume", size = 20.dp, onClick = onVolume)
        IconButton(Icons.Previous, "Previous", size = 40.dp, tint = Color.White) { Playback.previous() }
        IconButton(
            if (state.playing) Icons.Pause else Icons.Play,
            if (state.playing) "Pause" else "Play",
            size = 56.dp,
            tint = Color.White,
        ) { Playback.toggle() }
        IconButton(Icons.Next, "Next", size = 40.dp, tint = Color.White) { Playback.next() }
        // Holds the place the equalizer has in the screenshots, so the row stays centred.
        Spacer(Modifier.width(44.dp))
    }
}

/** The phone's media volume. Closes by itself after a few still seconds. */
@Composable
private fun VolumeCard(modifier: Modifier, onClose: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var level by remember { mutableIntStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var touched by remember { mutableIntStateOf(0) }

    fun set(fraction: Float) {
        level = (fraction * max + 0.5f).toInt()
        touched++
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
    }

    // Follows the volume keys while open.
    LaunchedEffect(Unit) {
        while (true) {
            delay(200)
            val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (now != level) {
                level = now
                touched++
            }
        }
    }
    LaunchedEffect(touched) {
        delay(3000)
        onClose()
    }

    Row(
        modifier
            .fillMaxWidth(0.66f)
            .background(Panel, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Icons.Volume, "Volume", size = 20.dp, tint = Color.White, onClick = onClose)
        Box(Modifier.width(32.dp)) {
            Label(level.toString(), Modifier.fillMaxWidth(), size = 16.sp)
        }
        Bar(level.toFloat() / max, Green, Modifier.weight(1f).padding(horizontal = 8.dp), onChange = ::set, onDone = ::set)
    }
}
