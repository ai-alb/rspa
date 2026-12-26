package app.rsmusa.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.TagWriter
import app.rsmusa.play.Playback
import kotlin.concurrent.thread

/** A question that must be answered "YES" before something is lost; see [ConfirmBox]. */
object ToConfirm {
    class Ask(val question: String, val agree: String, val refuse: String, val yes: () -> Unit)

    var asked by mutableStateOf<Ask?>(null)
        private set

    fun ask(question: String, yes: () -> Unit) {
        askNamed(question, "YES", "NO", yes)
    }

    /** A question whose answers have names of their own. */
    fun askNamed(question: String, agree: String, refuse: String, yes: () -> Unit) {
        asked = Ask(question, agree, refuse, yes)
    }

    fun done() {
        asked = null
    }
}

/** "Delete permanently": asks first, then deletes the files of [songs]. */
fun askDelete(
    context: Context,
    songs: List<Song>,
    /** Words for the question that say where the songs are. */
    where: String = "",
    after: (Set<Long>) -> Unit = {},
) {
    if (songs.isEmpty()) return
    val app = context.applicationContext
    val kept = songs.toList()
    val one = kept.singleOrNull()
    val question = if (one != null) {
        "Delete \"${one.path.substringAfterLast('/')}\" permanently?"
    } else {
        "Delete ${kept.size} songs$where permanently?"
    }
    ToConfirm.ask(question) {
        Library.delete(kept) { gone, failed ->
            Playback.forget(gone)
            after(gone)
            val said = if (failed == 0) "Done" else "$failed not deleted"
            Toast.makeText(app, said, Toast.LENGTH_SHORT).show()
        }
    }
}

/** Nothing is lost without "YES". */
@Composable
fun ConfirmBox() {
    val app = LocalContext.current.applicationContext
    val stuck by TagWriter.stuck.collectAsStateWithLifecycle()
    LaunchedEffect(stuck) {
        val question = stuck ?: return@LaunchedEffect
        TagWriter.stuck.value = null
        ToConfirm.askNamed(question, "KEEP COPY", "CANCEL") { thread { TagWriter.setAside(app) } }
    }
    val ask = ToConfirm.asked ?: return
    Popup(ToConfirm::done) {
        Label(
            ask.question,
            Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(42f),
            lines = 8,
        )
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton(ask.refuse, ToConfirm::done)
            BoxButton(ask.agree) {
                ToConfirm.done()
                ask.yes()
            }
        }
    }
}
