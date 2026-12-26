package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import app.rsmusa.data.Art
import app.rsmusa.data.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val FoundLine = Color(0xFF3A3A3A)

/** From the box closing to the first fade, as recorded. */
private const val POINT_DELAY_MS = 300L

/** The row a search pick points at. It is brought into view and fades. */
class Pointer {
    var key by mutableStateOf<Any?>(null)
        private set
    var times by mutableIntStateOf(0)
        private set
    val shade = Animatable(1f)

    fun point(row: Any) {
        key = row
        times++
    }

    fun done() {
        key = null
    }

    /** For the row [row]; read in the layer block, so no recomposition per frame. */
    fun fade(row: Any): Modifier = if (row == key) Modifier.graphicsLayer { alpha = shade.value } else Modifier
}

/** A [Pointer] for the list of [state]; [indexOf] says which item holds a row, or -1. */
@Composable
fun rememberPointer(state: LazyListState, onJump: () -> Unit = {}, indexOf: (Any) -> Int): Pointer {
    val pointer = remember { Pointer() }
    val find by rememberUpdatedState(indexOf)
    val jumped by rememberUpdatedState(onJump)
    LaunchedEffect(pointer.times, state) {
        val row = pointer.key ?: return@LaunchedEffect
        val index = find(row)
        if (index >= 0) {
            val layout = state.layoutInfo
            val inView = layout.visibleItemsInfo.any {
                it.index == index && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
            }
            if (!inView) {
                state.scrollToItem((index - 2).coerceAtLeast(0))
                if (index > 2) jumped()
            }
            pointer.shade.snapTo(1f)
            delay(POINT_DELAY_MS)
            withContext(FullMotion) {
                repeat(BLINK_LEGS) { leg ->
                    pointer.shade.animateTo(if (leg % 2 == 0) BLINK_DIM else 1f, tween(BLINK_MS, easing = LinearEasing))
                }
            }
            pointer.shade.snapTo(1f)
        }
        pointer.done()
    }
    return pointer
}

/** One match in the search box: a square picture if [art] is given, up to three lines. */
@Composable
fun FoundRow(
    title: String,
    second: String? = null,
    third: String? = null,
    end: String? = null,
    art: (@Composable BoxScope.() -> Unit)? = null,
) {
    val inset = shot(41f)
    val thick = shot(2f)
    val small = shotText(29f)
    val smallLine = shotText(40f)
    Row(
        Modifier
            .fillMaxWidth()
            .height(shot(182f))
            .drawBehind {
                val y = size.height - thick.toPx() / 2
                drawLine(FoundLine, Offset(inset.toPx(), y), Offset(size.width - inset.toPx(), y), thick.toPx())
            }
            .padding(start = shot(66f), end = inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art != null) {
            Box(
                Modifier.size(shot(127f)).clip(RoundedCornerShape(shot(14f))),
                contentAlignment = Alignment.Center,
                content = art,
            )
        }
        Column(Modifier.weight(1f).padding(start = if (art != null) shot(27f) else shot(0f))) {
            Label(title, size = shotText(36f), lineHeight = shotText(44f))
            if (second != null) Label(second, size = small, lineHeight = smallLine)
            if (third != null || end != null) {
                Row {
                    Label(third.orEmpty(), Modifier.weight(1f), size = small, lineHeight = smallLine)
                    if (end != null) Label(end, Modifier.padding(start = shot(20f)), size = small, lineHeight = smallLine)
                }
            }
        }
    }
}

/** A song in the search box. */
@Composable
fun FoundSong(song: Song) {
    val context = LocalContext.current
    // The size of the list rows, so that both share one cached picture.
    val coverSize = shot(131f)
    val px = with(LocalDensity.current) { coverSize.roundToPx() }
    val art by produceState<Pair<Bitmap?, Boolean>>(Art.cached(song) to Art.missing(song), song.id, song.modified) {
        val found = Art.thumbnail(context, song, px)
        value = found to (found == null)
    }
    val (cover, missing) = art
    FoundRow(song.shownTitle, song.artist, song.album, time(song.durationMs)) {
        Box(Modifier.fillMaxSize().background(Panel)) {
            if (cover != null) {
                Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (missing) {
                NoArt()
            }
        }
    }
}
