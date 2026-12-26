package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.Playback

/** What "Delete permanently" asks about; see [DeleteBox]. */
object ToDelete {
    class Ask(val songs: List<Song>, val after: (Set<Long>) -> Unit)

    var asked by mutableStateOf<Ask?>(null)
        private set

    fun ask(songs: List<Song>, after: (Set<Long>) -> Unit = {}) {
        if (songs.isNotEmpty()) asked = Ask(songs.toList(), after)
    }

    fun done() {
        asked = null
    }
}

/** Asks before any file is deleted. Nothing is deleted without "YES". */
@Composable
fun DeleteBox() {
    val ask = ToDelete.asked ?: return
    val context = LocalContext.current.applicationContext
    val one = ask.songs.singleOrNull()
    val question = if (one != null) {
        "Delete \"${one.path.substringAfterLast('/')}\" permanently?"
    } else {
        "Delete ${ask.songs.size} songs permanently?"
    }
    Popup(ToDelete::done) {
        Label(
            question,
            Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(42f),
            lines = 5,
        )
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("NO", ToDelete::done)
            BoxButton("YES") {
                ToDelete.done()
                Library.delete(ask.songs) { gone, failed ->
                    Playback.forget(gone)
                    ask.after(gone)
                    val said = if (failed == 0) "Done" else "$failed not deleted"
                    Toast.makeText(context, said, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
