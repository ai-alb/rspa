package app.rsmusa.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.abs

val Green = Color(0xFF65FFA0)
val Grey = Color(0xFFB8B8B8)
val Panel = Color(0xFF222222)

/** The length of [pixels] in the 1080 px wide reference screenshots, scaled to this screen. */
@Composable
fun shot(pixels: Float): Dp {
    val window = LocalWindowInfo.current.containerSize
    val width = minOf(window.width, window.height)
    return with(LocalDensity.current) { (pixels * width / 1080f).toDp() }
}

/** A text size of [pixels] in the reference screenshots; the phone's font size setting does not change it. */
@Composable
fun shotText(pixels: Float): TextUnit {
    val length = shot(pixels)
    return with(LocalDensity.current) { length.toSp() }
}

fun later(context: Context) {
    Toast.makeText(context, "Later", Toast.LENGTH_SHORT).show()
}

fun time(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    val h = s / 3600
    val m = s / 60 % 60
    val sec = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$sec" else "$m:$sec"
}

@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    color: Color = Color.White,
    bold: Boolean = false,
    medium: Boolean = false,
    spacing: TextUnit = TextUnit.Unspecified,
    lines: Int = 1,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    decoration: TextDecoration? = null,
    align: TextAlign? = null,
) {
    BasicText(
        text,
        modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            lineHeight = lineHeight,
            fontWeight = when {
                bold -> FontWeight.Bold
                medium -> FontWeight.Medium
                else -> FontWeight.Normal
            },
            letterSpacing = spacing,
            textDecoration = decoration,
            textAlign = align ?: TextAlign.Unspecified,
        ),
        maxLines = lines,
        overflow = overflow,
    )
}

@Composable
fun IconButton(
    icon: ImageVector,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = Grey,
    onClick: () -> Unit,
) {
    TipBox(name, onClick, modifier.size(maxOf(size + 16.dp, 44.dp))) {
        Image(icon, name, Modifier.size(size), colorFilter = ColorFilter.tint(tint))
    }
}

/** How far from the middle of the thumb a finger still counts as on it. */
private val THUMB_REACH = 24.dp

private val BubbleText = Color(0xFF212121)

/** A thin bar with a round handle. [onChange] follows the finger, [onDone] gets the last value. */
@Composable
fun Bar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp,
    thickness: Dp = 3.dp,
    radius: Dp = 8.dp,
    track: Color = Color(0x55FFFFFF),
    onChange: (Float) -> Unit = {},
    /** Takes the thumb the moment a finger lands, not only on a tap or a sideways drag. */
    grab: Boolean = false,
    /** Above zero, the thumb rests only on these even steps. */
    steps: Int = 0,
    /** Only a finger that lands on the thumb moves it; the rest of the bar does nothing. */
    thumbOnly: Boolean = false,
    /** A small mark on every step. */
    dots: Boolean = false,
    /** The thumb while held, and the pale ring around it. */
    heldRadius: Dp = radius,
    halo: Dp = 0.dp,
    onHeld: (Boolean) -> Unit = {},
    /** Words for a bubble over the thumb while it is held, from where the thumb is. */
    bubble: ((Float) -> String)? = null,
    onDone: (Float) -> Unit,
) {
    var dragged by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val held by rememberUpdatedState(onHeld)
    val current by rememberUpdatedState(fraction)
    val measurer = rememberTextMeasurer()
    val words = TextStyle(color = BubbleText, fontSize = shotText(36f))
    val side = shot(56f)
    val above = shot(20f)
    val pointer = shot(22f)
    val gap = shot(45f)
    val corner = shot(8f)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(grab, thumbOnly) {
                if (thumbOnly) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val start = current.coerceIn(0f, 1f)
                        // Off the thumb the touch is taken all the same, so a slip does not turn the page.
                        if (abs(down.position.x - size.width * start) > THUMB_REACH.toPx()) {
                            drag(down.id) { it.consume() }
                            return@awaitEachGesture
                        }
                        finger = start
                        dragged = true
                        held(true)
                        try {
                            var moved = false
                            val lifted = drag(down.id) {
                                it.consume()
                                moved = true
                                finger = (it.position.x / size.width).coerceIn(0f, 1f)
                                change(finger)
                            }
                            // A touch that never moved leaves the song where it is.
                            if (moved && lifted) done(finger)
                        } finally {
                            dragged = false
                            held(false)
                        }
                    }
                } else if (grab) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        finger = (down.position.x / size.width).coerceIn(0f, 1f)
                        dragged = true
                        held(true)
                        change(finger)
                        try {
                            drag(down.id) {
                                it.consume()
                                finger = (it.position.x / size.width).coerceIn(0f, 1f)
                                change(finger)
                            }
                            done(finger)
                        } finally {
                            dragged = false
                            held(false)
                        }
                    }
                } else {
                    detectTapGestures { done((it.x / size.width).coerceIn(0f, 1f)) }
                }
            }
            .pointerInput(grab, thumbOnly) {
                if (grab || thumbOnly) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        finger = (it.x / size.width).coerceIn(0f, 1f)
                        dragged = true
                        change(finger)
                    },
                    onDragEnd = {
                        dragged = false
                        done(finger)
                    },
                    onDragCancel = { dragged = false },
                ) { event, _ ->
                    finger = (event.position.x / size.width).coerceIn(0f, 1f)
                    change(finger)
                }
            },
    ) {
        var at = (if (dragged) finger else fraction).coerceIn(0f, 1f)
        if (steps > 0) at = (at * steps + 0.5f).toInt() / steps.toFloat()
        val x = this.size.width * at
        val y = this.size.height / 2
        drawLine(track, Offset(0f, y), Offset(this.size.width, y), thickness.toPx(), StrokeCap.Round)
        drawLine(color, Offset(0f, y), Offset(x, y), thickness.toPx(), StrokeCap.Round)
        if (dots && steps > 0) {
            for (i in 0..steps) {
                val mark = Offset(this.size.width * i / steps, y)
                drawCircle(if (mark.x <= x) color else Color.Gray, thickness.toPx(), mark)
            }
        }
        if (dragged && halo > 0.dp) drawCircle(Color.White, halo.toPx(), Offset(x, y), alpha = 0.16f)
        drawCircle(color, (if (dragged) heldRadius else radius).toPx(), Offset(x, y))
        if (dragged && bubble != null) {
            // Drawn past the top of the bar, over what stands above it.
            val text = measurer.measure(bubble(at), words)
            val wide = text.size.width + side.toPx() * 2
            val high = text.size.height + above.toPx() * 2
            val tip = y - gap.toPx()
            val bottom = tip - pointer.toPx()
            val left = x - wide / 2
            drawRoundRect(Color.White, Offset(left, bottom - high), Size(wide, high), CornerRadius(corner.toPx()))
            val arrow = Path().apply {
                moveTo(x - pointer.toPx(), bottom)
                lineTo(x + pointer.toPx(), bottom)
                lineTo(x, tip)
                close()
            }
            drawPath(arrow, Color.White)
            drawText(text, topLeft = Offset(left + side.toPx(), bottom - high + above.toPx()))
        }
    }
}

/** Keeps a sideways drag on a panel or its backdrop from turning the page underneath. */
fun Modifier.noSwipe(): Modifier = pointerInput(Unit) {
    detectHorizontalDragGestures { change, _ -> change.consume() }
}

/** Stands in the cover's place when a song has none. */
@Composable
fun NoArt() {
    Image(Icons.Note, "No album art", Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(Grey))
}
