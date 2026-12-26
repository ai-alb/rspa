package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

/**
 * A first Back that would leave the app only asks for a second one. While the bar shows, this
 * handler is off, so the second Back does what Back always did. [leaving] is true while the next
 * Back would leave.
 */
@Composable
fun BackToExit(leaving: Boolean): Boolean {
    var asked by remember { mutableStateOf(false) }
    BackHandler(enabled = leaving && !asked) { asked = true }
    LaunchedEffect(asked, leaving) {
        if (!leaving) {
            asked = false
        } else if (asked) {
            delay(ASK_MILLIS)
            asked = false
        }
    }
    return asked && leaving
}

/** The dark bar under the status bar that asks for the second Back. */
@Composable
fun BackToExitBar() {
    Box(Modifier.fillMaxWidth().safeDrawingPadding().padding(start = shot(18f), end = shot(18f), top = shot(14f))) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(shot(125f))
                .background(Color(0xFF222222), RoundedCornerShape(shot(6f)))
                .padding(horizontal = shot(42f)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Label("Press BACK button again to exit", size = shotText(36f))
        }
    }
}

private const val ASK_MILLIS = 2000L
