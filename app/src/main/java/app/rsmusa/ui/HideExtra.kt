package app.rsmusa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.rsmusa.data.TagRules

private const val ABOUT_TITLE = "What does this feature do?"
private const val ABOUT = "Suppose title and artist of a song are like this:\n" +
    "Title:\n\"Example Title123 - 320kbps | DownloadMp3SongBlaBla.com\"\n" +
    "Artist:\n\"Example Artist123 (www.DownloadMp3SongBlaBla.com)\"\n\n" +
    "When you turn on this feature, they will become like this:\n" +
    "Title: \"Example Title123\"\nArtist: \"Example Artist123\"\n\n" +
    "In short, it hides extra information such as websites names and other extra things from tags.\n\n" +
    "You can turn on this feature either for currently playing song only or for all songs in the library."

/** Hiding web addresses and the like from tags. The files keep their text. */
@Composable
fun HideExtraSettings(title: String, onClose: () -> Unit) {
    var about by rememberSaveable { mutableStateOf(false) }
    SettingsPage(title, onClose) {
        Check(
            TagRules.hideNow,
            "Hide website's names and other extra things from the tags of Currently Playing Song only. " +
                "Applies to 'Now playing' screen, Notifications, Widgets, and Lock-screen only.",
            lines = 6,
        ) { TagRules.useHideNow(!TagRules.hideNow) }
        Check(
            TagRules.hideAll,
            "Hide website's names and other extra things from the tags of All Songs. Applies everywhere.",
            lines = 6,
        ) { TagRules.useHideAll(!TagRules.hideAll) }
        SettingRow(ABOUT_TITLE) { about = true }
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
