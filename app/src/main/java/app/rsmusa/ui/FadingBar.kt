package app.rsmusa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

private const val OPEN_HOLD_MS = 1200L
private const val HOLD_MS = 500L
private const val FADE_MS = 250
private val BarGrey = Color(0xFF727272)

/**
 * A thin bar at the right edge that shows how far [scroll] has gone: there when the box opens and
 * while it scrolls, then fades. It cannot be dragged. Put it before `verticalScroll`, so that it
 * measures the visible part.
 */
@Composable
fun Modifier.fadingBar(scroll: ScrollState): Modifier {
    val alpha = remember { Animatable(1f) }
    val moved = remember { mutableStateOf(false) }
    val moving = scroll.isScrollInProgress
    LaunchedEffect(moving) {
        if (moving) {
            moved.value = true
            alpha.snapTo(1f)
        } else {
            delay(if (moved.value) HOLD_MS else OPEN_HOLD_MS)
            alpha.animateTo(0f, tween(FADE_MS))
        }
    }
    return drawWithContent {
        drawContent()
        val max = scroll.maxValue
        // Nothing to show when all fits, or before the first measure.
        if (max > 0 && max < Int.MAX_VALUE) {
            val length = size.height * size.height / (size.height + max)
            val top = (size.height - length) * scroll.value / max
            // 10 of the 940 screenshot pixels the box is wide.
            val thick = size.width * 10f / 940f
            drawRect(BarGrey, Offset(size.width - thick, top), Size(thick, length), alpha = alpha.value)
        }
    }
}
