package app.rsmusa.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.rsmusa.data.LyricLine
import app.rsmusa.data.Lyrics
import app.rsmusa.data.LyricsTl
import app.rsmusa.data.SongWords
import app.rsmusa.data.Song
import app.rsmusa.data.TagRules
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.window.Popup as FloatingBox

private const val SCROLL_MS = 300
private const val LOOK_MS = 200L
private val Band = Color(0x73000000)
private val Other = Color(0xFFD0D0D0)

/** Takes the cover's place: the words, the sung line kept in the middle. A tap on a timed line seeks. */
@Composable
fun LyricsView(
    song: Song?,
    style: LyricsStyle,
    onStyle: () -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    // The source picked for this song here; null follows the settings.
    var pickedFile by remember(song?.id) { mutableStateOf<Boolean?>(null) }
    val preferFile = pickedFile ?: !TagRules.embeddedFirst
    val words by produceState<SongWords?>(null, song?.id, song?.modified, lyricsSaves, preferFile) {
        value = null
        value = if (song == null) {
            SongWords(emptyList(), false)
        } else {
            withContext(Dispatchers.IO) {
                val loaded = Lyrics.load(song.path, preferFile)
                loaded.copy(lines = LyricsTl.attach(song.path, loaded.lines))
            }
        }
    }
    // The places of the picked lines while picking them, else null. Other words drop it.
    var picked by remember(words) { mutableStateOf<Set<Int>?>(null) }
    Column(modifier) {
        val shown = words
        val picks = picked
        if (picks != null && shown != null) {
            BackHandler { picked = null }
            PickBar(shown.lines, picks, { picked = it }) { picked = null }
        } else {
            TopBar(context, words, { pickedFile = it }, { picked = emptySet() }, onStyle, onEdit, onClose)
        }
        if (picks == null && song != null && shown != null && LyricsTl.usable(shown.lines).isNotEmpty()) {
            LyricsTlBar(song, shown.lines)
        }
        if (shown != null && shown.lines.isEmpty()) {
            val none = if (song == null || shown.fromFile) {
                "No lyrics"
            } else {
                "Could not find embedded lyrics in tags of \"${song.path.substringAfterLast('/')}\" file."
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Line(LyricLine(null, none), false, style, spaced = false)
            }
        } else if (shown != null) {
            Words(song, shown.lines, style, picks, { picked = it }, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

@Composable
private fun TopBar(
    context: Context,
    words: SongWords?,
    onSource: (Boolean) -> Unit,
    onPick: () -> Unit,
    onStyle: () -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(shot(128f)), verticalAlignment = Alignment.CenterVertically) {
        SourcePick(context, words, onSource)
        Spacer(Modifier.weight(1f))
        val button = Modifier.size(shot(127f))
        IconButton(Icons.Edit, "Edit lyrics", button, shot(48f), onClick = onEdit)
        // Nothing to pick lines from without words.
        if (words?.lines?.isNotEmpty() == true) {
            IconButton(Icons.CheckCircle, "Select lines", button, shot(52f), onClick = onPick)
        }
        IconButton(Icons.TextSize, "Lyrics appearance", button, shot(52f), onClick = onStyle)
        IconButton(Icons.Close, "Close lyrics", button, shot(48f), onClick = onClose)
    }
}

/** Where the words come from. Opens a choice when the song has both kinds. */
@Composable
private fun SourcePick(context: Context, words: SongWords?, onSource: (Boolean) -> Unit) {
    var open by remember(words) { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clickable {
                    if (words == null) return@clickable
                    if (words.both) {
                        open = true
                    } else {
                        val only = when {
                            words.lines.isEmpty() -> "No lyrics"
                            words.fromFile -> "Only a .LRC file for this song"
                            else -> "Only embedded lyrics for this song"
                        }
                        Toast.makeText(context, only, Toast.LENGTH_SHORT).show()
                    }
                }
                .padding(horizontal = shot(44f), vertical = shot(30f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val source = when {
                words == null -> ""
                words.fromFile -> ".LRC file"
                else -> "Embedded lyrics"
            }
            Label(source, color = Grey, size = shotText(32f))
            Image(Icons.ExpandMore, null, Modifier.size(shot(34f)), colorFilter = ColorFilter.tint(Grey))
        }
        if (open && words != null) {
            val below = with(LocalDensity.current) { shot(110f).roundToPx() }
            val left = with(LocalDensity.current) { shot(30f).roundToPx() }
            FloatingBox(
                offset = IntOffset(left, below),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier
                        .width(shot(520f))
                        .background(Sheet, RoundedCornerShape(shot(20f)))
                        .border(shot(3f), Edge, RoundedCornerShape(shot(20f)))
                        .padding(vertical = shot(16f)),
                ) {
                    listOf("Embedded lyrics" to false, ".LRC file" to true).forEach { (name, file) ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(shot(127f))
                                .clickable {
                                    open = false
                                    onSource(file)
                                }
                                .padding(horizontal = shot(44f)),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Label(name, color = if (words.fromFile == file) Green else Color.White, size = shotText(42f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Words(
    song: Song?,
    lines: List<LyricLine>,
    style: LyricsStyle,
    picked: Set<Int>?,
    onPicked: (Set<Int>) -> Unit,
    modifier: Modifier,
) {
    val timed = lines.firstOrNull()?.atMs != null
    val list = remember(lines) { LazyListState() }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var position by remember(song?.id) { mutableLongStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(song?.id, owner, timed) {
        if (timed) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    position = Playback.player.currentPosition
                    delay(LOOK_MS)
                }
            }
        }
    }
    val current = if (timed) lines.indexOfLast { (it.atMs ?: 0L) <= position } else -1
    BoxWithConstraints(modifier) {
        val height = maxHeight
        // Follows on each new line. After a scroll by hand it comes back with the next one.
        val picking = picked != null
        LaunchedEffect(list, current, height, style, picking) {
            // The list stays put while lines are being picked.
            if (!timed || dragged || picking) return@LaunchedEffect
            val target = current.coerceAtLeast(0)
            withContext(FullMotion) {
                // The bold line may be taller than it was; wait until it has been laid out.
                withFrameNanos { }
                if (list.layoutInfo.visibleItemsInfo.none { it.index == target }) list.scrollToItem(target)
                val info = list.layoutInfo
                val item = info.visibleItemsInfo.firstOrNull { it.index == target }
                if (item != null) {
                    val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
                    list.animateScrollBy((item.offset + item.size / 2 - middle).toFloat(), tween(SCROLL_MS))
                }
            }
        }
        // Songs with lines under the words get more room between one block and the next.
        val spaced = lines.any { it.english != null && style.english || it.words != null && style.words }
        LazyColumn(
            Modifier.fillMaxSize().fadedEnds(),
            state = list,
            // Room for the first and last line to reach the middle.
            contentPadding = PaddingValues(vertical = if (timed) height / 2 else 16.dp),
        ) {
            itemsIndexed(lines) { index, line ->
                if (picked == null) {
                    Line(line, index == current, style, spaced)
                } else {
                    val on = index in picked
                    PickRow(on, { onPicked(if (on) picked - index else picked + index) }) {
                        Line(line, index == current, style, spaced, seeks = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(line: LyricLine, sung: Boolean, style: LyricsStyle, spaced: Boolean, seeks: Boolean = true) {
    val pixels = style.pixels
    // As `rsmus`: under lines the words are smaller and the English line has the full size.
    val own = if (spaced) pixels * 0.8f else pixels
    val at = line.atMs?.takeIf { seeks }
    val seek = if (at != null) Modifier.clickable { Playback.seekTo(at.coerceAtLeast(0)) } else Modifier
    val face = if (style.serif) FontFamily.Serif else FontFamily.SansSerif
    val side = when (style.align) {
        0 -> TextAlign.Left
        2 -> TextAlign.Right
        else -> TextAlign.Center
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = shot(if (spaced) pixels * 0.35f else 0f))
            .background(if (sung) Band else Color.Transparent)
            .then(seek)
            .padding(horizontal = shot(30f), vertical = shot(17f)),
    ) {
        BasicText(
            line.text,
            Modifier.fillMaxWidth(),
            style = TextStyle(
                color = if (sung) Color.White else Other,
                fontSize = shotText(own),
                lineHeight = shotText(own * 1.21f),
                // Every line gets exactly that height, the first and last too.
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                fontWeight = if (sung) FontWeight.Bold else FontWeight.Normal,
                fontFamily = face,
                textAlign = side,
            ),
        )
        val small = TextStyle(fontSize = shotText(pixels), fontFamily = face, textAlign = side)
        // Lines not being sung are fainter, each in its own colour.
        val faint = if (sung) 1f else 0.7f
        val apart = Modifier.fillMaxWidth().padding(top = shot(pixels * 0.1f))
        val english = line.english?.takeIf { style.english }
        if (english != null) {
            BasicText(english, apart, style = small.copy(color = English.copy(alpha = faint)))
        }
        val words = line.words?.takeIf { style.words }
        if (words != null) {
            BasicText(
                wordList(words, faint),
                apart,
                style = small.copy(color = Meaning.copy(alpha = 0.55f * faint), fontSize = shotText(pixels * 0.8f)),
            )
        }
    }
}

/** A light tint of the accent, as `rsmus` colours a translation. */
private val English = Color(0xFFA8FAC5)
private val SourceWord = Color(0xFFF5D08A)
private val Meaning = Color.White

/** `word = meaning ; ...` with each source word in its own colour; a line breaks only between pairs. */
private fun wordList(words: String, faint: Float): AnnotatedString = buildAnnotatedString {
    words.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { i, pair ->
        if (i > 0) append("  \u00b7  ")
        val whole = pair.replace(' ', '\u00a0')
        val cut = whole.indexOf('=')
        if (cut < 0) {
            append(whole)
        } else {
            withStyle(SpanStyle(color = SourceWord.copy(alpha = faint))) { append(whole.substring(0, cut)) }
            append(whole.substring(cut))
        }
    }
}

/** Text thins out at the top and bottom edges. */
private fun Modifier.fadedEnds(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val edge = (size.width * 0.065f / size.height).coerceIn(0f, 0.5f)
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                edge to Color.Black,
                1f - edge to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
