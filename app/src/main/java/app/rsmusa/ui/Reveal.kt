package app.rsmusa.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val HIDE_AFTER_MS = 1500L

/** How near the right edge a finger must move to bring the controls up, in screenshot pixels. */
private const val EDGE_PIXELS = 150f

/** How long a lifted finger's fling has to start before the list counts as still. */
private const val FLING_START_MS = 100L

/** What a letter strip needs to know of the handle drawn over it; [top] and [size] in real pixels. */
class Handle(val top: () -> Float, val size: Float, val dragTo: (Float) -> Unit)

/** Whether the scroll handle of one list is up. It starts hidden. */
class Reveal {
    var shown by mutableStateOf(false)
        private set
    private var busy by mutableStateOf(false)
    private var lifts by mutableIntStateOf(0)

    /** The list has a letter strip, which then takes the touches for the handle too. */
    var strip by mutableStateOf(false)

    /** The handle is being held. */
    var held by mutableStateOf(false)

    var handle: Handle? = null

    /** A finger is on the edge: show, and stay while it is down. */
    fun press() {
        busy = true
        shown = true
    }

    /** The finger left: start the wait again. */
    fun lift() {
        busy = false
        lifts++
    }

    @Composable
    fun HideWhenIdle() {
        LaunchedEffect(busy, lifts) {
            if (shown && !busy) {
                delay(HIDE_AFTER_MS)
                shown = false
            }
        }
    }

    /** Fades between hidden and shown; read it while drawing only. */
    @Composable
    fun alpha(): State<Float> = animateFloatAsState(if (shown) 1f else 0f, tween(150), label = "reveal")
}

@Composable
fun rememberReveal(): Reveal {
    val reveal = remember { Reveal() }
    reveal.HideWhenIdle()
    return reveal
}

/**
 * Keeps the controls up while the list moves under a finger or flings on after it. A jump made by
 * the app itself, as when a list opens at the current song, does not count. [held] says whether the
 * handle itself is being held, which then decides when the wait starts.
 */
@Composable
fun Reveal.ShowWhileScrolling(listState: LazyListState, held: () -> Boolean) {
    val dragged = listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(this, listState) {
        var byFinger = false
        try {
            snapshotFlow { dragged.value to listState.isScrollInProgress }.collectLatest { (drag, scrolling) ->
                val movable = listState.canScrollForward || listState.canScrollBackward
                if (drag && movable) byFinger = true
                if (!byFinger) return@collectLatest
                if (drag || scrolling) {
                    press()
                } else {
                    delay(FLING_START_MS)
                    byFinger = false
                    if (!held()) lift()
                }
            }
        } finally {
            if (byFinger && !held()) lift()
        }
    }
}

/**
 * Brings the controls up when a finger moves up or down near the right edge. It only watches: the
 * list underneath still scrolls, rows still take taps and sideways swipes still change page.
 */
fun Modifier.revealAtEdge(reveal: Reveal): Modifier = pointerInput(reveal) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // The list is as wide as the screen the pixels were measured on.
        val edge = size.width * EDGE_PIXELS / 1080f
        if (down.position.x < size.width - edge) return@awaitEachGesture
        if (reveal.strip) {
            val pixel = size.width / 1080f
            if (down.position.x >= size.width - STRIP_PIXELS * pixel) return@awaitEachGesture
        }
        var moving = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!moving) {
                    val by = change.position - down.position
                    if (abs(by.y) > viewConfiguration.touchSlop && abs(by.y) > abs(by.x)) {
                        moving = true
                        reveal.press()
                    }
                }
            }
        } finally {
            if (moving) reveal.lift()
        }
    }
}
