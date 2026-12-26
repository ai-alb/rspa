package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import app.rsmusa.data.SortRules
import app.rsmusa.data.SortTag

/** The chosen tags in a line, as the settings show them. */
fun tagList(tags: Set<SortTag>): String =
    SortTag.entries.filter { it in tags }.joinToString { it.title }.ifEmpty { "None" }

/** "Ignore certain words at beginning while sorting": the words, and the tags it is done for. */
@Composable
fun IgnoreWordsSettings(title: String, onClose: () -> Unit) {
    var words by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf(false) }
    SettingsPage(title, onClose) {
        SettingRow("Ignore these words at beginning", SortRules.words) { words = true }
        SettingRow("Apply this setting for these tags", tagList(SortRules.wordTags)) { tags = true }
    }
    if (words) WordsBox { words = false }
    if (tags) {
        TagsBox("Apply this setting for these tags", null, SortRules.wordTags, SortRules::useWordTags) { tags = false }
    }
}

@Composable
private fun BoxTitle(text: String) {
    Label(
        text,
        Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(30f)),
        size = shotText(48f),
        bold = true,
        lines = 2,
    )
}

@Composable
private fun WordsBox(onClose: () -> Unit) {
    val text = rememberTextFieldState(SortRules.words)
    Popup(onClose) {
        BoxTitle("Ignore these words at beginning")
        BasicTextField(
            state = text,
            modifier = Modifier.fillMaxWidth().padding(horizontal = shot(63f)).background(Panel).padding(shot(30f)),
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(color = Color.White, fontSize = shotText(40f)),
            cursorBrush = SolidColor(Green),
        )
        Label(
            "A space between the words.",
            Modifier.padding(horizontal = shot(63f), vertical = shot(30f)),
            size = shotText(32f),
            color = Grey,
        )
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton("OK") {
                SortRules.useWords(text.text.toString())
                onClose()
            }
        }
    }
}

/** A box of the tags to tick; OK keeps the ticks. */
@Composable
fun TagsBox(title: String, about: String?, chosen: Set<SortTag>, onPick: (Set<SortTag>) -> Unit, onClose: () -> Unit) {
    var ticked by remember { mutableStateOf(chosen) }
    Popup(onClose) {
        BoxTitle(title)
        if (about != null) {
            Label(
                about,
                Modifier.padding(start = shot(63f), end = shot(63f), bottom = shot(30f)),
                size = shotText(32f),
                color = Grey,
                lines = 6,
            )
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            for (tag in SortTag.entries) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = tag in ticked, role = Role.Checkbox) {
                            ticked = if (it) ticked + tag else ticked - tag
                        }
                        .padding(horizontal = shot(69f), vertical = shot(36f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckMark(tag in ticked)
                    Label(tag.title, Modifier.padding(start = shot(69f)), size = shotText(40f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton("OK") {
                onPick(ticked)
                onClose()
            }
        }
    }
}
