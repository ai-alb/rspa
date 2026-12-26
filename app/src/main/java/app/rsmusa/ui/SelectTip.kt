package app.rsmusa.ui

import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

private const val SEEN = "tip_select"

/** True until the user has put the tip on long-pressing away. */
fun selectTipDue(context: Context): Boolean =
    !context.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean(SEEN, false)

/** Shown on picking songs from a menu: a long press does the same. */
@Composable
fun SelectTip(context: Context, onClose: () -> Unit) {
    Popup(onClose) {
        Label("Tip!", Modifier.padding(start = shot(62f), top = shot(66f)), size = shotText(54f), bold = true)
        BasicText(
            buildAnnotatedString {
                append("Another way to start multi-select process:\nJust ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) { append("long-press") }
                append(" on any song.")
            },
            Modifier.padding(start = shot(62f), end = shot(62f), top = shot(48f), bottom = shot(24f)),
            style = TextStyle(color = Color(0xFFD0D0D0), fontSize = shotText(40f), lineHeight = shotText(58f)),
        )
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            BoxButton("GOT IT") {
                context.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean(SEEN, true).apply()
                onClose()
            }
        }
    }
}
