package app.rsmusa.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A box that shows a text from a file as it is, under [title]. [onOpen] is given when the text is
 * something that can be opened. [atEnd] starts at the last line, for a text that grows downwards.
 */
@Composable
fun TextBox(
    title: String,
    text: String,
    close: String,
    onClose: () -> Unit,
    onOpen: (() -> Unit)? = null,
    atEnd: Boolean = false,
) {
    // Line by line, so that a long file is only laid out where it is looked at.
    val lines = text.lines()
    val list = rememberLazyListState(if (atEnd) lines.lastIndex else 0)
    Popup(onClose) {
        Label(
            title,
            Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(40f)),
            size = shotText(48f),
            bold = true,
            lines = 3,
        )
        LazyColumn(
            Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = shot(63f)),
            state = list,
        ) {
            items(lines.size) { Label(lines[it], size = shotText(36f), color = Grey, lines = Int.MAX_VALUE) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            if (onOpen != null) BoxButton("OPEN", onOpen)
            BoxButton(close, onClose)
        }
    }
}
