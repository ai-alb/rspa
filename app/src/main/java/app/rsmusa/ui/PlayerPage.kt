package app.rsmusa.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.rsmusa.data.Art
import app.rsmusa.data.Song
import app.rsmusa.data.Stats
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import app.rsmusa.play.QueueEnd
import app.rsmusa.play.SongEnd
import kotlinx.coroutines.delay

private const val COVER_PX = 1080
private const val TINT_GRID = 32
private const val MAX_TINT = 0.45f
private val VolumePanel = Color(0xFF282828)

/** The cover's average colour, used to tint the background. Darkened if white text would be hard to read on it. */
private fun tint(bitmap: Bitmap): Color {
    val soft = if (bitmap.config == Bitmap.Config.HARDWARE) {
        bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return Color.DarkGray
    } else {
        bitmap
    }
    // Scaling straight to one pixel would look at the middle of the cover only.
    val small = Bitmap.createScaledBitmap(soft, TINT_GRID, TINT_GRID, true)
    val pixels = IntArray(TINT_GRID * TINT_GRID)
    small.getPixels(pixels, 0, TINT_GRID, 0, 0, TINT_GRID, TINT_GRID)
    var red = 0
    var green = 0
    var blue = 0
    for (pixel in pixels) {
        red += pixel shr 16 and 0xFF
        green += pixel shr 8 and 0xFF
        blue += pixel and 0xFF
    }
    val colour = Color(red / pixels.size, green / pixels.size, blue / pixels.size)
    val light = 0.299f * colour.red + 0.587f * colour.green + 0.114f * colour.blue
    return if (light > MAX_TINT) lerp(colour, Color.Black, 1f - MAX_TINT / light) else colour
}

@Composable
fun PlayerPage(state: PlayState, onFolder: (String, Long) -> Unit, bar: @Composable () -> Unit) {
    val context = LocalContext.current
    val song = state.song
    val art by produceState<Pair<Bitmap?, Boolean>>(null to false, song?.id, song?.modified) {
        value = song?.let { Art.cachedFull(it, COVER_PX) } to false
        if (song != null) {
            val found = Art.full(context, song, COVER_PX)
            value = found to (found == null)
        }
    }
    val (cover, missing) = art
    LaunchedEffect(state.next?.id, state.previous?.id) {
        for (near in listOfNotNull(state.next, state.previous)) Art.full(context, near, COVER_PX)
    }
    val base = remember(cover) { cover?.let { tint(it) } ?: Color.DarkGray }
    var volumeOpen by remember { mutableStateOf(false) }
    var repeatOpen by remember { mutableStateOf(false) }
    // Kept from the moment it opens, so the next song does not replace what is being read.
    var infoFor by remember { mutableStateOf<Song?>(null) }

    var moreOpen by remember { mutableStateOf(false) }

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
            Cover(cover, missing)
            Spacer(Modifier.weight(1f))
            Titles(song, state.message)
            Actions(state, onInfo = { infoFor = song }, onMore = { moreOpen = true }) { repeatOpen = true }
            Seek(song)
            Transport(state) { volumeOpen = !volumeOpen }
            bar()
        }
        if (volumeOpen) {
            Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures { volumeOpen = false } })
            VolumeCard(
                Modifier
                    .align(Alignment.BottomStart)
                    .safeDrawingPadding()
                    .offset(x = shot(63f), y = -shot(341f)),
            ) { volumeOpen = false }
        }
        if (repeatOpen) RepeatPanel(state.rules, Playback::setRules) { repeatOpen = false }
        if (moreOpen) PlayerMenu(song, onInfo = { infoFor = song }) { moreOpen = false }
        infoFor?.let { shown ->
            SongInfo(shown, onFolder = { onFolder(it, shown.id) }) { infoFor = null }
        }
    }
}

@Composable
private fun Cover(cover: Bitmap?, missing: Boolean) {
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
        } else if (missing) {
            NoArt()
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
        Label(song?.shownTitle ?: "Nothing playing", scroll, size = 18.sp, bold = true)
        Label(song?.artist ?: "", scroll, color = Grey)
        Label(song?.album ?: "", scroll, color = Grey)
        if (message != null) Label(message, color = Color(0xFFFF8080), lines = 2)
    }
}

@Composable
private fun Actions(state: PlayState, onInfo: () -> Unit, onMore: () -> Unit, onRepeat: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(start = shot(10.5f), end = shot(24f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val left = Modifier.size(shot(126f))
        val stats by Stats.all.collectAsStateWithLifecycle()
        val song = state.song
        val favorite = song != null && stats[song.path]?.favorite == true
        IconButton(if (favorite) Icons.HeartFull else Icons.Heart, "Favourite", left, shot(62f)) {
            if (song != null) Stats.toggleFavorite(song.path)
        }
        IconButton(Icons.Info, "Song info", left, shot(64f), onClick = onInfo)
        IconButton(Icons.PlaylistAdd, "Add to playlist", left, shot(66f)) { later(context) }
        IconButton(Icons.Sleep, "Sleep timer", left, shot(65f)) { later(context) }
        IconButton(Icons.MoreBox, "More", left, shot(72f), onClick = onMore)
        Spacer(Modifier.weight(1f))
        val right = Modifier.size(shot(100f), shot(126f))
        val rules = state.rules
        if (rules.simple) {
            val icon = when {
                rules.songEnd == SongEnd.ONE -> Icons.RepeatOne
                rules.queueEnd == QueueEnd.REPEAT -> Icons.RepeatQueue
                else -> Icons.PlayNext
            }
            IconButton(icon, "Repeat", right, shot(60f), Grey, onRepeat)
        } else {
            // Song rule | queue rule, as one button.
            TipBox("Repeat", onRepeat, Modifier.size(shot(156f), shot(126f))) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    val small = Modifier.size(shot(60f))
                    val tint = ColorFilter.tint(Grey)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Image(songIcon(rules.songEnd), "Repeat", small, colorFilter = tint)
                    }
                    Box(Modifier.size(shot(3f), shot(52f)).background(Color(0x66FFFFFF)))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Image(queueIcon(rules.queueEnd), null, small, colorFilter = tint)
                    }
                }
            }
            Spacer(Modifier.width(shot(11f)))
        }
        IconButton(
            if (state.shuffle) Icons.Shuffle else Icons.ShuffleOff,
            "Shuffle",
            right,
            shot(64f),
            if (state.shuffle) Green else Grey,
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
    Row(
        Modifier.fillMaxWidth().height(shot(126f)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
    Box(Modifier.fillMaxWidth().height(shot(210f)), contentAlignment = Alignment.CenterStart) {
        // Each button is centred where the screenshot has it. The equalizer's place stays empty.
        @Composable
        fun at(centre: Float) = Modifier.offset(x = shot(centre - 75f)).size(shot(150f), shot(170f))

        IconButton(Icons.Volume, "Volume", at(117f), shot(50f), onClick = onVolume)
        IconButton(Icons.Previous, "Previous", at(301f), shot(110f), Color.White) { Playback.previous() }
        IconButton(
            if (state.playing) Icons.Pause else Icons.Play,
            if (state.playing) "Pause" else "Play",
            at(549f),
            shot(146f),
            Color.White,
        ) { Playback.toggle() }
        IconButton(Icons.Next, "Next", at(778f), shot(110f), Color.White) { Playback.next() }
    }
    Spacer(Modifier.height(shot(24f)))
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

    // Follows the volume keys while open and on screen: each look is a call into the system.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(200)
                val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (now != level) {
                    level = now
                    touched++
                }
            }
        }
    }
    LaunchedEffect(touched) {
        delay(3000)
        onClose()
    }

    val shape = RoundedCornerShape(shot(20f))
    Box(
        modifier
            .size(shot(715f), shot(128f))
            .shadow(shot(24f), shape)
            .background(VolumePanel, shape)
            .border(shot(4f), Color(0xFF555555), shape)
            // A tap on the card itself must not reach the layer that closes it.
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.CenterStart,
    ) {
        val textSize = with(LocalDensity.current) { shot(42f).toSp() }
        IconButton(
            Icons.Volume,
            "Volume",
            Modifier.offset(x = shot(22f)).size(shot(100f)),
            shot(52f),
            Color.White,
            onClose,
        )
        Label(level.toString(), Modifier.offset(x = shot(143f)), size = textSize)
        Bar(
            fraction = level.toFloat() / max,
            color = Green,
            modifier = Modifier.offset(x = shot(246f)).width(shot(415f)),
            height = shot(120f),
            thickness = shot(5f),
            radius = shot(15.5f),
            track = Color(0xFF555555),
            onChange = ::set,
            onDone = ::set,
        )
    }
}
