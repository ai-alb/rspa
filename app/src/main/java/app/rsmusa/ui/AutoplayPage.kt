package app.rsmusa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import app.rsmusa.play.Behaviour

private const val ABOUT_TITLE = "What does this feature do?"
private const val ABOUT = "Some cars, headsets and speakers send a 'play' command by themselves when " +
    "they connect or disconnect, so music starts when you did not ask for it.\n\n" +
    "When this is on, 'play' commands from outside the app are ignored for a few seconds after a " +
    "device connects or disconnects. The play buttons inside the app always work."

/** The `Prevent unwanted autoplay` page. */
@Composable
fun AutoplaySettings(title: String, onClose: () -> Unit) {
    var about by rememberSaveable { mutableStateOf(false) }
    SettingsPage(title, onClose) {
        SettingRow(ABOUT_TITLE) { about = true }
        OptionRow(title, null, Behaviour.preventAutoplay, Behaviour::usePreventAutoplay)
        StrictRow()
    }
    if (about) {
        Popup({ about = false }) {
            Label(
                ABOUT_TITLE,
                Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
                size = shotText(46f),
                bold = true,
                lines = 2,
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Label(ABOUT, Modifier.padding(horizontal = shot(63f)), size = shotText(37f), lines = 30)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
                Spacer(Modifier.weight(1f))
                BoxButton("GOT IT") { about = false }
            }
        }
    }
}

/** Dim, and dead to the touch, while the feature itself is off. */
@Composable
private fun StrictRow() {
    val usable = Behaviour.preventAutoplay
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (usable) 1f else 0.4f)
            .toggleable(
                value = Behaviour.strictAutoplay,
                enabled = usable,
                role = Role.Checkbox,
                onValueChange = Behaviour::useStrictAutoplay,
            )
            .padding(start = shot(192f), end = shot(70f), top = shot(40f), bottom = shot(40f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = shot(60f))) {
            Label("More strict restrictions", size = shotText(42f), lines = 2)
            Label(
                "Ignores all 'play-commands' when app is not running. When this option enabled, you " +
                    "will not able to start playback remotely if the app is not running.",
                size = shotText(34f),
                color = Grey,
                lines = 8,
            )
        }
        CheckMark(Behaviour.strictAutoplay)
    }
}
