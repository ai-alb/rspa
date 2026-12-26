package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import app.rsmusa.data.asPlaying
import app.rsmusa.data.Stats
import app.rsmusa.play.Behaviour
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import app.rsmusa.play.QueueEnd
import app.rsmusa.play.SongEnd
import app.rsmusa.play.seekWithin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

private const val COVER_PX = 1080

private const val FADE_MS = 300
private const val DRAG_OUT_MS = 230
private const val PRESS_MS = 100L
private const val HOLD_STEP_MS = 400L
private const val PRESS_SIDE = 190f / 170f

@Composable
fun PlayerPage(
    state: PlayState,
    /** True while this page is the one in view. */
    shown: Boolean,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
    top: @Composable () -> Unit,
) {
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
    val lastCover = remember { arrayOfNulls<Bitmap>(1) }
    LaunchedEffect(state.next?.id, state.previous?.id) {
        for (near in listOfNotNull(state.next, state.previous)) Art.full(context, near, COVER_PX)
    }
    // A new song: the old background sinks to black with no cover, then the new cover shows and its background comes up.
    // After a drag the cover is not taken away.
    val black = remember { Animatable(0f) }
    var shownId by remember { mutableStateOf(song?.id) }
    // A change made by dragging is gentler: the cover stays on screen while the background turns over.
    var dragChange by remember { mutableStateOf(false) }
    LaunchedEffect(song?.id) {
        withContext(FullMotion) {
            if (song?.id != shownId) {
                val out = if (dragChange) tween<Float>(DRAG_OUT_MS, easing = LinearEasing) else tween(FADE_MS)
                black.animateTo(1f, out)
                shownId = song?.id
            }
            black.animateTo(0f, if (dragChange) tween(FADE_MS, easing = LinearEasing) else tween(FADE_MS))
            dragChange = false
        }
    }
    val fresh = remember(cover) { cover?.let { backdrop(it) } }
    // Holds the old background while it fades out.
    val held = remember { arrayOf(fresh) }
    if (shownId == song?.id) held[0] = fresh
    val base = held[0]
    var volumeOpen by remember { mutableStateOf(false) }
    val volume = rememberVolume()
    var repeatOpen by remember { mutableStateOf(false) }
    // Kept from the moment it opens, so the next song does not replace what is being read.
    var infoFor by remember { mutableStateOf<Song?>(null) }

    var moreOpen by remember { mutableStateOf(false) }
    var sleepOpen by remember { mutableStateOf(false) }
    var lyrics by rememberSaveable { mutableStateOf(false) }
    val (lyricsStyle, setLyricsStyle) = rememberLyricsStyle()
    var styleOpen by remember { mutableStateOf(false) }
    // The song whose words are being edited; the next song does not change it.
    var editing by remember { mutableStateOf<Song?>(null) }
    val presses = rememberCoverPresses()
    val view = LocalView.current
    val awake = shown && (if (lyrics) NowPlayingLook.screenLyrics else NowPlayingLook.screenTab).on
    DisposableEffect(view, awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }

    Box(
        Modifier
            .fillMaxSize()
            .backdrop(base)
            // The strength setting darkens the background evenly; at 0 it is plain black.
            .drawBehind {
                val dimmed = 1f - NowPlayingLook.blur / MAX_BLUR.toFloat()
                drawRect(Color.Black, alpha = maxOf(black.value, dimmed))
            },
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            top()
            // Repeating one song restarts it, so there is no change to be gentle about.
            val repeatsOne = state.rules.songEnd == SongEnd.ONE
            SongDrag(!lyrics && NowPlayingLook.swipe.on, Modifier.weight(1f).fillMaxWidth(), onChange = { dragChange = !repeatsOne }) {
                if (lyrics) {
                    BackHandler { lyrics = false }
                    LyricsView(
                        song,
                        lyricsStyle,
                        onStyle = { styleOpen = true },
                        onEdit = { editing = song },
                        onClose = { lyrics = false },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                    // The old art stays until the new one has been read.
                    val art = cover ?: lastCover[0].takeIf { dragChange && !missing }
                    lastCover[0] = art
                    Cover(art, missing, state.playing, dragChange || shownId == song?.id, { presses.hold(song) }) {
                        presses.tap(song) { lyrics = true }
                    }
                    Spacer(Modifier.weight(1f))
                }
                Titles(song, state.message, still = sleepOpen)
                Actions(
                    state,
                    onInfo = { infoFor = song },
                    onSleep = { sleepOpen = true },
                    onMore = { moreOpen = true },
                ) { repeatOpen = true }
                Seek(song)
                Transport(state, volume) { volumeOpen = !volumeOpen }
            }
            bar()
        }
        if (volumeOpen) {
            Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures { volumeOpen = false } })
            VolumeCard(
                volume,
                Modifier
                    .align(Alignment.BottomStart)
                    .safeDrawingPadding()
                    // Lower when the tab bar is not under the buttons.
                    .offset(x = shot(63f), y = -shot(if (TabBarSettings.top) 199f else 341f)),
            ) { volumeOpen = false }
        }
        if (styleOpen) LyricsStyleBox(lyricsStyle, setLyricsStyle) { styleOpen = false }
        if (sleepOpen) SleepBox { sleepOpen = false }
        if (repeatOpen) RepeatPanel(state.rules, Playback::setRules) { repeatOpen = false }
        if (moreOpen) PlayerMenu(song, onInfo = { infoFor = song }) { moreOpen = false }
        infoFor?.let { shown ->
            SongInfo(shown, onFolder = { onFolder(it, shown.id) }) { infoFor = null }
        }
        presses.Boxes()
        editing?.let { shown -> LyricsEditor(shown) { editing = null } }
    }
}

@Composable
private fun Titles(song: Song?, message: String?, still: Boolean) {
    val openTag = LocalOpenTag.current
    val year by produceState("", song?.id, song?.modified) {
        value = ""
        if (song != null) value = Details.year(song)
    }
    val cut = still || !NowPlayingLook.scrolling.on
    // Words only: taps below look the song up by the names the library has.
    val named = song?.asPlaying()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = if (NowPlayingLook.centred.on) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Label(named?.shownTitle ?: "Nothing playing", scrollingLine(cut), size = 18.sp, bold = true)
        @Composable
        fun line(tag: TagLink, icon: ImageVector, text: String) {
            Row(
                Modifier.clickable { if (song != null) openTag(tag, song) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (NowPlayingLook.icons.on && text.isNotEmpty()) {
                    Image(icon, null, Modifier.padding(end = 6.dp).size(14.dp), colorFilter = ColorFilter.tint(Grey))
                }
                Label(text, scrollingLine(cut), color = Grey)
            }
        }
        if (NowPlayingLook.artist.on) line(TagLink.ARTIST, Icons.Person, named?.artist ?: "")
        val album = named?.album ?: ""
        val withYear = if (album.isEmpty() || year.isEmpty()) album else "$album ($year)"
        if (NowPlayingLook.album.on) line(TagLink.ALBUM, Icons.Album, withYear)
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
        fun quick(option: String) = !MenuChoices.hides(MenuKind.QUICK, option)
        if (quick(FAVOURITE)) {
            IconButton(if (favorite) Icons.HeartFull else Icons.Heart, "Favourite", left, shot(62f)) {
                if (song != null) Stats.toggleFavorite(song.path)
            }
        }
        if (quick("Song info")) IconButton(Icons.Info, "Song info", left, shot(64f), onClick = onInfo)
        if (quick("Add to playlists")) {
            IconButton(Icons.PlaylistAdd, "Add to playlist", left, shot(66f)) {
                ToPlaylists.ask(listOfNotNull(song?.path))
            }
        }
        if (quick("Sleep timer")) IconButton(Icons.Sleep, "Sleep timer", left, shot(65f), onClick = onSleep)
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
        val at = shown ?: position
        val left = if (NowPlayingLook.remaining.on) "-" + time(duration - at) else time(at)
        Label(left, Modifier.width(48.dp), size = 12.sp)
        Bar(
            fraction = if (duration > 0) position.toFloat() / duration else 0f,
            color = Color.White,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            thumbOnly = NowPlayingLook.thumbOnly.on,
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
private fun Transport(state: PlayState, volume: Volume, onVolume: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(shot(210f)), contentAlignment = Alignment.CenterStart) {
        // Each button is centred where the screenshot has it. The file name button takes the
        // equalizer's place.
        @Composable
        fun at(centre: Float) = Modifier.offset(x = shot(centre - 75f)).size(shot(150f), shot(170f))

        IconButton(volume.icon, "Volume", at(117f), shot(50f), onClick = onVolume)
        TransportButton(
            Icons.Previous,
            "Previous",
            at(301f),
            shot(110f),
            onHold = { seekWithin(Playback.player, -Behaviour.rewindSeconds * 1000L) },
        ) { Playback.previous() }
        TransportButton(
            if (state.playing) Icons.Pause else Icons.Play,
            if (state.playing) "Pause" else "Play",
            at(549f),
            shot(146f),
        ) { Playback.toggle() }
        TransportButton(
            Icons.Next,
            "Next",
            at(778f),
            shot(110f),
            onHold = { seekWithin(Playback.player, Behaviour.forwardSeconds * 1000L) },
        ) { Playback.next() }
        val context = LocalContext.current
        TipBox("File names", { SongNames.show(context, !SongNames.files) }, at(963f)) {
            val colour = if (SongNames.files) Green else Color.White
            Image(Icons.MusicFile, "File names", Modifier.size(shot(64f)), colorFilter = ColorFilter.tint(colour))
        }
    }
    Spacer(Modifier.height(shot(24f)))
}

/**
 * A white button that lights a green square while pressed, and briefly after a quick tap. With
 * [onHold], holding it does that again and again in place of showing the name.
 */
@Composable
private fun TransportButton(
    icon: ImageVector,
    name: String,
    modifier: Modifier,
    size: Dp,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    var lit by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    val hold by rememberUpdatedState(onHold)
    LaunchedEffect(holding) {
        while (holding) {
            hold?.invoke()
            delay(HOLD_STEP_MS)
        }
    }
    LaunchedEffect(source) {
        source.interactions.collectLatest {
            if (it is PressInteraction.Press) {
                lit = true
            } else if (it is PressInteraction.Release || it is PressInteraction.Cancel) {
                holding = false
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
    val longPress: (() -> Unit)? = if (onHold == null) null else ({ holding = true })
    TipBox(name, onClick, modifier.then(square), interaction = source, onHold = longPress) {
        Image(icon, name, Modifier.size(size), colorFilter = ColorFilter.tint(Color.White))
    }
}

/** A line too long for its place scrolls, and fades out at both edges; [still], it is cut short. */
@Composable
internal fun scrollingLine(still: Boolean = false): Modifier {
    if (still) return Modifier.padding(vertical = 2.dp)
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
