package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.YearFill

/** How far the year read is, over the lower part of the screen. It takes no touches. */
@Composable
fun YearLine(modifier: Modifier = Modifier) {
    val status by YearFill.status.collectAsStateWithLifecycle()
    val words = status ?: return
    Box(
        modifier
            .navigationBarsPadding()
            .padding(bottom = shot(300f))
            .background(Color(0xE6303030), RoundedCornerShape(shot(20f)))
            .padding(horizontal = shot(30f), vertical = shot(18f)),
    ) {
        Label(words, size = shotText(34f))
    }
}
