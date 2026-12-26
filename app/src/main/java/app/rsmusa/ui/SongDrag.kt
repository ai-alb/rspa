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
import androidx.compose.runtime.rememberUpdatedState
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sign

/** The page's share of the finger's travel at the start of a pull; it gets less the further it goes. */
private const val FOLLOW = 0.5f
/** The page never gets past this, in reference pixels, however far the finger goes. */
private const val STRETCH = 450f
/** Let go with the page moved past this, in reference pixels, and the song changes. */
private const val CHANGE_AT = 200f
private const val BACK_MS = 150

/** The player follows a drag: down for the previous song, up for the next one. */
@Composable
fun SongDrag(
    enabled: Boolean,
    modifier: Modifier,
    onChange: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val far = with(density) { shot(CHANGE_AT).toPx() }
    val stretch = with(density) { shot(STRETCH).toPx() }
    var moved by remember { mutableFloatStateOf(0f) }
    // How far the finger has pulled; the page follows it like something on an elastic.
    val pulled = remember { floatArrayOf(0f) }
    val changing by rememberUpdatedState(onChange)
    val back = remember { arrayOfNulls<Job>(1) }

    fun settle() {
        back[0] = scope.launch {
            // Also with the phone's animations off: a jump back does not feel elastic.
            withContext(FullMotion) {
                animate(moved, 0f, animationSpec = tween(BACK_MS, easing = LinearOutSlowInEasing)) { value, _ -> moved = value }
            }
        }
    }

    val drag = if (!enabled) {
        Modifier
    } else {
        Modifier.pointerInput(far, stretch) {
            detectVerticalDragGestures(
                onDragStart = {
                    back[0]?.cancel()
                    // Caught on its way back: the pull that would hold the page where it is.
                    pulled[0] = sign(moved) * -ln(1f - (abs(moved) / stretch).coerceAtMost(0.99f)) * stretch / FOLLOW
                },
                onDragEnd = {
                    val change = abs(moved) > far
                    val forward = moved < 0
                    settle()
                    // The page is let back first, then the song changes. A new drag does not undo it.
                    if (change) {
                        scope.launch {
                            delay(BACK_MS.toLong())
                            if (Playback.step(forward)) {
                                changing()
                            } else {
                                Toast.makeText(context, "End of the current queue is reached", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                onDragCancel = { settle() },
            ) { change, amount ->
                change.consume()
                pulled[0] += amount
                moved = sign(pulled[0]) * stretch * (1f - exp(-FOLLOW * abs(pulled[0]) / stretch))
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
