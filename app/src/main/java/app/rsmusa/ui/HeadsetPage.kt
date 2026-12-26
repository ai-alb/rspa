package app.rsmusa.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.rsmusa.play.Behaviour
import app.rsmusa.play.Playback

private const val DOUBLE_TITLE = "Earphone button's Double-press action"
private const val TRIPLE_TITLE = "Earphone button's Triple-press action"

/** In the order of `PRESS_NOTHING`, `PRESS_NEXT`, `PRESS_PREVIOUS`. */
private val PRESS_CHOICES = listOf("Do nothing", "Next song", "Previous song")

/** The `Headset, Bluetooth and speakers` page. */
@Composable
fun HeadsetSettings(title: String, onClose: () -> Unit, onAutoplay: () -> Unit) {
    // The count of presses whose box is open, or 0.
    var box by remember { mutableStateOf(0) }
    SettingsPage(title, onClose) {
        Section("Pause when disconnect")
        OptionRow(
            "Pause when disconnect",
            "Pause music when headset, speaker or bluetooth is disconnected",
            Behaviour.pauseOnDisconnect,
            Playback::setPauseOnDisconnect,
        )
        SettingsLine()
        Section("Resume when connect")
        CheckRow(
            "Resume only if paused by disconnection before",
            Behaviour.resumeAfterDisconnectOnly,
            Behaviour::useResumeAfterDisconnectOnly,
        )
        OptionRow("Resume on bluetooth connect", null, Behaviour.resumeOnBluetooth, Behaviour::useResumeOnBluetooth)
        OptionRow("Resume on wired headset/speaker connect", null, Behaviour.resumeOnWired, Behaviour::useResumeOnWired)
        SettingsLine()
        Section("Prevent unwanted autoplay")
        SettingRow("Prevent unwanted autoplay") { onAutoplay() }
        SettingsLine()
        Section("Earphone's mic button")
        SettingRow(DOUBLE_TITLE, PRESS_CHOICES[Behaviour.doublePress]) { box = 2 }
        SettingRow(TRIPLE_TITLE, PRESS_CHOICES[Behaviour.triplePress]) { box = 3 }
        Label(
            "On each earphone's button's press >= 4, you can do Fast-Forward.",
            Modifier.padding(start = shot(192f), end = shot(54f), top = shot(40f), bottom = shot(40f)),
            size = shotText(37f),
            color = Grey,
            lines = 3,
        )
    }
    if (box == 2) {
        ChoiceBox(DOUBLE_TITLE, PRESS_CHOICES, Behaviour.doublePress, Behaviour::useDoublePress, onClose = { box = 0 })
    }
    if (box == 3) {
        ChoiceBox(TRIPLE_TITLE, PRESS_CHOICES, Behaviour.triplePress, Behaviour::useTriplePress, onClose = { box = 0 })
    }
}
