package app.rsmusa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val FADE_MS = 200

/** Makes the page jumped to come in from black. Runs with the phone's animations off too. */
fun CoroutineScope.fadeIn(cover: Animatable<Float, AnimationVector1D>) {
    launch(FullMotion) {
        cover.snapTo(1f)
        cover.animateTo(0f, tween(FADE_MS))
    }
}

/** The black over a page coming in. The bottom bar stays clear of it, and touches pass through. */
@Composable
fun PageFade(cover: Animatable<Float, AnimationVector1D>) {
    if (cover.value > 0f) {
        Box(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(bottom = shot(142f) + 2.dp)
                .graphicsLayer { alpha = cover.value }
                .background(Color.Black),
        )
    }
}
