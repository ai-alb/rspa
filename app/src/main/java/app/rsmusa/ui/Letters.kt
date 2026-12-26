package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
private const val HANDLE_PIXELS = 44f

/** How much room the strip takes, in screenshot pixels; rows move left by this. */
const val STRIP_PIXELS = 56f

/** The scroll handle's room right of the strip, in screenshot pixels; there only while it is up. */
fun handleRoom(reveal: Reveal): Float = if (reveal.shown) HANDLE_PIXELS else 0f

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
 * in a box beside the strip that moves with the finger.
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
    // The strip stays; it sits at the edge until the scroll handle needs that room.
    val room = handleRoom(reveal)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = shot(room), bottom = bottom)
                .width(shot(STRIP_PIXELS))
                .fillMaxHeight()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        // A handle that is up stays up, so the strip does not move under the finger.
                        val wasShown = reveal.shown
                        if (wasShown) reveal.press()
                        try {
                            down.consume()
                            pick(down.position.y, size.height)
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                                pick(change.position.y, size.height)
                            }
                        } finally {
                            held = null
                            if (wasShown) reveal.lift()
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
                end = room + STRIP_PIXELS + 12f,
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
