package app.rsmusa.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import app.rsmusa.data.Song

private val CurrentEdge = Color(0xFF2F7A50)

@Composable
internal fun QueueRow(
    song: Song,
    current: Boolean,
    onMenu: () -> Unit,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    picking: Boolean = false,
    art: Boolean = true,
) {
    val inset = shot(12f)
    val corner = shot(20f)
    val line = shot(3f)
    val barLeft = shot(53.5f)
    val barSize = shot(42f)
    val barThick = shot(5f)
    val barGap = shot(11f)
    val marks = modifier.drawWithContent {
        // Over the row's own fill.
        drawContent()
        if (current) {
            drawRoundRect(
                CurrentEdge,
                topLeft = Offset(inset.toPx(), 0f),
                size = Size(size.width - inset.toPx() - shotEnd(size.width), size.height),
                cornerRadius = CornerRadius(corner.toPx()),
                style = Stroke(line.toPx()),
            )
        }
        // The drag handle: two bars.
        for (side in intArrayOf(-1, 1)) {
            drawRect(
                if (current) Green else Color.White,
                topLeft = Offset(barLeft.toPx(), size.height / 2 + side * barGap.toPx() / 2 - barThick.toPx() / 2),
                size = Size(barSize.toPx(), barThick.toPx()),
            )
        }
    }
    SongRow(
        song,
        marks,
        selected = selected,
        picking = picking,
        boxed = true,
        art = art,
        tint = if (current) Green else null,
        start = 138f,
        end = 53f,
        onMenu = onMenu,
        onLongClick = onLongClick,
        onClick = onClick,
    )
}

/** The room the box leaves at the right, for the scroll handle: 43 of 1080. */
private fun shotEnd(width: Float): Float = width * 43f / 1080f
