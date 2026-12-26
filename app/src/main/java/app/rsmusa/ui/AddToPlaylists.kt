package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Playlist
import app.rsmusa.data.Playlists
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Songs waiting for the user to say which playlists they go to. */
object ToPlaylists {
    var paths by mutableStateOf<List<String>?>(null)
        private set

    fun ask(songs: List<String>) {
        if (songs.isNotEmpty()) paths = songs
    }

    fun done() {
        paths = null
    }
}

/** The box that "Add to playlists" opens, from wherever it was pressed. */
@Composable
fun AddToPlaylists() {
    val paths = ToPlaylists.paths ?: return
    val context = LocalContext.current
    val playlists by Playlists.all.collectAsStateWithLifecycle()
    var removing by remember(paths) { mutableStateOf(false) }
    var checked by remember(paths) { mutableStateOf(emptySet<Long>()) }
    var unwanted by remember(paths) { mutableStateOf(emptySet<Long>()) }
    // Names typed here. Such a playlist is made only when ADD is pressed; its id here is below zero.
    var made by remember(paths) { mutableStateOf(emptyList<String>()) }
    var naming by remember(paths) { mutableStateOf(false) }
    var blinked by remember(paths) { mutableStateOf(0) }
    fun finish() {
        Toast.makeText(context, "Done", Toast.LENGTH_SHORT).show()
        ToPlaylists.done()
    }
    if (naming) {
        // Back to the list, with the new one ticked.
        NameBox(onName = {
            made = made + it
            checked = checked + -made.size.toLong()
            naming = false
        }) { naming = false }
        return
    }
    // One song is named on top of the box.
    val heading = remember(paths) {
        paths.singleOrNull()
            ?.let { path -> Library.songs.value?.all?.firstOrNull { it.path == path }?.shownTitle }
            ?: "Add to playlists"
    }
    val wanted = remember(paths) { paths.toHashSet() }
    val shown = if (removing) {
        playlists.filter { list -> list.paths.any { it in wanted } }
    } else {
        playlists + made.mapIndexed { i, name -> Playlist(-(i + 1L), name, emptyList()) }
    }
    val ticked = if (removing) unwanted else checked
    Popup(ToPlaylists::done) {
        Label(
            heading,
            Modifier.padding(start = shot(52f), end = shot(52f), top = shot(48f), bottom = shot(44f)),
            size = shotText(34f),
            color = Color(0xFFD0D0D0),
            medium = true,
            lines = 3,
        )
        // With no playlist yet there is nothing to take from, so no tabs.
        if (playlists.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = shot(41f))) {
                Tab(Icons.PlaylistAdd, "Add to playlists", !removing, Modifier.weight(1f)) { removing = false }
                Tab(Icons.PlaylistRemove, "Remove from\nplaylists", removing, Modifier.weight(1f)) { removing = true }
            }
            Spacer(Modifier.height(shot(30f)))
        }
        Box(Modifier.padding(horizontal = shot(20f)).fillMaxWidth().height(shot(2f)).background(RowLine))
        Spacer(Modifier.height(shot(30f)))
        // A new name is last: bring it into view.
        val rows = rememberLazyListState()
        LaunchedEffect(Unit) { if (!removing && made.isNotEmpty()) rows.scrollToItem(shown.lastIndex) }
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), state = rows) {
            items(shown.size, key = { shown[it].id }) { index ->
                val list = shown[index]
                val on = list.id in ticked
                // The name just typed blinks, also with the phone's animations off.
                val shade = remember { Animatable(1f) }
                LaunchedEffect(Unit) {
                    if (list.id != -made.size.toLong() || blinked == made.size) return@LaunchedEffect
                    delay(BLINK_DELAY_MS)
                    withContext(FullMotion) {
                        repeat(BLINK_LEGS) { leg ->
                            shade.animateTo(if (leg % 2 == 0) BLINK_DIM else 1f, tween(BLINK_MS, easing = LinearEasing))
                        }
                    }
                    shade.snapTo(1f)
                    blinked = made.size
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(127f))
                        .graphicsLayer { alpha = shade.value }
                        .clickable {
                            val next = if (on) ticked - list.id else ticked + list.id
                            if (removing) unwanted = next else checked = next
                        }
                        .padding(horizontal = shot(48f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Tick(on, minus = removing)
                    Label(list.name, Modifier.padding(start = shot(38f)), size = shotText(38f), medium = true)
                }
            }
        }
        if (!removing) Outlined("New Playlist", plus = true) { naming = true }
        Row(Modifier.fillMaxWidth().padding(top = shot(30f), bottom = shot(10f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", ToPlaylists::done)
            if (removing) {
                BoxButton("REMOVE", unwanted.isNotEmpty()) {
                    for (id in unwanted) Playlists.take(id, wanted)
                    finish()
                }
            } else {
                BoxButton("ADD", checked.isNotEmpty()) {
                    val old = checked.filterTo(HashSet()) { it > 0 }
                    if (old.isNotEmpty()) Playlists.add(old, paths)
                    made.forEachIndexed { i, name ->
                        if (-(i + 1L) in checked) Playlists.create(name, paths)
                    }
                    finish()
                }
            }
        }
    }
}

/** One of the box's two halves: an icon over its words, framed green while chosen. */
@Composable
private fun Tab(icon: ImageVector, name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val frame = RoundedCornerShape(shot(14f))
    val color = if (on) Green else Grey
    Column(
        modifier
            .height(shot(175f))
            .background(if (on) Color(0xFF26332B) else Color.Transparent, frame)
            .border(shot(3f), if (on) Green else RowLine, frame)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(icon, null, Modifier.padding(top = shot(18f)).size(shot(60f)), colorFilter = ColorFilter.tint(color))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Label(name, size = shotText(33f), color = color, medium = true, spacing = shotText(2f), lines = 2, align = TextAlign.Center)
        }
    }
}

/** A square tick box; ticked it is green with a black + (to add) or - (to remove). */
@Composable
internal fun Tick(on: Boolean, minus: Boolean) {
    val box = RoundedCornerShape(shot(6f))
    val look = if (on) Modifier.background(Green, box) else Modifier.border(shot(5f), Grey, box)
    Box(Modifier.size(shot(48f)).then(look), contentAlignment = Alignment.Center) {
        if (on) {
            Box(Modifier.width(shot(28f)).height(shot(6f)).background(Color.Black))
            if (!minus) Box(Modifier.width(shot(6f)).height(shot(28f)).background(Color.Black))
        }
    }
}
