package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.rsmusa.data.Art
import app.rsmusa.data.Song
import kotlinx.coroutines.withContext

private const val SHOWN_MS = 5000
private const val SLIDE_IN_MS = 200

private val CardFill = Color(0xFF282828)
private val CardEdge = Color(0xFF444444)
private val ButtonFill = Color(0xFF12301E)
private val PressedButtonFill = Color(0xFF366648)

/**
 * A floating card that names the song just taken away and offers to put it back. A line along its
 * foot runs out with the time left, then [onGone] runs. [what] tells one removal from the next.
 * With [art] false the cover is left out.
 */
@Composable
fun UndoBar(
    what: Any,
    song: Song,
    art: Boolean,
    onUndo: () -> Unit,
    onGone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gone by rememberUpdatedState(onGone)
    val entered = remember { Animatable(0f) }
    // Each new removal gets the whole time.
    val left = remember(what) { Animatable(1f) }
    // Both run at full length even with the phone's animations off: the line is the timer.
    LaunchedEffect(Unit) {
        withContext(FullMotion) { entered.animateTo(1f, tween(SLIDE_IN_MS)) }
    }
    LaunchedEffect(what) {
        withContext(FullMotion) { left.animateTo(0f, tween(SHOWN_MS, easing = LinearEasing)) }
        gone()
    }
    val shape = RoundedCornerShape(shot(24f))
    val lineThick = shot(6f)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = shot(32f), vertical = shot(24f))
            .graphicsLayer {
                alpha = entered.value
                translationY = (1f - entered.value) * size.height / 2
            }
            .shadow(shot(24f), shape)
            .clip(shape)
            .background(CardFill)
            .border(shot(3f), CardEdge, shape)
            .drawWithContent {
                drawContent()
                val thick = lineThick.toPx()
                drawRect(Green, Offset(0f, size.height - thick), Size(size.width * left.value, thick))
            }
            // A tap on the card must not reach the row under it.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = shot(30f), end = shot(30f), top = shot(24f), bottom = shot(28f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art) RemovedCover(song)
        Column(Modifier.weight(1f).padding(start = if (art) shot(28f) else 0.dp, end = shot(24f))) {
            Label("Removed from queue", size = shotText(30f), color = Grey)
            Label(song.shownTitle, size = shotText(40f), medium = true)
        }
        UndoButton(onUndo)
    }
}

@Composable
private fun RemovedCover(song: Song) {
    val context = LocalContext.current
    val side = shot(108f)
    val px = with(LocalDensity.current) { side.roundToPx() }
    val loaded by produceState<Pair<Bitmap?, Boolean>>(Art.cached(song) to Art.missing(song), song.id, song.modified) {
        val found = Art.thumbnail(context, song, px)
        value = found to (found == null)
    }
    val (cover, missing) = loaded
    Box(Modifier.size(side).clip(RoundedCornerShape(shot(12f))).background(Panel)) {
        if (cover != null) {
            Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (missing) {
            NoArt()
        }
    }
}

@Composable
private fun UndoButton(onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val shape = RoundedCornerShape(percent = 50)
    Box(
        Modifier
            .clip(shape)
            .background(if (pressed) PressedButtonFill else ButtonFill)
            .border(shot(3f), Green, shape)
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .padding(horizontal = shot(46f), vertical = shot(30f)),
    ) {
        Label("UNDO", size = shotText(36f), color = Green, medium = true, spacing = shotText(2f))
    }
}
