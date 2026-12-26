package app.rsmusa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import app.rsmusa.data.Library

/** Asks for the length under which songs are left out. */
@Composable
fun ShortSongsBox(onClose: () -> Unit) {
    val seconds = remember { Library.minDurationMs / 1000 }
    var mm by remember { mutableStateOf(if (seconds > 0) (seconds / 60).toString() else "") }
    var ss by remember { mutableStateOf(if (seconds > 0) (seconds % 60).toString() else "") }
    Popup(onClose) {
        BasicText(
            buildAnnotatedString {
                append("Songs and audio clips ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("smaller than") }
                append(" this duration will be excluded from scanning.")
            },
            Modifier.padding(start = shot(63f), end = shot(63f), top = shot(50f), bottom = shot(40f)),
            style = TextStyle(color = Color.White, fontSize = shotText(38f)),
        )
        Row(
            Modifier.padding(horizontal = shot(63f)),
            horizontalArrangement = Arrangement.spacedBy(shot(25f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DigitField(mm, "mm") { mm = it }
            Label(":", size = shotText(44f), color = Grey)
            DigitField(ss, "ss") { ss = it }
        }
        Label(
            "Keeping these both values empty or 0:0 will not exclude any file.",
            Modifier.padding(horizontal = shot(63f), vertical = shot(30f)),
            size = shotText(32f),
            color = Grey,
            lines = 3,
        )
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton("SAVE") {
                // An empty field counts as zero.
                Library.setMinDuration(((mm.toLongOrNull() ?: 0) * 60 + (ss.toLongOrNull() ?: 0)) * 1000)
                onClose()
            }
        }
    }
}
