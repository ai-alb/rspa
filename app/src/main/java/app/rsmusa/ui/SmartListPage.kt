package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.Stat
import app.rsmusa.data.Stats
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The songs of [kind], picked out of [songs], which are in title order. */
private fun pick(kind: SmartList, songs: List<Song>, stats: Map<String, Stat>): List<Song> = when (kind) {
    SmartList.ALL -> songs
    SmartList.FAVORITES -> songs.filter { stats[it.path]?.favorite == true }
    SmartList.ADDED -> songs.sortedByDescending { it.modified }
    SmartList.PLAYED -> songs.filter { (stats[it.path]?.lastPlayed ?: 0L) > 0L }
        .sortedByDescending { stats[it.path]?.lastPlayed ?: 0L }
    SmartList.MOST -> songs.filter { (stats[it.path]?.plays ?: 0) > 0 }
        .sortedByDescending { stats[it.path]?.plays ?: 0 }
    SmartList.NEVER -> songs.filter { (stats[it.path]?.plays ?: 0) == 0 }
}

@Composable
fun SmartListPage(
    state: PlayState,
    kind: SmartList,
    onBack: () -> Unit,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
) {
    val library by Library.songs.collectAsStateWithLifecycle()
    val stats by Stats.all.collectAsStateWithLifecycle()
    val own by produceState<List<Song>?>(null, library, stats, kind) {
        val songs = library?.list ?: return@produceState
        value = withContext(Dispatchers.Default) { pick(kind, songs, stats) }
    }
    // The other lists have an order of their own.
    val sortable = kind == SmartList.FAVORITES || kind == SmartList.NEVER
    var query by rememberSaveable { mutableStateOf("") }
    var sorting by remember { mutableStateOf(false) }
    val (choice, setChoice) = rememberSortChoice("sort_" + kind.name)
    val sorted = rememberSorted(kind.name, own, if (sortable) choice else 0)
    val list = rememberFound(sorted.list, query, ::matches)
    val ids = remember(list) { idsOf(list) }
    val listState = rememberSaveable(sorted.choice, saver = LazyListState.Saver) { LazyListState() }
    LaunchedEffect(query) { if (query.isNotBlank()) listState.scrollToItem(0) }
    val selection = remember { Selection() }
    val menus = remember { Menus() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().height(shot(136f)), verticalAlignment = Alignment.CenterVertically) {
                ShotButton(Icons.Back, "Back", 80f, onBack)
                Label(kind.title, Modifier.weight(1f), size = shotText(47f), bold = true)
            }
            Label(
                "${own?.size ?: 0} songs   ${time(own?.sumOf { it.durationMs } ?: 0L)}",
                Modifier.padding(start = shot(39f), bottom = shot(24f)),
                size = shotText(37f),
                color = Grey,
            )
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            Row(
                Modifier.fillMaxWidth().height(shot(131f)),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShotButton(Icons.Shuffle, "Shuffle all", 68f) { Playback.shuffleAll(ids) }
                if (sortable) ShotButton(Icons.Sort, "Sort", 69f) { sorting = true }
                ShotButton(Icons.MoreBox, "More", 73f) { menus.list = true }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val shown = list
                if (shown == null || shown.isEmpty()) {
                    Label(
                        if (shown == null) "Loading\u2026" else "No songs found",
                        Modifier.align(Alignment.Center),
                        color = Grey,
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(bottom = selectionSpace(selection)),
                    ) {
                        items(shown.size, key = { shown[it].id }) { index ->
                            val song = shown[index]
                            SongRow(
                                song,
                                selected = song.id in selection.ids,
                                onMenu = { menus.row = song },
                                onLongClick = { selection.start(song.id) },
                            ) {
                                if (selection.active) {
                                    selection.toggle(song.id)
                                } else {
                                    Playback.play(ids, index)
                                    onPlayer()
                                }
                            }
                        }
                    }
                    Scrollbar(listState, shown.size, Modifier.align(Alignment.CenterEnd))
                }
            }
            if (state.message != null) {
                Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            SearchLine(query, { query = it }, "Search in this list\u2026", 104f, Modifier.fillMaxWidth())
            bar()
        }
        SelectionLayer(selection, list.orEmpty(), onPlayer)
        MenuLayer(menus, selection, ids, onPlayer, onFolder)
        if (sorting) SortBox("Sort songs by\u2026", SONG_SORTS, choice, setChoice) { sorting = false }
    }
}
