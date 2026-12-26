package app.rsmusa.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import app.rsmusa.play.Behaviour

internal const val POSITIONS_TITLE = "Remember last positions of all tracks"
internal const val POSITIONS_ABOUT =
    "Useful for remembering last position in large tracks such as big songs, podcast, audiobooks etc."

/** The switch for starting a song where it was left. */
@Composable
fun PositionsBox(onClose: () -> Unit) {
    Popup(onClose) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(
                    Behaviour.rememberPositions,
                    role = Role.Switch,
                    onValueChange = Behaviour::useRememberPositions,
                )
                .padding(horizontal = shot(63f), vertical = shot(50f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(
                POSITIONS_TITLE,
                Modifier.weight(1f).padding(end = shot(40f)),
                size = shotText(40f),
                bold = true,
                lines = 4,
            )
            Switch(Behaviour.rememberPositions)
        }
        Label(
            POSITIONS_ABOUT,
            Modifier.padding(start = shot(63f), end = shot(63f), bottom = shot(50f)),
            size = shotText(34f),
            color = Grey,
            lines = 6,
        )
    }
}
