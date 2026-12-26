package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

private const val SHOWN_MS = 5000L

/** Says what was just done and offers to take it back, then goes by itself. */
@Composable
fun UndoBar(what: Any, words: String, onUndo: () -> Unit, onGone: () -> Unit, modifier: Modifier = Modifier) {
    // Each new thing done gets the whole time.
    LaunchedEffect(what) {
        delay(SHOWN_MS)
        onGone()
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(shot(24f))
            .background(Color(0xFF303030), RoundedCornerShape(shot(16f))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(words, Modifier.weight(1f).padding(start = shot(36f)), size = shotText(36f))
        BoxButton("UNDO", onUndo)
    }
}
