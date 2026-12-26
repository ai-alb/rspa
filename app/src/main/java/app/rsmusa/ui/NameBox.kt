package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction

/** Asks for the name of a playlist. A blank name is not taken. */
@Composable
fun NameBox(
    onName: (String) -> Unit,
    title: String = "New Playlist",
    start: String = "",
    ok: String = "OK",
    hint: String = "Name of playlist",
    note: String? = null,
    onClose: () -> Unit,
) {
    val text = rememberTextFieldState(start)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun done() {
        val name = text.text.toString().trim()
        if (name.isNotEmpty()) onName(name)
    }
    Popup(onClose) {
        Label(
            title,
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(40f)),
            size = shotText(48f),
            medium = true,
        )
        if (note != null) {
            Label(note, Modifier.padding(horizontal = shot(63f), vertical = shot(20f)), size = shotText(32f), color = Grey, lines = 3)
        }
        BasicTextField(
            state = text,
            decorator = { field ->
                Box {
                    if (text.text.isEmpty()) Label(hint, color = Grey, size = shotText(44f))
                    field()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = shot(63f)).focusRequester(focus),
            textStyle = TextStyle(color = Color.White, fontSize = shotText(44f)),
            lineLimits = TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(Green),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { done() },
        )
        Box(Modifier.padding(horizontal = shot(63f), vertical = shot(14f)).fillMaxWidth().height(shot(4f)).background(Green))
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton(ok, text.text.isNotBlank(), ::done)
        }
    }
}

/** A word to press at the foot of a box. */
@Composable
fun BoxButton(name: String, onClick: () -> Unit) = BoxButton(name, true, onClick)

/** As above, dim and dead while [on] is false. */
@Composable
fun BoxButton(name: String, on: Boolean, onClick: () -> Unit) {
    val press = Modifier.clickable(interactionSource = null, indication = GreyPress, enabled = on, onClick = onClick)
    Box(press.padding(horizontal = shot(50f), vertical = shot(36f))) {
        val color = if (on) Green else Green.copy(alpha = 0.4f)
        Label(name, size = shotText(36f), color = color, medium = true, spacing = shotText(2f))
    }
}
