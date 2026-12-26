package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import app.rsmusa.play.Playback
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** How much of the finger's travel the page follows: the drag is meant to feel heavy. */
private const val FOLLOW = 0.4f
/** Let go with the page moved past this, in reference pixels, and the song changes. */
private const val CHANGE_AT = 200f
private const val BACK_MS = 150

/** The player follows a drag: down for the previous song, up for the next one. */
@Composable
fun SongDrag(enabled: Boolean, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val far = with(density) { shot(CHANGE_AT).toPx() }
    var moved by remember { mutableFloatStateOf(0f) }
    val back = remember { arrayOfNulls<Job>(1) }

    fun settle() {
        back[0] = scope.launch {
            animate(moved, 0f, animationSpec = tween(BACK_MS, easing = LinearOutSlowInEasing)) { value, _ -> moved = value }
        }
    }

    val drag = if (!enabled) {
        Modifier
    } else {
        Modifier.pointerInput(far) {
            detectVerticalDragGestures(
                onDragStart = { back[0]?.cancel() },
                onDragEnd = {
                    if (abs(moved) > far && !Playback.step(forward = moved < 0)) {
                        Toast.makeText(context, "End of the current queue is reached", Toast.LENGTH_SHORT).show()
                    }
                    settle()
                },
                onDragCancel = { settle() },
            ) { change, amount ->
                change.consume()
                moved += amount * FOLLOW
            }
        }
    }
    Box(modifier.then(drag).clipToBounds()) {
        if (moved != 0f) {
            // In the middle of the room the drag has opened.
            Box(
                Modifier
                    .align(if (moved > 0) Alignment.TopCenter else Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(with(density) { abs(moved).toDp() }),
                contentAlignment = Alignment.Center,
            ) {
                Label(
                    if (moved > 0) "Previous song" else "Next song",
                    size = shotText(34f),
                    // Turns white once letting go would change the song.
                    color = if (abs(moved) > far) Color.White else Color.White.copy(alpha = 0.4f),
                    bold = true,
                )
            }
        }
        Column(
            Modifier.fillMaxSize().offset { IntOffset(0, moved.roundToInt()) },
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}
