package app.rsmusa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * A row that a drag to the right carries with it: let go past a third of its width and [onRemove]
 * runs, short of that it springs back. A drag to the left or up and down is left to the pages and
 * the list.
 */
@Composable
fun swipeRemove(enabled: Boolean, onRemove: () -> Unit): Modifier {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val on by rememberUpdatedState(enabled)
    val remove by rememberUpdatedState(onRemove)
    // The finger is read outside the moving layer, or the movement would feed back into it.
    return Modifier
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!on) return@awaitEachGesture
                var dragging = false
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        // The handle or the list has this finger.
                        if (change.isConsumed) break
                        val x = change.position.x - down.position.x
                        val y = change.position.y - down.position.y
                        if (!dragging) {
                            if (!change.pressed) break
                            val slop = viewConfiguration.touchSlop
                            if (x > slop && x > abs(y)) {
                                dragging = true
                            } else if (x < -slop || abs(y) > slop) {
                                break
                            } else {
                                continue
                            }
                        }
                        change.consume()
                        if (!change.pressed) {
                            if (x > size.width / 3f) {
                                remove()
                                dragging = false
                                scope.launch { offset.snapTo(0f) }
                            }
                            break
                        }
                        scope.launch { offset.snapTo(x.coerceAtLeast(0f)) }
                    }
                } finally {
                    if (dragging) scope.launch { offset.animateTo(0f) }
                }
            }
        }
        .graphicsLayer { translationX = offset.value }
}
