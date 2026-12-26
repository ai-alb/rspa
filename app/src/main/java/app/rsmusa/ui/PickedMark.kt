package app.rsmusa.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

private val Glow = Color(0x66FFFFFF)
private val MarkEdge = Color(0xFF202020)

/** The tick over a picked song's cover: white, with a dark edge and a soft glow, so it shows on any cover. */
@Composable
fun PickedMark(modifier: Modifier) {
    Canvas(modifier.semantics { contentDescription = "Selected" }) {
        // Measured on a cover 131 across.
        val unit = size.width / 131f
        val radius = 48f * unit
        drawCircle(Brush.radialGradient(listOf(Glow, Color.Transparent), center, radius), radius, center)
        val tick = Path().apply {
            moveTo(45f * unit, 62f * unit)
            lineTo(55f * unit, 53f * unit)
            lineTo(66f * unit, 64f * unit)
            lineTo(100f * unit, 30f * unit)
            lineTo(110f * unit, 39f * unit)
            lineTo(66f * unit, 83f * unit)
            close()
        }
        drawPath(tick, MarkEdge, style = Stroke(4f * unit))
        drawPath(tick, Color.White)
    }
}

/** The empty box every cover carries while songs are picked, over the dimmed picture. */
@Composable
fun PickBox(modifier: Modifier) {
    Canvas(modifier) {
        // Measured on a cover 131 across: black at 0.6, a box 66 wide.
        val unit = size.width / 131f
        drawRect(Color.Black, alpha = 0.6f)
        drawRect(
            Color.White,
            topLeft = Offset(32.5f * unit, 32.5f * unit),
            size = Size(66f * unit, 66f * unit),
            alpha = 0.4f,
            style = Stroke(3f * unit),
        )
    }
}
