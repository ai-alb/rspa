package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import kotlin.math.abs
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
import androidx.compose.runtime.LaunchedEffect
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

private const val ROW = 136f

/** The two bars a queue is dragged by. */
@Composable
internal fun ReorderHandle(modifier: Modifier) {
    val length = shot(42f)
    val thick = shot(5f)
    val gap = shot(11f)
    Box(
        modifier.width(shot(116f)).height(shot(ROW)).drawBehind {
            for (side in intArrayOf(-1, 1)) {
                drawRect(
                    Color.White,
                    topLeft = Offset(
                        (size.width - length.toPx()) / 2,
                        size.height / 2 + side * gap.toPx() / 2 - thick.toPx() / 2,
                    ),
                    size = Size(length.toPx(), thick.toPx()),
                )
            }
        },
    )
}

@Composable
private fun RowButton(icon: ImageVector, name: String, onClick: () -> Unit) {
    TipBox(name, onClick, Modifier.width(shot(95f)).height(shot(ROW))) {
        Image(icon, name, Modifier.size(shot(52f)))
    }
}

/** The list of queues: pick, reorder, rename, remove. */
@Composable
fun QueuesBox(onClose: () -> Unit) {
    val queues by Queues.all.collectAsStateWithLifecycle()
    val current by Queues.currentId.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<Long?>(null) }
    var removing by remember { mutableStateOf<Long?>(null) }
    var others by remember { mutableStateOf(false) }
    // The queue being dragged by its handle, and how far from its row the finger has taken it.
    var dragged by remember { mutableStateOf<Long?>(null) }
    var moved by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()
    val rowHeight = with(LocalDensity.current) { shot(ROW).toPx() }
    fun drag(id: Long, by: Float) {
        moved += by
        while (abs(moved) > rowHeight / 2) {
            val down = moved > 0
            // Else the list would follow the row at its top, if that is the one that moves.
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            if (!Queues.move(id, down)) break
            moved += if (down) -rowHeight else rowHeight
        }
    }
    fun drop() {
        dragged = null
        moved = 0f
    }
    Popup(onClose) {
        Row(
            Modifier.fillMaxWidth().height(shot(162f)).padding(start = shot(69f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(Icons.Queue, null, Modifier.size(shot(52f)))
            Label("Queues", Modifier.padding(start = shot(47f)), size = shotText(52f), medium = true)
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), state = listState) {
            items(queues, key = { it.id }) { queue ->
                val on = queue.id == current
                val held = queue.id == dragged
                Row(
                    Modifier
                        .zIndex(if (held) 1f else 0f)
                        .graphicsLayer { translationY = if (held) moved else 0f }
                        .fillMaxWidth()
                        .height(shot(ROW))
                        .background(if (held) Sheet else Color.Transparent)
                        .clickable {
                            Playback.switchTo(queue.id)
                            onClose()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReorderHandle(
                        Modifier.pointerInput(queue.id, rowHeight) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragged = queue.id
                                    moved = 0f
                                },
                                onDragEnd = { drop() },
                                onDragCancel = { drop() },
                            ) { change, amount ->
                                change.consume()
                                drag(queue.id, amount)
                            }
                        },
                    )
                    Box(Modifier.width(shot(64f)), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(shot(52f)).border(shot(5f), Color.White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Box(Modifier.size(shot(28f)).background(Color.White, CircleShape))
                        }
                    }
                    Label("${queues.indexOf(queue) + 1}", Modifier.padding(start = shot(51f)), size = shotText(32f))
                    if (on) {
                        Image(
                            Icons.Play,
                            "Current queue",
                            Modifier.padding(start = shot(21f)).size(shot(58f)),
                            colorFilter = ColorFilter.tint(Green),
                        )
                    }
                    Box(Modifier.weight(1f).padding(start = shot(if (on) 1f else 61f))) {
                        Label(queue.name, scrollingLine(), size = shotText(43f))
                    }
                    RowButton(Icons.Edit, "Rename queue") { renaming = queue.id }
                    RowButton(Icons.Close, "Remove queue") { removing = queue.id }
                    Spacer(Modifier.width(shot(11f)))
                }
            }
        }
        if (TabSettings.queueRemoveOthers) {
            Row(Modifier.height(shot(150f)), verticalAlignment = Alignment.CenterVertically) {
                BoxButton("REMOVE ALL OTHER QUEUES", queues.size > 1) { others = true }
            }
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
    if (TabSettings.queueConfirm) {
        Confirm("Are you sure you want to remove this queue?", onClose) { Playback.removeQueue(id) }
    } else {
        LaunchedEffect(id) {
            onClose()
            Playback.removeQueue(id)
        }
    }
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
