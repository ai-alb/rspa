package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Playlist
import app.rsmusa.data.Playlists
import app.rsmusa.data.Song

/** More than this many addresses can be too much to hand to another app in one go. */
private const val SHARE_LIMIT = 500

/** The small menu of the queue's header. */
@Composable
fun QueueMore(songs: List<Song>, onExport: () -> Unit, onSelect: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    QueueDrop(540f, onClose) {
        val start = 54f
        MenuItem(Icons.Share, "Share songs", start) {
            onClose()
            share(context, songs)
        }
        MenuItem(Icons.Save, "Export as .M3U file", start) {
            onClose()
            onExport()
        }
        MenuItem(Icons.Check, "Select multiple", start) {
            onClose()
            onSelect()
        }
    }
}

/** The menu of the save button, for a queue that has a playlist of its name. */
@Composable
fun QueueSave(playlist: Playlist, songs: List<Song>, onClose: () -> Unit) {
    val context = LocalContext.current
    val library by Library.songs.collectAsStateWithLifecycle()
    QueueDrop(670f, onClose) {
        val start = 54f
        MenuItem(Icons.Save, "Save changes to playlist \"${playlist.name}\"", start) {
            onClose()
            val app = context.applicationContext
            val paths = songs.map { it.path }
            // A file that is not on the phone cannot be in the queue, so it is not "taken out".
            val onPhone = library?.byId.orEmpty().values.mapTo(HashSet()) { it.path }
            ToConfirm.ask("Replace the songs of playlist \"${playlist.name}\" with this queue?") {
                Playlists.order(playlist.id, paths, onPhone)
                Toast.makeText(app, "Done", Toast.LENGTH_SHORT).show()
            }
        }
        MenuItem(Icons.PlaylistAdd, "Add to playlists", start) {
            onClose()
            ToPlaylists.ask(songs.map { it.path })
        }
    }
}

/** A menu that hangs under the queue's header, at the right. */
@Composable
private fun QueueDrop(width: Float, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = shot(200f), end = shot(40f))
                    .width(shot(width))
                    .background(Sheet, RoundedCornerShape(shot(12f)))
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(vertical = shot(20f)),
                content = content,
            )
        }
    }
}

internal fun share(context: Context, songs: List<Song>) {
    if (songs.isEmpty()) return
    if (songs.size > SHARE_LIMIT) {
        Toast.makeText(context, "Too many songs to share at once ($SHARE_LIMIT at most)", Toast.LENGTH_SHORT).show()
        return
    }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType("audio/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(songs.map { it.uri }))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (e: ActivityNotFoundException) {
    } catch (e: RuntimeException) {
    }
}
