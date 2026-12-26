package app.rsmusa.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import app.rsmusa.play.Behaviour

internal const val SEEK_TITLE = "Make the 'Next'/'Previous' buttons work like 'Fast-Forward'/'Rewind' buttons."
internal const val SEEK_ABOUT =
    "This is useful for fast-forwarding or rewinding using the 'Next'/'Previous' buttons on headphones, " +
        "remote controls, etc."
private const val SEEK_OUTSIDE =
    "This applies to the 'Next'/'Previous' buttons that are pressed from outside the app's main UI, " +
        "such as from notifications, widgets, headphones, remote controls, etc."

/** The switch that turns the outside skip buttons into seek buttons, with what that means. */
@Composable
fun SeekButtonsBox(onClose: () -> Unit) {
    Popup(onClose) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(Behaviour.buttonsSeek, role = Role.Switch, onValueChange = Behaviour::useButtonsSeek)
                .padding(horizontal = shot(63f), vertical = shot(50f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(SEEK_TITLE, Modifier.weight(1f).padding(end = shot(40f)), size = shotText(40f), bold = true, lines = 4)
            Switch(Behaviour.buttonsSeek)
        }
        for (note in listOf(SEEK_ABOUT, SEEK_OUTSIDE)) {
            Label(
                note,
                Modifier.padding(start = shot(63f), end = shot(63f), bottom = shot(40f)),
                size = shotText(34f),
                color = Grey,
                lines = 6,
            )
        }
    }
}

/** Asks for a number of seconds. Nothing or zero leaves it as it was. */
@Composable
fun SecondsBox(title: String, now: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf(now.toString()) }
    Popup(onClose) {
        Label(
            "$title (in seconds)",
            Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(40f)),
            size = shotText(48f),
            medium = true,
            lines = 2,
        )
        Row(Modifier.padding(horizontal = shot(63f))) {
            DigitField(text, "s") { text = it }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton("OK") {
                text.toIntOrNull()?.takeIf { it > 0 }?.let(onPick)
                onClose()
            }
        }
    }
}
