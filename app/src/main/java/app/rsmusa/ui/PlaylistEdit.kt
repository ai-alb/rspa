package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Playlist
import app.rsmusa.data.Playlists
import app.rsmusa.data.Renamed
import app.rsmusa.data.Song
import app.rsmusa.data.SortTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the page of a playlist can do beyond a folder's. */
class PlaylistActions(val edit: () -> Unit, val more: () -> Unit, val drop: (Song) -> Unit)

/** The "Edit" button over a playlist's songs. */
@Composable
fun EditButton(onClick: () -> Unit) {
    Row(
        Modifier.clickable(onClick = onClick).height(shot(131f)).padding(horizontal = shot(30f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Icons.EditList, null, Modifier.width(shot(52f)).height(shot(52f)))
        Label("Edit", Modifier.padding(start = shot(12f)), color = Grey, size = shotText(37f))
    }
}

/** Unsaved changes by playlist id, outside the page: the pager drops a page that is far away. */
private val drafts = HashMap<Long, MutableState<List<Song>?>>()

/** Forgets every edit that was not saved. */
internal fun dropEdits() = drafts.clear()

/**
 * A playlist being edited: its name, and its songs with drag handles. Nothing is saved before the
 * check is pressed; Back leaves the playlist as it was.
 */
@Composable
fun PlaylistEdit(
    playlist: Playlist,
    shown: Boolean,
    onDone: () -> Unit,
    onSelect: () -> Unit,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
) {
    val library by Library.songs.collectAsStateWithLifecycle()
    val byPath = remember(library) { library?.all.orEmpty().associateBy { it.path } }
    val found = remember(byPath, playlist.paths) { playlist.paths.mapNotNull { byPath[it] } }
    // The order as changed here; null while nothing is changed.
    var edited by remember(playlist.id) { drafts.getOrPut(playlist.id) { mutableStateOf(null) } }
    // A song moved since the change was made is saved under where it is now, not where it was.
    val songs = remember(edited, found, byPath) {
        edited?.map { byPath[it.path] ?: byPath[Renamed.now(it.path)] ?: it } ?: found
    }
    val name = rememberTextFieldState(playlist.name)
    var more by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val menus = remember { Menus() }
    val selection = selectionOf("edit:${playlist.id}")

    fun save() {
        val new = name.text.toString().trim()
        if (new.isNotEmpty() && new != playlist.name) {
            Playlists.rename(playlist.id, new)
            renamePlaylistShortcut(context, playlist.id, new)
        }
        if (edited != null) {
            Playlists.order(playlist.id, songs.map { it.path }, found.mapTo(HashSet()) { it.path })
        }
    }
    BackHandler(enabled = shown, onBack = onDone)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().height(shot(136f)), verticalAlignment = Alignment.CenterVertically) {
                ShotButton(Icons.Back, "Back", 80f, onDone)
                Column(Modifier.weight(1f)) {
                    BasicTextField(
                        state = name,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = Color.White, fontSize = shotText(44f)),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        cursorBrush = SolidColor(Green),
                    )
                    Box(Modifier.padding(top = shot(12f)).fillMaxWidth().height(shot(3f)).background(Edge))
                }
                ShotButton(Icons.MoreVert, "More", 64f) { more = true }
                ShotButton(Icons.Check, "Save", 64f) {
                    save()
                    onDone()
                }
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                DragList(songs, rememberLazyListState(), onOrder = { edited = it }, onMenu = { menus.row = it })
            }
            bar()
        }
        if (more) {
            val close = { more = false }
            BackHandler(onBack = close)
            // A small list under the button, the page not darkened.
            Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures { close() } }) {
                Column(
                    Modifier
                        .align(Alignment.TopEnd)
                        .safeDrawingPadding()
                        .padding(top = shot(20f), end = shot(20f))
                        .width(shot(712f))
                        .background(Sheet, RoundedCornerShape(shot(14f)))
                        .padding(vertical = shot(20f)),
                ) {
                    MenuItem(Icons.Sort, "Sort listed songs") {
                        close()
                        sorting = true
                    }
                    MenuItem(Icons.SelectAll, "Select multiple") {
                        close()
                        save()
                        onSelect()
                    }
                }
            }
        }
        if (sorting) {
            // No mark: the order is the playlist's own, not a saved choice.
            SongSortBox(-1, { choice ->
                val from = songs
                scope.launch {
                    edited = withContext(Dispatchers.Default) { sortSongs(byText(from, SortTag.TITLE) { it.title }, choice) }
                }
            }) { sorting = false }
        }
        MenuLayer(menus, selection, idsOf(songs), onPlayer, onFolder, onDrop = { song ->
            edited = songs.filter { it.id != song.id }
        })
    }
}

/** Rows that a drag on the handle carries to another place. */
@Composable
private fun DragList(songs: List<Song>, listState: LazyListState, onOrder: (List<Song>) -> Unit, onMenu: (Song) -> Unit) {
    // The dragged song's index (or -1), the index of the gap, where the finger is, and where it took hold.
    var from by remember { mutableIntStateOf(-1) }
    var to by remember { mutableIntStateOf(-1) }
    var finger by remember { mutableFloatStateOf(0f) }
    var grab by remember { mutableFloatStateOf(0f) }
    val rows by rememberUpdatedState(songs)
    val report by rememberUpdatedState(onOrder)
    val handleWidth = with(LocalDensity.current) { shot(130f).toPx() }
    val rowHeight = with(LocalDensity.current) { shot(195f).toPx() }
    val order = remember(songs, from, to) {
        if (from != to && from in songs.indices && to in songs.indices) {
            songs.toMutableList().apply { add(to, removeAt(from)) }
        } else {
            songs
        }
    }

    fun moveGap() {
        val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { finger < it.offset + it.size } ?: return
        if (hit.index in rows.indices) to = hit.index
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
                    if (down.position.x > handleWidth) return@awaitEachGesture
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
                                if (from != to && from in rows.indices && to in rows.indices) {
                                    report(rows.toMutableList().apply { add(to, removeAt(from)) })
                                }
                                break
                            }
                        }
                    } finally {
                        from = -1
                        to = -1
                    }
                }
            },
    ) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            items(order.size) { index ->
                val song = order[index]
                if (from >= 0 && index == to) {
                    Box(Modifier.fillMaxWidth().height(shot(195f)))
                } else {
                    QueueRow(song, current = false, onMenu = { onMenu(song) }, onLongClick = {}, onClick = {})
                }
            }
        }
        songs.getOrNull(from)?.let { song ->
            QueueRow(
                song,
                current = false,
                modifier = Modifier.offset { IntOffset(0, (finger - grab).toInt()) },
                onMenu = {},
                onLongClick = {},
                onClick = {},
            )
        }
    }
}
