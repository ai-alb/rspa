package app.rsmusa.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.play.Sleep
import app.rsmusa.play.SleepTimer
import kotlinx.coroutines.delay

private enum class Page { PICK, TIME, SONGS, SONG }

private val SleepEdge = Color(0xFF4A4A4A)

/** The sleep timer: what is running, else the choices for a new one. */
@Composable
fun SleepBox(onClose: () -> Unit) {
    val context = LocalContext.current
    val running by SleepTimer.state.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf(Page.PICK) }

    fun start(sleep: Sleep, words: String) {
        SleepTimer.set(sleep)
        Toast.makeText(context, "rsmusa will stop after$words", Toast.LENGTH_SHORT).show()
        onClose()
    }

    fun time(minutes: Int, lastToEnd: Boolean, fade: Boolean) {
        val hours = minutes / 60
        val rest = minutes % 60
        val words = listOfNotNull(
            if (hours > 0) "$hours hour" + (if (hours > 1) "s" else "") else null,
            if (rest > 0) "$rest minute" + (if (rest > 1) "s" else "") else null,
        ).joinToString(", ")
        val endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        start(Sleep.Time(endsAt, lastToEnd, fade), ": $words")
    }

    fun songs(count: Int, fade: Boolean) {
        start(Sleep.Songs(count, fade), if (count == 1) " 1 song." else " $count songs.")
    }

    Popup(onClose) {
        val now = running
        when {
            now != null -> Running(now, onClose)
            page == Page.TIME -> TimeEntry({ page = Page.PICK }) { minutes, last, fade -> time(minutes, last, fade) }
            page == Page.SONG -> SleepSongs(onClose)
            page == Page.SONGS -> SongsEntry({ page = Page.PICK }) { count, fade -> songs(count, fade) }
            else -> {
                Heading("Stop after hh:mm time")
                Choices(
                    "0:15:00" to { time(15, false, false) },
                    "1:30:00" to { time(90, false, false) },
                    "h : mm ?" to { page = Page.TIME },
                )
                Heading("Stop after N songs")
                Choices(
                    "N = 5" to { songs(5, false) },
                    "N = 10" to { songs(10, false) },
                    "N = ?" to { page = Page.SONGS },
                )
                Box(Modifier.fillMaxWidth().clickable { page = Page.SONG }, contentAlignment = Alignment.Center) {
                    Label("After a specific song", Modifier.padding(shot(40f)), size = shotText(36f), color = Grey)
                }
            }
        }
    }
}

@Composable
private fun Running(sleep: Sleep, onClose: () -> Unit) {
    val words by produceState("", sleep) {
        while (true) {
            value = when (sleep) {
                is Sleep.Songs -> if (sleep.left == 1) "after 1 song." else "after ${sleep.left} songs."
                is Sleep.Time -> {
                    // Rounded up, so that a new timer of 15 minutes reads 15:00.
                    val left = (sleep.endsAt - SystemClock.elapsedRealtime() + 999).coerceAtLeast(0) / 1000
                    if (left == 0L) "the end of this song." else clock(left)
                }
            }
            delay(250)
        }
    }
    Label("rsmusa will stop after:", Modifier.padding(shot(40f)), size = shotText(40f), color = Grey)
    Box(Modifier.fillMaxWidth().padding(shot(30f)), contentAlignment = Alignment.Center) {
        Label(words, size = shotText(52f), bold = true)
    }
    Actions("OK", onClose, "RESET TIMER") { SleepTimer.reset() }
}

private fun clock(seconds: Long): String {
    val ms = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds < 3600) ms else "${seconds / 3600}:$ms"
}

@Composable
private fun TimeEntry(onBack: () -> Unit, onSet: (Int, Boolean, Boolean) -> Unit) {
    var hours by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("15") }
    var last by remember { mutableStateOf(true) }
    var fade by remember { mutableStateOf(false) }
    Label("Stop after hh:mm time", Modifier.padding(shot(40f)), size = shotText(40f), color = Grey)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DigitField(hours, "hh") { hours = it }
        Label(" : ", size = shotText(44f))
        DigitField(minutes, "mm") { minutes = it }
    }
    Check(last, "Play last song till end") { last = !last }
    // Fading needs a last song to fade.
    Box(Modifier.alpha(if (last) 1f else 0.4f)) {
        Check(fade && last, "Gradually fade out volume of the last song") { if (last) fade = !fade }
    }
    Actions("BACK", onBack, "SET TIMER") {
        val total = (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)
        if (total > 0) onSet(total, last, fade && last)
    }
}

@Composable
private fun SongsEntry(onBack: () -> Unit, onSet: (Int, Boolean) -> Unit) {
    var count by remember { mutableStateOf("5") }
    var fade by remember { mutableStateOf(false) }
    Label("Stop after N songs", Modifier.padding(shot(40f)), size = shotText(40f), color = Grey)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label("N = ", size = shotText(44f), bold = true)
        DigitField(count, "N") { count = it }
    }
    Check(fade, "Gradually fade out volume of the last song") { fade = !fade }
    Actions("BACK", onBack, "SET TIMER") {
        val songs = count.toIntOrNull() ?: 0
        if (songs > 0) onSet(songs, fade)
    }
}

/** A field for up to three digits. */
@Composable
fun DigitField(value: String, hint: String, onChange: (String) -> Unit) {
    val text = rememberTextFieldState(value)
    LaunchedEffect(text) {
        snapshotFlow { text.text.toString() }.collect { onChange(it) }
    }
    BasicTextField(
        state = text,
        modifier = Modifier.width(shot(150f)).border(shot(3f), SleepEdge, RoundedCornerShape(shot(10f))).padding(vertical = shot(30f)),
        inputTransformation = InputTransformation {
            if (length > 3 || !asCharSequence().all { it in '0'..'9' }) revertAllChanges()
        },
        textStyle = TextStyle(color = Color.White, fontSize = shotText(44f), textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(Green),
        decorator = { field ->
            Box(contentAlignment = Alignment.Center) {
                if (text.text.isEmpty()) Label(hint, size = shotText(40f), color = Grey)
                field()
            }
        },
    )
}

@Composable
private fun Heading(text: String) {
    Box(
        Modifier.fillMaxWidth().padding(start = shot(60f), end = shot(60f), top = shot(40f))
            .border(shot(3f), SleepEdge, RoundedCornerShape(shot(10f))),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, Modifier.padding(shot(30f)), size = shotText(38f), color = Green, bold = true)
    }
}

@Composable
private fun ColumnScope.Choices(vararg choices: Pair<String, () -> Unit>) {
    Row(
        Modifier.align(Alignment.CenterHorizontally).padding(top = shot(30f)),
        horizontalArrangement = Arrangement.spacedBy(shot(30f)),
    ) {
        for ((name, onClick) in choices) {
            Box(
                Modifier.border(shot(3f), SleepEdge, RoundedCornerShape(shot(10f))).clickable(onClick = onClick),
            ) {
                Label(name, Modifier.padding(horizontal = shot(36f), vertical = shot(30f)), size = shotText(36f))
            }
        }
    }
}

@Composable
private fun Actions(left: String, onLeft: () -> Unit, right: String, onRight: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Box(Modifier.clickable(onClick = onLeft).padding(shot(45f))) {
            Label(left, size = shotText(36f), color = Green, bold = true)
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.clickable(onClick = onRight).padding(shot(45f))) {
            Label(right, size = shotText(36f), color = Green, bold = true)
        }
    }
}
