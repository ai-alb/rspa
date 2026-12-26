package app.rsmusa.ui

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Playlists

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
    var checked by remember(paths) { mutableStateOf(emptySet<Long>()) }
    var naming by remember(paths) { mutableStateOf(false) }
    fun finish() {
        Toast.makeText(context, "Done", Toast.LENGTH_SHORT).show()
        ToPlaylists.done()
    }
    if (naming) {
        // Back to the list, with the new one ticked.
        NameBox(onName = {
            Playlists.create(it) { id -> checked = checked + id }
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
    Popup(ToPlaylists::done) {
        Label(
            heading,
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(48f),
            bold = true,
        )
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            items(playlists.size, key = { playlists[it].id }) { index ->
                val playlist = playlists[index]
                val on = playlist.id in checked
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(130f))
                        .clickable { checked = if (on) checked - playlist.id else checked + playlist.id }
                        .padding(horizontal = shot(63f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val box = RoundedCornerShape(shot(6f))
                    val look = if (on) Modifier.background(Green, box) else Modifier.border(shot(5f), Grey, box)
                    Box(Modifier.size(shot(48f)).then(look), contentAlignment = Alignment.Center) {
                        if (on) {
                            Image(Icons.Check, "Checked", Modifier.size(shot(44f)), colorFilter = ColorFilter.tint(Color.Black))
                        }
                    }
                    Label(playlist.name, Modifier.padding(start = shot(40f)), size = shotText(42f))
                }
            }
        }
        BoxButton("+  New Playlist") { naming = true }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", ToPlaylists::done)
            BoxButton("ADD", checked.isNotEmpty()) {
                Playlists.add(checked, paths)
                finish()
            }
        }
    }
}
