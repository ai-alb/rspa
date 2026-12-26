package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.play.Playback
import app.rsmusa.play.Queues

/** The list of queues: pick, rename, remove. */
@Composable
fun QueuesBox(onClose: () -> Unit) {
    val queues by Queues.all.collectAsStateWithLifecycle()
    val current by Queues.currentId.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<Long?>(null) }
    var removing by remember { mutableStateOf<Long?>(null) }
    var others by remember { mutableStateOf(false) }
    Popup(onClose) {
        Label(
            "Queues",
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(48f),
            bold = true,
        )
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            items(queues, key = { it.id }) { queue ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(127f))
                        .clickable {
                            Playback.switchTo(queue.id)
                            onClose()
                        }
                        .padding(start = shot(50f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val on = queue.id == current
                    Box(
                        Modifier.size(shot(50f)).border(shot(5f), if (on) Green else Grey, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Box(Modifier.size(shot(26f)).background(Green, CircleShape))
                    }
                    Label("${queues.indexOf(queue) + 1}", Modifier.padding(start = shot(45f)).width(shot(60f)), color = Grey, size = shotText(36f))
                    Label(queue.name, Modifier.weight(1f).padding(start = shot(20f)), size = shotText(40f))
                    ShotButton(Icons.Edit, "Rename queue", 52f) { renaming = queue.id }
                    ShotButton(Icons.Close, "Remove queue", 52f) { removing = queue.id }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        Row {
            BoxButton("REMOVE ALL OTHER QUEUES", queues.size > 1) { others = true }
        }
    }
    queues.firstOrNull { it.id == renaming }?.let { queue ->
        NameBox(
            onName = {
                Queues.rename(queue.id, it)
                renaming = null
            },
            title = "Rename queue",
            start = queue.name,
        ) { renaming = null }
    }
    removing?.let { id -> RemoveQueueBox(id) { removing = null } }
    if (others) {
        Confirm("Do you want to remove all other queues?", { others = false }) { Playback.removeOtherQueues() }
    }
}

@Composable
fun RemoveQueueBox(id: Long, onClose: () -> Unit) {
    Confirm("Are you sure you want to remove this queue?", onClose) { Playback.removeQueue(id) }
}

@Composable
private fun Confirm(question: String, onClose: () -> Unit, onYes: () -> Unit) {
    Popup(onClose) {
        Label(
            question,
            Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(42f),
            lines = 3,
        )
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("NO", onClose)
            BoxButton("YES") {
                onClose()
                onYes()
            }
        }
    }
}

/** Songs waiting for the user to say which queue they go to. */
object ToQueue {
    var ids by mutableStateOf<List<Long>?>(null)
        private set

    fun ask(songs: List<Long>) {
        if (songs.isNotEmpty()) ids = songs
    }

    fun done() {
        ids = null
    }
}

/** The box that "Add to a queue" opens, from wherever it was pressed. */
@Composable
fun AddToQueue() {
    val ids = ToQueue.ids ?: return
    val context = LocalContext.current
    val queues by Queues.all.collectAsStateWithLifecycle()
    var naming by remember(ids) { mutableStateOf(false) }
    fun finish() {
        Toast.makeText(context, "Done", Toast.LENGTH_SHORT).show()
        ToQueue.done()
    }
    if (naming) {
        NameBox(
            onName = {
                Playback.newQueue(it, ids.toLongArray())
                finish()
            },
            title = "New queue",
        ) { naming = false }
        return
    }
    Popup(ToQueue::done) {
        Label(
            "Add to a queue",
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(48f),
            bold = true,
        )
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            items(queues, key = { it.id }) { queue ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(127f))
                        .clickable {
                            Playback.addToNamed(queue.id, ids.toLongArray())
                            finish()
                        }
                        .padding(horizontal = shot(63f)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Label(queue.name, size = shotText(42f))
                }
            }
        }
        BoxButton("+  New queue") { naming = true }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", ToQueue::done)
        }
    }
}
