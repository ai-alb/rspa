package app.rsmusa.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

/**
 * A head that scrolls away before its list moves and comes back once the list is at its top again.
 * The last [keep] pixels of it stay: the small bar is drawn there.
 */
@Stable
class HeadScroll : NestedScrollConnection {
    /** Height of the part that always stays. */
    var keep = 0

    /** How much can scroll away; known once the head is measured. */
    var most = 0

    /** How much has scrolled away. */
    var gone by mutableFloatStateOf(0f)
        private set

    /** All that can go has gone, so the small bar shows. */
    val small by derivedStateOf { gone > 0f && gone >= most - 1f }

    /** Puts away all of the head that can go, as when the list opens further down. */
    fun fold() {
        gone = most.toFloat()
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) move(available.y) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f) move(available.y) else Offset.Zero

    private fun move(by: Float): Offset {
        val before = gone
        gone = (before - by).coerceIn(0f, most.toFloat())
        return Offset(0f, before - gone)
    }
}

/** Slides the head up by what [head] says has gone, giving that room to what is below. */
fun Modifier.scrollsAway(head: HeadScroll): Modifier = clipToBounds().layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    head.most = (placed.height - head.keep).coerceAtLeast(0)
    val gone = head.gone.roundToInt().coerceIn(0, head.most)
    layout(placed.width, placed.height - gone) { placed.place(0, -gone) }
}
