package app.rsmusa.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import app.rsmusa.data.Art
import app.rsmusa.data.Details
import app.rsmusa.data.Song
import app.rsmusa.data.Stats
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import app.rsmusa.play.QueueEnd
import app.rsmusa.play.SongEnd
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

private const val COVER_PX = 1080
private val VolumePanel = Color(0xFF282828)

// Measured on screen recordings of the screenshot app.
private const val PAUSED_SCALE = 0.975f
private const val GROW_MS = 100
private const val FADE_MS = 300
private const val PRESS_MS = 100L
private const val PRESS_SIDE = 190f / 170f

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
    // A new song: the old background sinks to black with no cover, then the new cover shows and its background comes up.
    val black = remember { Animatable(0f) }
    var shownId by remember { mutableStateOf(song?.id) }
    LaunchedEffect(song?.id) {
        withContext(FullMotion) {
            if (song?.id != shownId) {
                black.animateTo(1f, tween(FADE_MS))
                shownId = song?.id
            }
            black.animateTo(0f, tween(FADE_MS))
        }
    }
    val fresh = remember(cover) { cover?.let { backdrop(it) } }
    // Holds the old background while it fades out.
    val held = remember { arrayOf(fresh) }
    if (shownId == song?.id) held[0] = fresh
    val base = held[0]
    var volumeOpen by remember { mutableStateOf(false) }
    var repeatOpen by remember { mutableStateOf(false) }
    // Kept from the moment it opens, so the next song does not replace what is being read.
    var infoFor by remember { mutableStateOf<Song?>(null) }

    var moreOpen by remember { mutableStateOf(false) }
    var sleepOpen by remember { mutableStateOf(false) }
    var lyrics by rememberSaveable { mutableStateOf(false) }
    val (lyricsStyle, setLyricsStyle) = rememberLyricsStyle()
    var styleOpen by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .backdrop(base)
            .drawBehind { drawRect(Color.Black, alpha = black.value) },
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            SongDrag(!lyrics, Modifier.weight(1f).fillMaxWidth()) {
                if (lyrics) {
                    BackHandler { lyrics = false }
                    LyricsView(song, lyricsStyle, { styleOpen = true }, { lyrics = false }, Modifier.weight(1f).fillMaxWidth())
                } else {
                    Spacer(Modifier.weight(1f))
                    Cover(cover, missing, state.playing, shownId == song?.id) { lyrics = true }
                    Spacer(Modifier.weight(1f))
                }
                Titles(song, state.message)
                Actions(
                    state,
                    onInfo = { infoFor = song },
                    onSleep = { sleepOpen = true },
                    onMore = { moreOpen = true },
                ) { repeatOpen = true }
                Seek(song)
                Transport(state) { volumeOpen = !volumeOpen }
            }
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
        if (styleOpen) LyricsStyleBox(lyricsStyle, setLyricsStyle) { styleOpen = false }
        if (sleepOpen) SleepBox { sleepOpen = false }
        if (repeatOpen) RepeatPanel(state.rules, Playback::setRules) { repeatOpen = false }
        if (moreOpen) PlayerMenu(song, onInfo = { infoFor = song }) { moreOpen = false }
        infoFor?.let { shown ->
            SongInfo(
                shown,
                onFolder = { onFolder(it, shown.id) },
                // The words on the player are those of the current song only.
                onLyrics = if (shown.id == song?.id) ({ lyrics = true }) else null,
            ) { infoFor = null }
        }
    }
}

@Composable
private fun Cover(cover: Bitmap?, missing: Boolean, playing: Boolean, visible: Boolean, onClick: () -> Unit) {
    // A playing song's cover is a little larger than a paused one's.
    val grow by animateFloatAsState(if (playing) 1f else PAUSED_SCALE, tween(GROW_MS), label = "cover")
    Box(
        Modifier
            .padding(horizontal = shot(54f))
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = grow
                scaleY = grow
                alpha = if (visible) 1f else 0f
            }
            .background(Panel)
            .clickable(onClick = onClick),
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
    val openTag = LocalOpenTag.current
    val year by produceState("", song?.id, song?.modified) {
        value = ""
        if (song != null) value = Details.year(song)
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label(song?.shownTitle ?: "Nothing playing", scrollingLine(), size = 18.sp, bold = true)
        @Composable
        fun link(tag: TagLink) =
            Modifier.clickable { if (song != null) openTag(tag, song) }.then(scrollingLine())
        Label(song?.artist ?: "", link(TagLink.ARTIST), color = Grey)
        val album = song?.album ?: ""
        val line = if (album.isEmpty() || year.isEmpty()) album else "$album ($year)"
        Label(line, link(TagLink.ALBUM), color = Grey)
        if (message != null) Label(message, color = Color(0xFFFF8080), lines = 2)
    }
}

@Composable
private fun Actions(
    state: PlayState,
    onInfo: () -> Unit,
    onSleep: () -> Unit,
    onMore: () -> Unit,
    onRepeat: () -> Unit,
) {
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
        IconButton(Icons.PlaylistAdd, "Add to playlist", left, shot(66f)) {
            ToPlaylists.ask(listOfNotNull(song?.path))
        }
        IconButton(Icons.Sleep, "Sleep timer", left, shot(65f), onClick = onSleep)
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
        // Each button is centred where the screenshot has it. The file name button takes the
        // equalizer's place.
        @Composable
        fun at(centre: Float) = Modifier.offset(x = shot(centre - 75f)).size(shot(150f), shot(170f))

        IconButton(Icons.Volume, "Volume", at(117f), shot(50f), onClick = onVolume)
        TransportButton(Icons.Previous, "Previous", at(301f), shot(110f)) { Playback.previous() }
        TransportButton(
            if (state.playing) Icons.Pause else Icons.Play,
            if (state.playing) "Pause" else "Play",
            at(549f),
            shot(146f),
        ) { Playback.toggle() }
        TransportButton(Icons.Next, "Next", at(778f), shot(110f)) { Playback.next() }
        val context = LocalContext.current
        TipBox("File names", { SongNames.show(context, !SongNames.files) }, at(963f)) {
            val colour = if (SongNames.files) Green else Color.White
            Image(Icons.MusicFile, "File names", Modifier.size(shot(64f)), colorFilter = ColorFilter.tint(colour))
        }
    }
    Spacer(Modifier.height(shot(24f)))
}

/** A white button that lights a green square while pressed, and briefly after a quick tap. */
@Composable
private fun TransportButton(icon: ImageVector, name: String, modifier: Modifier, size: Dp, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    var lit by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        source.interactions.collectLatest {
            if (it is PressInteraction.Press) {
                lit = true
            } else if (it is PressInteraction.Release || it is PressInteraction.Cancel) {
                delay(PRESS_MS)
                lit = false
            }
        }
    }
    val square = Modifier.drawBehind {
        if (lit) {
            val side = this.size.height * PRESS_SIDE
            val corner = Offset((this.size.width - side) / 2, (this.size.height - side) / 2)
            drawRect(Green, corner, Size(side, side), alpha = 0.3f)
        }
    }
    TipBox(name, onClick, modifier.then(square), interaction = source) {
        Image(icon, name, Modifier.size(size), colorFilter = ColorFilter.tint(Color.White))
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

/** A line too long for its place scrolls, and fades out at both edges. */
@Composable
private fun scrollingLine(): Modifier {
    var room by remember { mutableIntStateOf(0) }
    var text by remember { mutableIntStateOf(0) }
    val edge = shot(25f)
    return Modifier
        .padding(vertical = 2.dp)
        .onSizeChanged { room = it.width }
        // Its own layer, so that the fade takes away from this line only.
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (text > room) {
                val fade = edge.toPx() / size.width
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        fade to Color.Black,
                        1f - fade to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
        .basicMarquee(iterations = Int.MAX_VALUE)
        // Past the marquee the width is that of the whole text.
        .onSizeChanged { text = it.width }
}
