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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Song

/** More than this many addresses can be too much to hand to another app in one go. */
private const val SHARE_LIMIT = 500

/** The small menu of the queue's header. */
@Composable
fun QueueMore(songs: List<Song>, onExport: () -> Unit, onSelect: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = shot(200f), end = shot(40f))
                    .width(shot(540f))
                    .background(Sheet, RoundedCornerShape(shot(12f)))
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(vertical = shot(20f)),
            ) {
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
        ErrorLog.add("no app to share with", e)
    } catch (e: RuntimeException) {
        ErrorLog.add("songs not shared", e)
    }
}
