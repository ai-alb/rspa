package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

// The player's background: the cover itself, heavily blurred and shaded, filling the screen.
// Blur and shade are fitted on screenshots of the screenshot app.

/** The strongest blur setting; the weaker ones are even parts of it. */
const val MAX_BLUR = 3

/**
 * The picture's side at each blur setting, weakest first. It is stretched to the screen: the
 * strong blur keeps a small one smooth, weaker ones need more pixels.
 */
private val SIDES = intArrayOf(384, 96, 48, 48)

/** The blur's standard deviation as a part of the cover's width. */
private const val BLUR = 0.16f

/** How bright the background is next to the cover it is made from. */
private const val SHADE = 0.6f

/** Brightness above which white text is hard to read. */
private const val MAX_LIGHT = 0.5f

/** The background while there is no cover. */
private val NoCover = listOf(0.6f, 0.45f, 0.5f, 0.8f).map { lerp(Color.DarkGray, Color.Black, it) }
private val NoCoverStops = floatArrayOf(0.08f, 0.36f, 0.64f, 0.92f)

/**
 * The shaded middle square of a cover, blurred by [level] of [MAX_BLUR], or null if its pixels
 * cannot be read.
 */
fun backdrop(cover: Bitmap, level: Int): ImageBitmap? {
    val size = SIDES[level.coerceIn(0, MAX_BLUR)]
    var small = if (cover.config == Bitmap.Config.HARDWARE) {
        cover.copy(Bitmap.Config.ARGB_8888, false) ?: return null
    } else {
        cover
    }
    val side = minOf(small.width, small.height)
    if (small.width != small.height) {
        small = Bitmap.createBitmap(small, (small.width - side) / 2, (small.height - side) / 2, side, side)
    }
    // Halving keeps every pixel in the average; one big step would skip most of them.
    while (small.width >= size * 2) {
        small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
    }
    small = Bitmap.createScaledBitmap(small, size, size, true)
    val pixels = IntArray(size * size)
    small.getPixels(pixels, 0, size, 0, 0, size, size)

    var channels = Array(3) { channel ->
        FloatArray(size * size) { (pixels[it] shr (16 - channel * 8) and 0xFF).toFloat() }
    }
    if (level > 0) {
        val sigma = BLUR * size * level / MAX_BLUR
        val radius = ceil(sigma * 2.5f).toInt()
        val weights = FloatArray(radius * 2 + 1) {
            val away = (it - radius) / sigma
            exp(-0.5f * away * away)
        }
        val total = weights.sum()
        // Along the rows, then along the columns. Edge pixels repeat past the edge.
        for (down in listOf(false, true)) {
            channels = Array(3) { channel ->
                val from = channels[channel]
                FloatArray(size * size) { at ->
                    val x = at % size
                    val y = at / size
                    var sum = 0f
                    for (i in weights.indices) {
                        val other = ((if (down) y else x) + i - radius).coerceIn(0, size - 1)
                        sum += weights[i] * from[if (down) other * size + x else y * size + other]
                    }
                    sum / total
                }
            }
        }
    }
    val out = IntArray(size * size) { at ->
        val red = channels[0][at] * SHADE
        val green = channels[1][at] * SHADE
        val blue = channels[2][at] * SHADE
        val light = (0.299f * red + 0.587f * green + 0.114f * blue) / 255f
        val dim = if (light > MAX_LIGHT) MAX_LIGHT / light else 1f
        android.graphics.Color.rgb((red * dim).roundToInt(), (green * dim).roundToInt(), (blue * dim).roundToInt())
    }
    return Bitmap.createBitmap(out, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Fills the area with [image], cut at the sides or ends like a picture that covers the screen. */
fun Modifier.backdrop(image: ImageBitmap?): Modifier = if (image == null) {
    background(Brush.verticalGradient(*Array(NoCoverStops.size) { NoCoverStops[it] to NoCover[it] }))
} else {
    drawBehind {
        val side = max(size.width, size.height).roundToInt()
        val at = IntOffset((size.width.roundToInt() - side) / 2, (size.height.roundToInt() - side) / 2)
        clipRect { drawImage(image, dstOffset = at, dstSize = IntSize(side, side)) }
    }
}
