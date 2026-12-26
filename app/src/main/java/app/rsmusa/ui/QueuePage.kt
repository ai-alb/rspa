package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Playlists
import app.rsmusa.data.Song
import app.rsmusa.play.Behaviour
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import app.rsmusa.play.Queues
import app.rsmusa.play.Removed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SCROLLED = "Scrolled to currently active song's position in this queue."

/** A song of the queue and its place in the play order. */
private class Queued(val place: Int, val song: Song)

/** The queue in play order. [shown] is true once the page is in view. */
@Composable
fun QueuePage(
    state: PlayState,
    shown: Boolean,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val library by Library.songs.collectAsStateWithLifecycle()
    // Songs that are gone from the phone are left out.
    val all = remember(library, state.queueVersion) {
        val ids = Playback.queued()
        val byId = library?.byId.orEmpty()
        ids.indices.mapNotNull { place -> byId[ids[place]]?.let { Queued(place, it) } }
    }
    val total = remember(all) { all.sumOf { it.song.durationMs } }
    val list = all
    val listState = rememberLazyListState()
    val pointer = rememberPointer(listState) { place -> list.indexOfFirst { it.place == place } }
    val menus = remember { Menus() }
    var more by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf(false) }
    var menuPlace by remember { mutableIntStateOf(0) }
    val selection = selectionOf("queue")
    var sorting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // While a row is dragged, the place the current song would have if it were dropped now.
    var draggedPlace by remember { mutableStateOf<Int?>(null) }
    // The song last swiped away, while it can still be put back.
    var swiped by remember { mutableStateOf<Pair<Removed, Song>?>(null) }

    // Opens at the current song.
    LaunchedEffect(shown, all.isEmpty()) {
        val current = list.indexOfFirst { it.place == state.place }
        if (current >= 0) listState.scrollToItem((current - 4).coerceAtLeast(0))
    }

    // Held here, not in the More menu: the menu is gone while the save box is open.
    val export = rememberM3uExport(remember(all) { all.map { it.song } })

    val queues by Queues.all.collectAsStateWithLifecycle()
    val current by Queues.currentId.collectAsStateWithLifecycle()
    var listing by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf<Long?>(null) }
    val playlists by Playlists.all.collectAsStateWithLifecycle()
    // The playlist of the queue's own name, if there is one.
    val own = queues.firstOrNull { it.id == current }?.let { queue -> playlists.firstOrNull { it.name == queue.name } }
    // The picks belong to the queue they were made in.
    var picksOf by rememberSaveable { mutableStateOf(current) }
    LaunchedEffect(current) {
        if (current != picksOf) {
            picksOf = current
            selection.clear()
        }
    }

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
                        .clickable { listing = true }
                        .padding(start = shot(31f), end = shot(30f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val number = queues.indexOfFirst { it.id == current } + 1
                    val title = queues.getOrNull(number - 1)?.name.orEmpty()
                    Box(Modifier.weight(1f)) {
                        Label("$number. $title", scrollingLine(), size = shotText(42f), bold = true)
                    }
                    Image(Icons.ExpandMore, "Queues", Modifier.size(shot(64f)))
                }
                ShotButton(Icons.Close, "Close queue", 64f) { closing = current }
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
                ShotButton(Icons.Sort, "Sort", 69f) { sorting = true }
                // A tap on the count brings the playing song back into view.
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Show current song") {
                        val playing = all.indexOfFirst { it.place == state.place }
                        if (playing >= 0) {
                            scope.launch { listState.scrollToItem(playing) }
                            Toast.makeText(context, SCROLLED, Toast.LENGTH_SHORT).show()
                        }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row {
                        // Counted among the rows shown: songs no longer in the library are left out of them.
                        val at = if (all.isEmpty()) 0 else
                            (draggedPlace ?: all.indexOfFirst { it.place == state.place }) + 1
                        Label("$at", size = shotText(38f), bold = true)
                        Label(" / ${all.size}", size = shotText(38f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(Icons.Stopwatch, "Total time", Modifier.size(shot(34f)))
                        Label(time(total), Modifier.padding(start = shot(9f)), size = shotText(38f))
                    }
                }
                ShotButton(Icons.Save, "Save queue", 64f) {
                    if (own != null && all.isNotEmpty()) saving = true else ToPlaylists.ask(all.map { it.song.path })
                }
                ShotButton(Icons.MoreHoriz, "More", 64f) { more = true }
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            val reveal = rememberReveal()
            Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal)) {
                if (list.isEmpty()) {
                    Label(
                        "Queue is empty",
                        Modifier.align(Alignment.Center),
                        color = Grey,
                    )
                } else {
                    QueueList(
                        list,
                        listState,
                        state.place,
                        selection,
                        canDrag = !selection.active,
                        fade = { pointer.fade(it.place) },
                        onCurrentPlace = { draggedPlace = it },
                        onMenu = {
                            menuPlace = it.place
                            menus.row = it.song
                        },
                        onSwiped = { entry ->
                            Playback.remove(entry.place, entry.song.id)?.let { swiped = it to entry.song }
                        },
                        onPlay = {
                            if (selection.active) {
                                selection.toggle(it.song.id)
                            } else {
                                // Plays it and stays here, as the reference does.
                                Playback.jump(it.place)
                            }
                        },
                    )
                    Scrollbar(listState, list.size, reveal, Modifier.align(Alignment.CenterEnd))
                }
                // Not for another queue than the one it was taken from.
                swiped?.takeIf { it.first.queue == current }?.let { (removed, song) ->
                    UndoBar(
                        removed,
                        song,
                        art = TabSettings.queueArt,
                        onUndo = {
                            Playback.putBack(removed)
                            swiped = null
                        },
                        onGone = { swiped = null },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = selectionSpace(selection)),
                    )
                }
            }
            if (state.message != null) {
                Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            if (TabSettings.queueSearch) {
                SearchLine(
                    "Search in this queue\u2026",
                    104f,
                    list,
                    { entry, words -> matches(entry.song, words) },
                    { FoundSong(it.song) },
                    { pointer.point(it.place) },
                    Modifier.fillMaxWidth(),
                )
            }
            bar()
        }
        SelectionLayer(selection, list.map { it.song }.distinctBy { it.id }, onPlayer, Playback::removeAll)
        MenuLayer(
            menus,
            selection,
            LongArray(0),
            onPlayer,
            onFolder,
            onRemove = { Playback.remove(menuPlace, it.id) },
        )
        if (more) {
            QueueMore(
                all.map { it.song },
                export,
                onSelect = {
                    selection.begin()
                    tip = selectTipDue(context)
                },
            ) { more = false }
        }
        if (saving) own?.let { playlist -> QueueSave(playlist, all.map { it.song }) { saving = false } }
        if (tip) SelectTip(context) { tip = false }
        if (listing) QueuesBox { listing = false }
        closing?.let { id -> RemoveQueueBox(id) { closing = null } }
        if (sorting) {
            // Nothing is marked: each pick reorders the queue once.
            SortBox("Sort songs in selected queue", QUEUE_SORTS, -1, { choice ->
                if (choice == QUEUE_SORTS.lastIndex) {
                    ToAdvancedShuffle.ask { by ->
                        val now = Playback.queued()
                        val byId = library?.byId.orEmpty()
                        scope.launch {
                            val places = withContext(Dispatchers.Default) { queueShuffled(now, byId, by) }
                            Playback.arrange(now, places)
                        }
                    }
                    return@SortBox
                }
                val before = Playback.queued()
                val keep = if (Behaviour.randomizeBelow) state.place else -1
                val byId = library?.byId.orEmpty()
                scope.launch {
                    val places = withContext(Dispatchers.Default) { queueOrder(before, byId, choice, keep) }
                    Playback.arrange(before, places)
                }
            }) { sorting = false }
        }
    }
}

/**
 * The rows. A drag that starts on a handle carries its song with the finger and leaves a gap where
 * it would land; the queue itself is changed when the finger lifts.
 */
@Composable
private fun QueueList(
    list: List<Queued>,
    listState: LazyListState,
    current: Int,
    selection: Selection,
    canDrag: Boolean,
    fade: (Queued) -> Modifier,
    onCurrentPlace: (Int?) -> Unit,
    onSwiped: (Queued) -> Unit,
    onMenu: (Queued) -> Unit,
    onPlay: (Queued) -> Unit,
) {
    // The dragged song's index (or -1), the index of the gap, where the finger is, and how far
    // below the top of the row it took hold.
    var from by remember { mutableIntStateOf(-1) }
    var to by remember { mutableIntStateOf(-1) }
    var finger by remember { mutableFloatStateOf(0f) }
    var grab by remember { mutableFloatStateOf(0f) }
    val rows by rememberUpdatedState(list)
    val draggable by rememberUpdatedState(canDrag)
    val report by rememberUpdatedState(onCurrentPlace)
    val playingPlace by rememberUpdatedState(current)
    val handleWidth = with(LocalDensity.current) { shot(130f).toPx() }
    val rowHeight = with(LocalDensity.current) { shot(195f).toPx() }
    val order = remember(list, from, to) {
        if (from != to && from in list.indices && to in list.indices) {
            list.toMutableList().apply { add(to, removeAt(from)) }
        } else {
            list
        }
    }

    /** Top of the row at [index] on screen, whether or not it is in view. All rows are one height. */
    fun topOf(index: Int): Float? {
        val first = listState.layoutInfo.visibleItemsInfo.firstOrNull() ?: return null
        return first.offset + (index - first.index).toFloat() * first.size
    }

    // The gap moves one place each time the dragged row is a whole row away from it.
    fun moveGap() {
        val height = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return
        val start = topOf(to) ?: return
        var away = finger - grab - start
        var gap = to
        while (away >= height && gap < rows.lastIndex) {
            gap++
            away -= height
        }
        while (away <= -height && gap > 0) {
            gap--
            away += height
        }
        if (gap == to) return
        to = gap
        val playing = rows.indexOfFirst { it.place == playingPlace }
        val shownAt = when {
            playing < 0 -> return
            playing == from -> gap
            playing in (from + 1)..gap -> playing - 1
            playing in gap..<from -> playing + 1
            else -> playing
        }
        report(rows.getOrNull(shownAt)?.place)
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
            moveGap()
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
                    val hit = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { down.position.y < it.offset + it.size } ?: return@awaitEachGesture
                    if (hit.index !in rows.indices) return@awaitEachGesture
                    down.consume()
                    finger = down.position.y
                    grab = down.position.y - hit.offset
                    to = hit.index
                    from = hit.index
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            finger = change.position.y
                            moveGap()
                            if (!change.pressed) {
                                if (from in rows.indices && to in rows.indices) {
                                    Playback.move(rows[from].place, rows[to].place)
                                }
                                break
                            }
                        }
                    } finally {
                        from = -1
                        to = -1
                        report(null)
                    }
                }
            },
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = selectionSpace(selection)),
        ) {
            items(order.size) { index ->
                val entry = order[index]
                if (from >= 0 && index == to) {
                    Box(Modifier.fillMaxWidth().height(shot(195f)))
                } else {
                    key(entry.song.id) {
                        QueueRow(
                            entry.song,
                            current = entry.place == current,
                            modifier = swipeRemove(TabSettings.queueSwipe && !selection.active) {
                                onSwiped(entry)
                            }.then(fade(entry)),
                            art = TabSettings.queueArt,
                            selected = entry.song.id in selection.ids,
                            picking = selection.active,
                            onMenu = { onMenu(entry) },
                            onLongClick = { selection.start(entry.song.id) },
                            onClick = { onPlay(entry) },
                        )
                    }
                }
            }
        }
        list.getOrNull(from)?.let { entry ->
            QueueRow(
                entry.song,
                current = entry.place == current,
                modifier = Modifier.offset { IntOffset(0, (finger - grab).toInt()) },
                onMenu = {},
                onLongClick = {},
                onClick = {},
                art = TabSettings.queueArt,
            )
        }
    }
}
