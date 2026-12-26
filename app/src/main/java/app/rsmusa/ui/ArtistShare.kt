package app.rsmusa.ui

import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.Song
import java.util.Locale

private val DimBar = Color(0xFF1F5A3C)

/** One artist's part of all plays: [share] of them, the artists above holding [before]. */
private class Part(val name: String, val share: Float, val before: Float)

/** The artists of [songs] by how often they were played, most first. [plays] is by file path. */
private fun parts(songs: List<Song>, plays: Map<String, Int>): List<Part> {
    val counts = HashMap<String, Int>()
    for (song in songs) {
        val name = song.artist.ifBlank { "<unknown>" }
        counts[name] = (counts[name] ?: 0) + (plays[song.path] ?: 0)
    }
    val total = counts.values.sum()
    if (total == 0) return emptyList()
    var before = 0
    return counts.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { (name, count) ->
            Part(name, count.toFloat() / total, before.toFloat() / total).also { before += count }
        }
}

private fun percent(share: Float) = String.format(Locale.ROOT, "%.1f", share * 100).removeSuffix(".0") + "%"

/** The box behind the `Artists` button of Most played, for the time range called [range]. */
@Composable
fun ArtistShare(range: String, songs: List<Song>, plays: Map<String, Int>, onClose: () -> Unit) {
    val context = LocalContext.current
    val parts = remember(songs, plays) { parts(songs, plays) }
    BackHandler(onBack = onClose)
    // Where the box is on the screen, for its picture.
    val area = remember { Rect() }
    Box(
        Modifier.fillMaxSize().noSwipe().background(Color.Black.copy(alpha = 0.6f))
            .pointerInput(Unit) { detectTapGestures { onClose() } }
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = shot(70f), vertical = shot(40f))
                .fillMaxWidth()
                .onGloballyPositioned {
                    val at = it.boundsInWindow()
                    area.set(at.left.toInt(), at.top.toInt(), at.right.toInt(), at.bottom.toInt())
                }
                .background(Sheet, RoundedCornerShape(shot(20f)))
                .pointerInput(Unit) { detectTapGestures {} },
        ) {
            Row(Modifier.fillMaxWidth().height(shot(181f)), verticalAlignment = Alignment.CenterVertically) {
                Image(Icons.Flame, null, Modifier.padding(start = shot(68f), end = shot(49f)).size(shot(62f)))
                Label("Most played \u2022 Artists \u2022 $range", Modifier.weight(1f), size = shotText(43f))
            }
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                items(parts.size, key = { parts[it].name }) { index ->
                    PartRow(index + 1, parts[index])
                }
            }
            Row(Modifier.fillMaxWidth().height(shot(122f)), verticalAlignment = Alignment.CenterVertically) {
                FootButton("SAVE / SHARE") { shareShot(context, area) }
                Spacer(Modifier.weight(1f))
                FootButton("CLOSE", onClose)
            }
        }
    }
}

@Composable
private fun PartRow(rank: Int, part: Part) {
    Row(Modifier.fillMaxWidth().height(shot(131f)), verticalAlignment = Alignment.CenterVertically) {
        Label("$rank", Modifier.width(shot(162f)).padding(start = shot(72f)), size = shotText(32f), color = Grey)
        Column(Modifier.width(shot(576f))) {
            Label(part.name, size = shotText(38f), bold = true)
            Canvas(Modifier.padding(top = shot(18f)).fillMaxWidth().height(shot(5f))) {
                drawRect(DimBar)
                drawRect(
                    Green,
                    topLeft = Offset(size.width * part.before, 0f),
                    size = Size(size.width * part.share, size.height),
                )
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Label(percent(part.share), size = shotText(34f))
        }
    }
}

@Composable
private fun FootButton(name: String, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).padding(horizontal = shot(65f), vertical = shot(36f))) {
        Label(name, size = shotText(36f), color = Green, bold = true)
    }
}
