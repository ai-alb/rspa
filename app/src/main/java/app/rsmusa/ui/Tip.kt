package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import kotlinx.coroutines.delay

private const val TIP_MS = 1500L

/** Below a button in the top half of the window, above one in the bottom half, never off the sides. */
private object ByButton : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val middle = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        val x = middle.coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val y = if (anchorBounds.top < windowSize.height / 2) {
            anchorBounds.bottom
        } else {
            anchorBounds.top - popupContentSize.height
        }
        return IntOffset(x, y)
    }
}

/** A button that shows its [name] in a small box for a moment when it is long pressed. */
@Composable
fun TipBox(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    // Given by a button that draws its own pressed look from it.
    interaction: MutableInteractionSource? = null,
    // Takes the place of showing the name on a long press.
    onHold: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    val long = onHold ?: { shown = true }
    val press = if (interaction == null) {
        Modifier.combinedClickable(onLongClickLabel = name, onLongClick = long, onClick = onClick)
    } else {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = null,
            onLongClickLabel = name,
            onLongClick = long,
            onClick = onClick,
        )
    }
    Box(
        modifier.then(press),
        contentAlignment = alignment,
    ) {
        content()
        if (shown) {
            LaunchedEffect(name) {
                delay(TIP_MS)
                shown = false
            }
            Popup(popupPositionProvider = ByButton) {
                Label(
                    name,
                    Modifier
                        .background(Color(0xFFF2F8F0), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    size = 13.sp,
                    color = Color(0xFF212121),
                )
            }
        }
    }
}
