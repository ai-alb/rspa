package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import java.text.Normalizer

private const val LETTERS = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ"
private val SpotifyGreen = Color(0xFF1ED760)

/** How much room the strip takes, in screenshot pixels; rows move left by this. */
const val STRIP_PIXELS = 56f

/** Whether the list is longer than the screen. */
@Composable
fun rememberScrolls(listState: LazyListState): Boolean {
    val scrolls by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    return scrolls
}

/** The strip's letter for a name. Accents are dropped; anything outside A to Z is `#`. */
fun initial(name: String): Char {
    val first = name.firstOrNull() ?: return '#'
    val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).first().uppercaseChar()
    return if (plain in 'A'..'Z') plain else '#'
}

/**
 * Letters down the right side of a list that is sorted by [name]. Pressing or sliding over them
 * jumps to the first entry of the letter, or of the next letter that has one, and shows it large
 * in a box beside the strip that moves with the finger. The scroll handle is drawn over the strip:
 * a finger that comes down on it, while it is up, drags it instead.
 */
@Composable
fun LetterStrip(
    listState: LazyListState,
    count: Int,
    reveal: Reveal,
    descending: Boolean,
    name: (Int) -> String,
    bottom: Dp,
) {
    val letters = if (descending) LETTERS.reversed() else LETTERS
    // Made at the first touch: the first place of each letter.
    val firsts = remember(count, name) {
        lazy {
            val places = HashMap<Char, Int>()
            for (i in 0 until count) {
                val letter = initial(name(i))
                if (letter !in places) places[letter] = i
            }
            places
        }
    }
    var held by remember { mutableStateOf<Char?>(null) }
    // Where the finger is, and how tall the strip is, both in real pixels.
    var fingerY by remember { mutableFloatStateOf(0f) }
    var stripHeight by remember { mutableFloatStateOf(0f) }
    val pick by rememberUpdatedState { y: Float, height: Int ->
        fingerY = y
        stripHeight = height.toFloat()
        val slot = (y / height * letters.length).toInt().coerceIn(0, letters.lastIndex)
        held = letters[slot]
        val place = (slot..letters.lastIndex).firstNotNullOfOrNull { firsts.value[letters[it]] }
        listState.requestScrollToItem(place ?: (count - 1).coerceAtLeast(0))
    }

    DisposableEffect(reveal) {
        reveal.strip = true
        onDispose { reveal.strip = false }
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(bottom = bottom)
                .width(shot(STRIP_PIXELS))
                .fillMaxHeight()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val handle = reveal.handle
                        val onHandle = reveal.shown && handle != null &&
                            down.position.y - handle.top() in 0f..handle.size
                        if (handle != null && onHandle) {
                            reveal.held = true
                            reveal.press()
                            try {
                                val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                                    change.consume()
                                }
                                if (start != null) {
                                    handle.dragTo(start.position.y)
                                    verticalDrag(start.id) {
                                        handle.dragTo(it.position.y)
                                        it.consume()
                                    }
                                }
                            } finally {
                                reveal.held = false
                                reveal.lift()
                            }
                        } else {
                            try {
                                pick(down.position.y, size.height)
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                    pick(change.position.y, size.height)
                                }
                            } finally {
                                held = null
                            }
                        }
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for (letter in letters) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Label(letter.toString(), size = shotText(28f), color = if (letter == held) SpotifyGreen else Grey)
                }
            }
        }
        held?.let { letter ->
            LetterBox(
                letter,
                // Just left of the strip.
                end = STRIP_PIXELS + 12f,
                fingerY = { fingerY },
                height = { stripHeight },
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

/**
 * The held letter, large on green, [end] screenshot pixels in from the right edge. It is centred on
 * [fingerY] but kept inside [height]; both are in real pixels and read while placing only.
 */
@Composable
fun LetterBox(letter: Char, end: Float, fingerY: () -> Float, height: () -> Float, modifier: Modifier = Modifier) {
    val box = shot(280f)
    val boxPixels = with(LocalDensity.current) { box.toPx() }
    Box(
        modifier
            .offset {
                val lowest = (height() - boxPixels).coerceAtLeast(0f)
                IntOffset(0, (fingerY() - boxPixels / 2).coerceIn(0f, lowest).toInt())
            }
            .padding(end = shot(end))
            .size(box)
            .background(SpotifyGreen, RoundedCornerShape(shot(40f))),
        contentAlignment = Alignment.Center,
    ) {
        Label(letter.toString(), size = shotText(180f), color = Color.Black, bold = true)
    }
}
