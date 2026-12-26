package app.rsmusa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import app.rsmusa.play.Behaviour
import app.rsmusa.play.Playback

private const val STEPS = 4
private val Off = Color(0xFFE0584F)

/** The "Audio focus" box: a slider of levels, and what the level under the thumb does. */
@Composable
fun FocusBox(onClose: () -> Unit) {
    // Follows the finger; the choice is made when it lifts.
    var level by remember { mutableIntStateOf(Behaviour.focusLevel) }
    Popup(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(shot(55f))) {
            Label("Audio focus", size = shotText(48f), medium = true)
            Bar(
                fraction = level / STEPS.toFloat(),
                color = Green,
                modifier = Modifier.padding(horizontal = shot(20f), vertical = shot(30f)),
                height = shot(110f),
                thickness = shot(5f),
                radius = shot(16f),
                track = Color(0xFF555555),
                onChange = { level = step(it) },
                grab = true,
                steps = STEPS,
                dots = true,
                heldRadius = shot(24f),
                halo = shot(40f),
                onDone = {
                    level = step(it)
                    Playback.setFocusLevel(level)
                },
            )
            val name = if (level == 0) "Level 0  (Not recommended)" else "Level $level"
            Label(name, Modifier.padding(bottom = shot(30f)), size = shotText(44f), bold = true)

            FocusLine(level >= 1, level, "Pause music during phone calls")
            if (level >= 1) ResumeRow()
            FocusLine(
                level >= 2,
                level,
                "Pause music when an app request audio-focus for ",
                "long(or unspecified) amount of time",
                ".",
            )
            val does = when {
                level >= 4 -> "Pause music"
                level == 3 -> "Lower the volume"
                else -> "Pause music or lower the volume"
            }
            FocusLine(
                level >= 3,
                level,
                "$does when an app request audio-focus for ",
                "short amount of time",
                ". Examples: notification-sounds, voice-navigation commands from 'Map' app, and other small audios.",
            )
            FocusLine(level >= 3, 1, "3rd party apps must specify that they want audio-focus for short amount of time.", size = 28f)
        }
    }
}

private fun step(fraction: Float): Int = (fraction * STEPS + 0.5f).toInt().coerceIn(0, STEPS)

/** One thing a level does; struck out in red when the level does not. */
@Composable
private fun FocusLine(on: Boolean, level: Int, before: String, strong: String = "", after: String = "", size: Float = 34f) {
    // The small print under the last line carries no mark of its own.
    val mark = when {
        size < 34f -> ""
        level == 0 -> "• "
        on -> "✓ "
        else -> "• "
    }
    val words = buildAnnotatedString {
        append(mark)
        append(before)
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(strong) }
        append(after)
    }
    BasicText(
        words,
        Modifier.padding(bottom = shot(20f)),
        style = TextStyle(
            color = if (on) Color.White else Off,
            fontSize = shotText(size),
            textDecoration = if (on) null else TextDecoration.LineThrough,
        ),
    )
}

@Composable
private fun ResumeRow() {
    val on = Behaviour.resumeAfterCall
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Checkbox, onValueChange = Playback::setResumeAfterCall)
            .padding(start = shot(50f), top = shot(10f), bottom = shot(30f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckMark(on)
        Label("Resume after call ends", Modifier.padding(start = shot(25f)), size = shotText(34f))
    }
}
