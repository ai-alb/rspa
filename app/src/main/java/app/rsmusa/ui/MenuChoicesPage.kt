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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** The `Options and menus` page: a row for each menu, with a box of ticks. */
@Composable
fun MenuChoicesSettings(title: String, onClose: () -> Unit) {
    var open by remember { mutableStateOf<MenuKind?>(null) }
    SettingsPage(title, onClose) {
        for (kind in MenuKind.entries) SettingRow(kind.row) { open = kind }
    }
    open?.let { kind -> MenuChoiceBox(kind) { open = null } }
}

@Composable
private fun MenuChoiceBox(kind: MenuKind, onClose: () -> Unit) {
    var gone by remember { mutableStateOf(MenuChoices.hidden(kind)) }
    Popup(onClose) {
        Label(
            kind.row,
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f), end = shot(30f)),
            size = shotText(48f),
            bold = true,
            lines = 2,
        )
        // Scrolls where the screen is too low for every line.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            for (option in kind.options) {
                Check(option !in gone, option) { gone = if (option in gone) gone - option else gone + option }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton("SAVE") {
                MenuChoices.hide(kind, gone)
                onClose()
            }
        }
    }
}
