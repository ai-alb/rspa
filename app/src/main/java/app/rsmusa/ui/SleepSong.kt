package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.play.Playback

/** The queue's songs from the playing one on: playing stops after the one tapped. */
@Composable
fun ColumnScope.SleepSongs(onClose: () -> Unit) {
    val context = LocalContext.current
    val state by Playback.state.collectAsStateWithLifecycle()
    val library by Library.songs.collectAsStateWithLifecycle()
    val songs = remember(library, state.queueVersion, state.place) {
        val ids = Playback.queued()
        val byId = library?.byId.orEmpty()
        (state.place until ids.size).mapNotNull { byId[ids[it]] }
    }
    Label("Stop after which song?", Modifier.padding(shot(40f)), size = shotText(40f), color = Grey)
    if (songs.isEmpty()) {
        Label("Queue is empty", Modifier.padding(shot(40f)), size = shotText(40f))
    }
    LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
        items(songs) { song ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        // A second ask takes the mark back, so ask again if this song had it already.
                        if (!Playback.toggleStopAfter(song.id)) Playback.toggleStopAfter(song.id)
                        Toast.makeText(context, "rsmusa will stop after: ${song.shownTitle}", Toast.LENGTH_SHORT).show()
                        onClose()
                    }
                    .padding(horizontal = shot(60f), vertical = shot(24f)),
            ) {
                Label(song.shownTitle, size = shotText(40f))
                Label(song.artist, size = shotText(32f), color = Grey)
            }
        }
    }
}
