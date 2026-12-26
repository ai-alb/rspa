package app.rsmusa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback

private val CurrentEdge = Color(0xFF2F7A50)

/** A song of the queue and its place in the play order. */
private class Queued(val place: Int, val song: Song)

/** The queue in play order. [shown] is true once the page is in view. */
@Composable
fun QueuePage(
    state: PlayState,
    shown: Boolean,
    onBack: () -> Unit,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val library by Library.songs.collectAsStateWithLifecycle()
    val soon = { later(context) }
    // Songs that are gone from the phone are left out.
    val all = remember(library, state.queueVersion) {
        val ids = Playback.queued()
        val byId = library?.byId.orEmpty()
        ids.indices.mapNotNull { place -> byId[ids[place]]?.let { Queued(place, it) } }
    }
    val total = remember(all) { all.sumOf { it.song.durationMs } }
    var query by rememberSaveable { mutableStateOf("") }
    val list = rememberFound(all, query) { entry, words -> matches(entry.song, words) }.orEmpty()
    val listState = rememberLazyListState()
    val menus = remember { Menus() }
    var menuPlace by remember { mutableIntStateOf(0) }
    val selection = remember { Selection() }

    // Opens at the current song.
    LaunchedEffect(shown, all.isEmpty()) {
        val current = list.indexOfFirst { it.place == state.place }
        if (query.isBlank() && current >= 0) listState.scrollToItem((current - 4).coerceAtLeast(0))
    }
    LaunchedEffect(query) { if (query.isNotBlank()) listState.scrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().height(shot(136f)).padding(start = shot(12f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shape = RoundedCornerShape(shot(20f))
                Row(
                    Modifier
                        .weight(1f)
                        .height(shot(114f))
                        .border(shot(3f), Edge, shape)
                        .clickable(onClick = soon)
                        .padding(start = shot(31f), end = shot(30f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Label("1. Queue", Modifier.weight(1f), size = shotText(42f), bold = true)
                    Image(Icons.ExpandMore, "Queues", Modifier.size(shot(64f)))
                }
                ShotButton(Icons.Close, "Close queue", 64f, soon)
            }
            Row(
                Modifier.fillMaxWidth().height(shot(132f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShotButton(
                    if (state.playing) Icons.Pause else Icons.Play,
                    if (state.playing) "Pause" else "Play",
                    72f,
                ) { Playback.toggle() }
                ShotButton(Icons.Sort, "Sort", 69f, soon)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row {
                        val at = if (all.isEmpty()) 0 else state.place + 1
                        Label("$at", size = shotText(38f), bold = true)
                        Label(" / ${all.size}", size = shotText(38f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(Icons.Stopwatch, "Total time", Modifier.size(shot(34f)))
                        Label(time(total), Modifier.padding(start = shot(9f)), size = shotText(38f))
                    }
                }
                ShotButton(Icons.Save, "Save queue", 64f, soon)
                ShotButton(Icons.MoreHoriz, "More", 64f, soon)
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (list.isEmpty()) {
                    Label(
                        if (all.isEmpty()) "Queue is empty" else "No songs found",
                        Modifier.align(Alignment.Center),
                        color = Grey,
                    )
                } else {
                    QueueList(
                        list,
                        listState,
                        state.place,
                        canDrag = query.isBlank(),
                        onMenu = {
                            menuPlace = it.place
                            menus.row = it.song
                        },
                        onPlay = {
                            Playback.jump(it.place)
                            onPlayer()
                        },
                    )
                    Scrollbar(listState, list.size, Modifier.align(Alignment.CenterEnd))
                }
            }
            if (state.message != null) {
                Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            SearchLine(query, { query = it }, "Search in this queue\u2026", 104f, Modifier.fillMaxWidth())
            bar()
        }
        MenuLayer(
            menus,
            selection,
            LongArray(0),
            onPlayer,
            onFolder,
            onPlaySong = { Playback.jump(menuPlace) },
        )
    }
}

/** The rows. A drag that starts on a handle moves its song; the move is made when the finger lifts. */
@Composable
private fun QueueList(
    list: List<Queued>,
    listState: LazyListState,
    current: Int,
    canDrag: Boolean,
    onMenu: (Queued) -> Unit,
    onPlay: (Queued) -> Unit,
) {
    val context = LocalContext.current
    // Index of the row being dragged, or -1, and where the finger is.
    var from by remember { mutableIntStateOf(-1) }
    var finger by remember { mutableFloatStateOf(0f) }
    val rows by rememberUpdatedState(list)
    val draggable by rememberUpdatedState(canDrag)
    val handleWidth = with(LocalDensity.current) { shot(130f).toPx() }
    val rowHeight = with(LocalDensity.current) { shot(195f).toPx() }

    fun rowAt(y: Float): Int {
        val visible = listState.layoutInfo.visibleItemsInfo
        val hit = visible.firstOrNull { y < it.offset + it.size } ?: visible.lastOrNull()
        return hit?.index ?: -1
    }

    // Near the top or bottom the list moves under the dragged row.
    LaunchedEffect(from >= 0) {
        while (from >= 0) {
            withFrameNanos { }
            val height = listState.layoutInfo.viewportSize.height
            if (finger < rowHeight) {
                listState.scrollBy(-rowHeight / 8)
            } else if (finger > height - rowHeight) {
                listState.scrollBy(rowHeight / 8)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Taken before the list, the row and the pages see it.
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    if (!draggable || down.position.x > handleWidth) return@awaitEachGesture
                    val start = rowAt(down.position.y)
                    if (start !in rows.indices) return@awaitEachGesture
                    down.consume()
                    finger = down.position.y
                    from = start
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            finger = change.position.y
                            if (!change.pressed) {
                                val to = rowAt(finger)
                                if (from in rows.indices && to in rows.indices) {
                                    Playback.move(rows[from].place, rows[to].place)
                                }
                                break
                            }
                        }
                    } finally {
                        from = -1
                    }
                }
            }
            .drawWithContent {
                drawContent()
                // A line where the dragged song will go.
                if (from >= 0) {
                    val to = rowAt(finger)
                    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == to }
                    if (item != null && to != from) {
                        val y = (if (to > from) item.offset + item.size else item.offset).toFloat()
                        drawLine(Green, Offset(0f, y), Offset(size.width, y), rowHeight / 40)
                    }
                }
            },
    ) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            items(list.size) { index ->
                val entry = list[index]
                key(entry.song.id) {
                    QueueRow(
                        entry.song,
                        current = entry.place == current,
                        onMenu = { onMenu(entry) },
                        onLongClick = { later(context) },
                        onClick = { onPlay(entry) },
                    )
                }
            }
        }
        list.getOrNull(from)?.let { entry ->
            QueueRow(
                entry.song,
                current = entry.place == current,
                modifier = Modifier
                    .offset { IntOffset(0, (finger - rowHeight / 2).toInt()) }
                    .background(Sheet),
                onMenu = {},
                onLongClick = {},
                onClick = {},
            )
        }
    }
}

@Composable
private fun QueueRow(
    song: Song,
    current: Boolean,
    onMenu: () -> Unit,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inset = shot(12f)
    val corner = shot(20f)
    val line = shot(3f)
    val barLeft = shot(53f)
    val barSize = shot(43f)
    val barThick = shot(6f)
    val barGap = shot(16f)
    val marks = modifier.drawBehind {
        if (current) {
            drawRoundRect(
                CurrentEdge,
                topLeft = Offset(inset.toPx(), 0f),
                size = Size(size.width - inset.toPx() - shotEnd(size.width), size.height),
                cornerRadius = CornerRadius(corner.toPx()),
                style = Stroke(line.toPx()),
            )
        }
        // The drag handle: two bars.
        for (side in intArrayOf(-1, 1)) {
            drawRect(
                if (current) Green else Color.White,
                topLeft = Offset(barLeft.toPx(), size.height / 2 + side * barGap.toPx() / 2 - barThick.toPx() / 2),
                size = Size(barSize.toPx(), barThick.toPx()),
            )
        }
    }
    SongRow(
        song,
        marks,
        tint = if (current) Green else null,
        start = 138f,
        end = 53f,
        onMenu = onMenu,
        onLongClick = onLongClick,
        onClick = onClick,
    )
}

/** The room the box leaves at the right, for the scroll handle: 43 of 1080. */
private fun shotEnd(width: Float): Float = width * 43f / 1080f
