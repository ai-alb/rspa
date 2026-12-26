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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import app.rsmusa.data.SortRules
import app.rsmusa.data.SortTag
import app.rsmusa.data.Stat
import app.rsmusa.data.Stats
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A list's songs; [plays] holds the counts shown on the rows of Most played. */
private class Picked(val songs: List<Song>, val plays: Map<String, Int> = emptyMap())

/**
 * The songs of [kind], picked out of [songs], which are in title order. [from] is the start of the
 * chosen time range, 0 for all time; [recent] counts the plays in that range.
 */
private fun pick(
    kind: SmartList,
    songs: List<Song>,
    stats: Map<String, Stat>,
    from: Long,
    recent: Map<String, Int>,
): Picked = when (kind) {
    SmartList.ALL -> Picked(songs)
    SmartList.FAVORITES -> Picked(songs.filter { stats[it.path]?.favorite == true })
    // The file date is in seconds.
    SmartList.ADDED -> Picked(songs.filter { it.modified * 1000 >= from }.sortedByDescending { it.modified })
    SmartList.PLAYED -> Picked(
        songs.filter { (stats[it.path]?.lastPlayed ?: 0L) > 0L && (stats[it.path]?.lastPlayed ?: 0L) >= from }
            .sortedByDescending { stats[it.path]?.lastPlayed ?: 0L },
    )
    SmartList.MOST -> {
        val plays = if (from > 0L) recent else stats.mapValues { it.value.plays }
        Picked(songs.filter { (plays[it.path] ?: 0) > 0 }.sortedByDescending { plays[it.path] ?: 0 }, plays)
    }
    SmartList.NEVER -> Picked(
        if (from > 0L) {
            songs.filter { (stats[it.path]?.lastPlayed ?: 0L) < from }
        } else {
            songs.filter { (stats[it.path]?.plays ?: 0) == 0 }
        },
    )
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
    val ranges = remember(kind) { rangesOf(kind) }
    // All time, the last card, to begin with.
    var range by rememberSaveable { mutableIntStateOf(ranges.lastIndex) }
    val picked by produceState<Picked?>(null, library, stats, kind, range) {
        val songs = library?.list ?: return@produceState
        val from = ranges.getOrNull(range)?.from?.invoke() ?: 0L
        val recent = if (kind == SmartList.MOST && from > 0L) Stats.playsSince(from) else emptyMap()
        value = withContext(Dispatchers.Default) { pick(kind, songs, stats, from, recent) }
    }
    val own = picked?.songs
    // The other lists have an order of their own.
    val sortable = kind == SmartList.FAVORITES || kind == SmartList.NEVER
    var sorting by remember { mutableStateOf(false) }
    val (choice, setChoice) = rememberSortChoice("sort_" + kind.name)
    val sorted = rememberSorted(kind.name, own, if (sortable) choice else 0)
    val list = sorted.list
    val ids = remember(list) { idsOf(list) }
    val listState = rememberSaveable(sorted.choice, range, saver = LazyListState.Saver) { LazyListState() }
    val pointer = rememberPointer(listState) { id -> list?.indexOfFirst { it.id == id } ?: -1 }
    val selection = selectionOf("smart:$kind")
    val menus = remember { Menus() }
    menus.queueName = kind.title
    // Registered here, on the page, so that it is still there when the save box answers.
    val toCsv = rememberCsvExport(list.orEmpty(), picked?.plays.orEmpty(), kind.title)
    menus.csv = toCsv.takeIf { kind == SmartList.MOST }
    var settings by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var artists by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().height(shot(136f)), verticalAlignment = Alignment.CenterVertically) {
                ShotButton(Icons.Back, "Back", 80f, onBack)
                Label(kind.title, Modifier.weight(1f), size = shotText(47f), bold = true)
                ShotButton(Icons.Gear, "Settings", 54f) { settings = true }
            }
            if (ranges.isNotEmpty()) {
                RangeCards(ranges, range, fromStart = kind == SmartList.MOST) {
                    range = it
                    selection.clear()
                }
            }
            val total = remember(own) { own?.sumOf { it.durationMs } ?: 0L }
            if (kind == SmartList.MOST) {
                Row(Modifier.fillMaxWidth().height(shot(153f)), verticalAlignment = Alignment.CenterVertically) {
                    Summary(own?.size ?: 0, total, Modifier.weight(1f))
                    ArtistsButton { artists = true }
                }
            } else {
                Summary(own?.size ?: 0, total, Modifier.fillMaxWidth().height(shot(if (ranges.isEmpty()) 93f else 109f)))
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            Row(
                Modifier.fillMaxWidth().height(shot(131f)),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShotButton(Icons.Shuffle, "Shuffle all", 68f) { Playback.shuffleAll(ids, kind.title) }
                if (sortable) ShotButton(Icons.Sort, "Sort", 69f) { sorting = true }
                ShotButton(Icons.MoreBox, "More", 73f) { menus.list = true }
            }
            val reveal = rememberReveal()
            Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal)) {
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
                                pointer.fade(song.id),
                                badge = if (kind == SmartList.MOST) picked?.plays?.get(song.path) else null,
                                selected = song.id in selection.ids,
                                picking = selection.active,
                                onMenu = { menus.row = song },
                                onLongClick = { selection.start(song.id) },
                            ) {
                                if (selection.active) {
                                    selection.toggle(song.id)
                                } else {
                                    Playback.play(ids, index, kind.title)
                                    onPlayer()
                                }
                            }
                        }
                    }
                    val byFile = sorted.choice / 2 == 1
                    val name = remember(shown, byFile) {
                        { i: Int ->
                            if (byFile) {
                                SortRules.sortName(SortTag.FILE_NAME, shown[i].fileName)
                            } else {
                                SortRules.sortName(SortTag.TITLE, shown[i].title)
                            }
                        }
                    }
                    Scrollbar(
                        listState,
                        shown.size,
                        reveal,
                        Modifier.align(Alignment.CenterEnd),
                        name.takeIf { sortable && sorted.choice / 2 <= 1 },
                    )
                }
            }
            if (state.message != null) {
                Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            if (TabSettings.playlistSearch) {
                SearchLine("Search in this list\u2026", 104f, list, ::matches, { FoundSong(it) }, { pointer.point(it.id) }, Modifier.fillMaxWidth())
            }
            bar()
        }
        SelectionLayer(selection, list.orEmpty(), onPlayer)
        MenuLayer(menus, selection, ids, onPlayer, onFolder)
        if (artists) {
            picked?.let { ArtistShare(ranges[range].name, it.songs, it.plays) { artists = false } }
        }
        if (sorting) SongSortBox(choice, setChoice) { sorting = false }
    }
    if (settings) {
        SettingsDialog(state, onPick = { picking = true }) { settings = false }
    }
    if (picking) FolderPicker { picking = false }
}
