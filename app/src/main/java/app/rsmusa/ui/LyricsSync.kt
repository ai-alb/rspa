package app.rsmusa.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.rsmusa.data.Song
import app.rsmusa.play.Playback
import kotlinx.coroutines.delay

private const val TICK_MS = 100L
private const val SKIP_MS = 10_000L
private val Frame = Color(0xFF3C3C3C)

private val firstTime = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\]""")
private val allTimes = Regex("""^(?:\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]\s*)+""")
private val aboutLine = Regex("""^\[[a-zA-Z#]+:.*\]$""")
private val offsetLine = Regex("""\[offset:\s*([+-]?\d{1,9})\s*\]""", RegexOption.IGNORE_CASE)

/** A line of words: its place among the text's lines, its first time, the times as written, the words. */
private data class SyncRow(val at: Int, val ms: Long?, val times: String, val words: String)

private fun rows(text: String): List<SyncRow> {
    val lines = text.split('\n')
    return lines.mapIndexedNotNull { at, line ->
        val body = line.removeSuffix("\r").trimStart()
        val times = allTimes.find(body)?.value.orEmpty()
        val skipped = times.isEmpty() && (aboutLine.matches(body.trimEnd()) || (body.isEmpty() && at == lines.lastIndex))
        if (skipped) {
            null
        } else {
            val ms = firstTime.find(times)?.let {
                val (minutes, seconds, part) = it.destructured
                minutes.toLong() * 60_000 + seconds.toLong() * 1000 + part.padEnd(3, '0').toLong()
            }
            SyncRow(at, ms, times, body.substring(times.length))
        }
    }
}

/** Rewrites one line of the text and leaves every other as it was. */
private fun TextFieldState.setLine(row: SyncRow, times: String, words: String) {
    val lines = text.toString().split('\n').toMutableList()
    if (row.at !in lines.indices) return
    val end = if (lines[row.at].endsWith("\r")) "\r" else ""
    lines[row.at] = times + words + end
    val new = lines.joinToString("\n")
    edit { replace(0, length, new) }
}

private fun stamp(ms: Long): String {
    val hundredths = ms.coerceAtLeast(0) / 10
    val minutes = (hundredths / 6000).toString()
    val seconds = (hundredths / 100 % 60).toString().padStart(2, '0')
    return "$minutes:$seconds.${(hundredths % 100).toString().padStart(2, '0')}"
}

/** The words line by line, each with its time, and the player controls to set the times by. */
@Composable
fun LyricsSync(song: Song, text: TextFieldState, modifier: Modifier) {
    val context = LocalContext.current
    val state by Playback.state.collectAsStateWithLifecycle()
    // The player only speaks for the song being edited.
    val here = state.song?.id == song.id
    var position by remember { mutableLongStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(here, owner) {
        if (!here) {
            position = 0L
        } else {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    position = Playback.player.currentPosition
                    delay(TICK_MS)
                }
            }
        }
    }
    val all = text.text.toString()
    val lines = remember(all) { rows(all) }
    // A file's offset moves all its times; a positive one shows the words sooner.
    val shift = remember(all) { offsetLine.find(all)?.groupValues?.get(1)?.toLong() ?: 0L }
    Column(modifier) {
        if (lines.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Label("No lines. Write the words under Simple.", color = Grey, size = shotText(38f), lines = 3)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(shot(43f)),
                contentPadding = PaddingValues(bottom = shot(30f)),
            ) {
                items(lines, key = { it.at }) { row ->
                    SyncLine(
                        row,
                        onWords = { text.setLine(row, row.times, it) },
                        onTime = {
                            if (here) {
                                val new = "[" + stamp(Playback.player.currentPosition + shift).padStart(8, '0') + "]"
                                val times = if (row.times.isEmpty()) new else firstTime.replaceFirst(row.times, new)
                                text.setLine(row, times, row.words)
                            } else {
                                notPlaying(context)
                            }
                        },
                        onPlay = {
                            val ms = row.ms
                            if (!here) {
                                notPlaying(context)
                            } else if (ms != null) {
                                Playback.seekTo((ms - shift).coerceAtLeast(0))
                                if (!state.playing) Playback.toggle()
                            }
                        },
                    )
                }
            }
        }
        val length = song.durationMs.coerceAtLeast(1)
        Bar(position.toFloat() / length, Green, Modifier.padding(horizontal = shot(20f))) {
            if (!here) {
                notPlaying(context)
            } else if (song.durationMs > 0) {
                Playback.seekTo((it * length).toLong())
            }
        }
        Row(Modifier.padding(bottom = shot(36f)), verticalAlignment = Alignment.CenterVertically) {
            val playing = here && state.playing
            Control(if (playing) Icons.Pause else Icons.Play, if (playing) "Pause" else "Play") {
                if (here) Playback.toggle() else notPlaying(context)
            }
            Control(Icons.Rewind, "Back 10 seconds") {
                if (here) {
                    Playback.seekTo((Playback.player.currentPosition - SKIP_MS).coerceAtLeast(0))
                } else {
                    notPlaying(context)
                }
            }
            Control(Icons.FastForward, "Forward 10 seconds") {
                if (here) {
                    Playback.seekTo((Playback.player.currentPosition + SKIP_MS).coerceAtMost(if (song.durationMs > 0) length else Long.MAX_VALUE))
                } else {
                    notPlaying(context)
                }
            }
            Image(Icons.Stopwatch, null, Modifier.padding(start = shot(20f)).size(shot(46f)), colorFilter = ColorFilter.tint(Grey))
            Label(stamp(position), Modifier.padding(start = shot(20f)), size = shotText(38f), color = Grey, medium = true)
        }
    }
}

@Composable
private fun SyncLine(row: SyncRow, onWords: (String) -> Unit, onTime: () -> Unit, onPlay: () -> Unit) {
    val field = remember { TextFieldState(row.words) }
    val changed by rememberUpdatedState(onWords)
    // The words can also change under the row, from another tab or a paste.
    LaunchedEffect(row.words) {
        if (field.text.toString() != row.words) field.setTextAndPlaceCursorAtEnd(row.words)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = shot(166f))
            .border(shot(3f), Frame, RoundedCornerShape(shot(20f))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.width(shot(170f)).clickable(onClickLabel = "Set time", onClick = onTime).padding(vertical = shot(28f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(Icons.Stopwatch, "Set time", Modifier.size(shot(46f)), colorFilter = ColorFilter.tint(Color.White))
            Label(row.ms?.let(::stamp) ?: "-:--.--", size = shotText(32f), medium = true)
        }
        Box(Modifier.width(shot(3f)).height(shot(106f)).background(Frame))
        BasicTextField(
            state = field,
            // One row is one line of the file.
            inputTransformation = InputTransformation {
                for (i in 0 until length) if (asCharSequence()[i] == '\n') replace(i, i + 1, " ")
                changed(asCharSequence().toString())
            },
            modifier = Modifier.weight(1f).padding(horizontal = shot(22f), vertical = shot(20f)),
            textStyle = TextStyle(color = Color.White, fontSize = shotText(42f), lineHeight = shotText(49f)),
            cursorBrush = SolidColor(Green),
        )
        Box(Modifier.size(shot(100f)).clickable(onClickLabel = "Play from here", onClick = onPlay), Alignment.Center) {
            Image(Icons.Play, "Play from here", Modifier.size(shot(42f)), colorFilter = ColorFilter.tint(Grey))
        }
    }
}

@Composable
private fun Control(icon: ImageVector, name: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = shot(22f))
            .size(width = shot(125f), height = shot(96f))
            .border(shot(3f), Frame, RoundedCornerShape(shot(14f)))
            .clickable(onClickLabel = name, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, name, Modifier.size(shot(56f)), colorFilter = ColorFilter.tint(Color.White))
    }
}

private fun notPlaying(context: Context) {
    Toast.makeText(context, "This song is not the one playing", Toast.LENGTH_SHORT).show()
}
