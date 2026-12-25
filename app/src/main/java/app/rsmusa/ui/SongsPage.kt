package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Art
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.Songs
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SHORTEST = 10
private val Line = Color(0xFF2E2E2E)
private val HeldHandle = Color(0xFF00FF66)

@Composable
fun SongsPage(state: PlayState, onBack: () -> Unit, bar: @Composable () -> Unit) {
    val context = LocalContext.current
    val songs by Library.songs.collectAsStateWithLifecycle()
    var settings by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val ids = remember(songs) {
        val list = songs?.list.orEmpty()
        LongArray(list.size) { list[it].id }
    }
    val listState = rememberLazyListState()

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().height(shot(136f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShotButton(Icons.Back, "Back", 80f, onBack)
            Label("All songs", Modifier.weight(1f), size = shotText(47f), bold = true)
            ShotButton(Icons.Gear, "Settings", 54f) { settings = true }
        }
        Summary(songs)
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(Line))
        Row(
            Modifier.fillMaxWidth().height(shot(141f)).padding(bottom = shot(10f)),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShotButton(Icons.Shuffle, "Shuffle all", 68f) { Playback.shuffleAll(ids) }
            ShotButton(Icons.Sort, "Sort", 69f) { later(context) }
            ShotButton(Icons.MoreBox, "More", 73f) { later(context) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = songs?.list
            if (list == null || list.isEmpty()) {
                Label(
                    when {
                        list == null -> "Loading\u2026"
                        songs?.folders?.isEmpty() == true -> "No folder chosen. Pick folders in settings."
                        else -> "No songs found"
                    },
                    Modifier.align(Alignment.Center),
                    color = Grey,
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(list.size, key = { list[it].id }) { index ->
                        SongRow(list[index]) { Playback.play(ids, index) }
                    }
                }
                Scrollbar(listState, list.size, Modifier.align(Alignment.CenterEnd))
            }
        }
        if (state.message != null) {
            Label(state.message, Modifier.padding(horizontal = 16.dp), color = Color(0xFFFF8080), lines = 2)
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(Line))
        Row(
            Modifier.fillMaxWidth().height(shot(104f)).clickable { later(context) }.padding(start = shot(41f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(Icons.Search, "Search", Modifier.size(shot(53f)), alpha = 0.7f)
            Spacer(Modifier.width(shot(33f)))
            Label("Search in this list\u2026", color = Grey, size = shotText(38f))
        }
        bar()
    }
    if (settings) {
        SettingsDialog(state, songs, onPick = { picking = true }) { settings = false }
    }
    if (picking) songs?.let { library -> FolderPicker(library) { picking = false } }
}

/** A tappable icon in a cell as wide as the screenshot's icon spacing. */
@Composable
private fun ShotButton(icon: ImageVector, name: String, size: Float, onClick: () -> Unit) {
    Box(
        Modifier.width(shot(131f)).height(shot(131f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, name, Modifier.size(shot(size)))
    }
}

@Composable
private fun Summary(songs: Songs?) {
    Row(
        Modifier.fillMaxWidth().height(shot(93f)).padding(start = shot(39f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label("${songs?.list?.size ?: 0} songs", color = Grey, size = shotText(37f))
        Spacer(Modifier.width(shot(33f)))
        Image(Icons.Stopwatch, "Total time", Modifier.size(shot(37f)), alpha = 0.7f)
        Spacer(Modifier.width(shot(9f)))
        Label(time(songs?.totalMs ?: 0), color = Grey, size = shotText(37f))
    }
}

@Composable
private fun SongRow(song: Song, onClick: () -> Unit) {
    val context = LocalContext.current
    val coverSize = shot(131f)
    val px = with(LocalDensity.current) { coverSize.roundToPx() }
    val art by produceState(Art.cached(song) to Art.missing(song), song.id, song.modified) {
        val found = Art.thumbnail(context, song, px)
        value = found to (found == null)
    }
    val (cover, missing) = art
    val small = shotText(33f)
    val smallLine = shotText(42f)
    Row(
        Modifier
            .fillMaxWidth()
            .height(shot(195f))
            .clickable(onClick = onClick)
            .padding(start = shot(26f), end = shot(40f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(coverSize).background(Panel)) {
            if (cover != null) {
                Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (missing) {
                NoArt()
            }
        }
        Column(Modifier.weight(1f).padding(start = shot(27f))) {
            Label(song.title, size = shotText(42f), lineHeight = shotText(50f))
            Label(song.artist, size = small, lineHeight = smallLine)
            Row {
                Label(song.album, Modifier.weight(1f), size = small, lineHeight = smallLine)
                Label(
                    time(song.durationMs),
                    Modifier.padding(start = shot(20f)),
                    size = small,
                    lineHeight = smallLine,
                )
            }
        }
        // The cell is wider than its place, so that the icon centre sits where the screenshot has it.
        Box(
            Modifier.width(shot(131f)).height(shot(131f)).clickable { later(context) },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Image(Icons.MoreBox, "Song menu", Modifier.padding(end = shot(16f)).size(shot(73f)))
        }
    }
}

/** The draggable handle at the right edge, for moving through a long list. */
@Composable
private fun Scrollbar(listState: LazyListState, count: Int, modifier: Modifier) {
    var height by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val length = shot(111f)
    val thumb = with(LocalDensity.current) { length.toPx() }
    Box(
        modifier
            .fillMaxHeight()
            .width(shot(44f))
            .onSizeChanged { height = it.height }
            .pointerInput(count) {
                fun move(y: Float) {
                    val track = (size.height - thumb).coerceAtLeast(1f)
                    val fraction = ((y - thumb / 2) / track).coerceIn(0f, 1f)
                    listState.requestScrollToItem((fraction * (count - 1)).toInt())
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    held = true
                    try {
                        val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (start != null) {
                            move(start.position.y)
                            verticalDrag(start.id) {
                                move(it.position.y)
                                it.consume()
                            }
                        }
                    } finally {
                        held = false
                    }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .offset {
                    val last = (count - listState.layoutInfo.visibleItemsInfo.size).coerceAtLeast(1)
                    val fraction = (listState.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
                    IntOffset(0, (fraction * (height - thumb)).toInt())
                }
                .width(shot(21f))
                .height(length)
                .background(if (held) HeldHandle else Color(0xFF555555), RoundedCornerShape(shot(11f))),
        )
    }
}

@Composable
private fun SettingsDialog(state: PlayState, library: Songs?, onPick: () -> Unit, onClose: () -> Unit) {
    val songs = library?.list.orEmpty()
    val timings by Library.timings.collectAsStateWithLifecycle()
    val shortest by produceState(emptyList<Song>(), songs) {
        value = withContext(Dispatchers.Default) { songs.sortedBy { it.durationMs }.take(SHORTEST) }
    }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Panel, RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Label("Music folders", size = 16.sp, bold = true)
            val only = library?.folders != null
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice("All folders", !only) { Library.chooseFolders(false, Library.chosenFolders) }
                Choice("Chosen folders", only) {
                    Library.chooseFolders(true, Library.chosenFolders)
                    onPick()
                }
            }
            Label("Audio offload", size = 16.sp, bold = true)
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice("Offload on", state.offload) { Playback.setOffload(true) }
                Choice("Offload off", !state.offload) { Playback.setOffload(false) }
            }
            Label("Timings", Modifier.padding(top = 10.dp), size = 16.sp, bold = true)
            Label("Saved library load: ${timings.loadMs} ms", color = Grey)
            Label("File list: ${timings.listMs} ms", color = Grey)
            Label("Tags read: ${timings.tagged} of ${timings.toTag} in ${timings.tagMs} ms", color = Grey)
            timings.error?.let { Label("Scan failed: $it", color = Color(0xFFFF8080), lines = 4) }
            LogSection()
            Label("Shortest files", Modifier.padding(top = 20.dp), size = 16.sp, bold = true)
            for (song in shortest) {
                Label(
                    "${time(song.durationMs)}  ${song.path.removePrefix("/storage/emulated/0/")}",
                    Modifier.padding(top = 6.dp),
                    color = Grey,
                    lines = 4,
                )
            }
        }
    }
}

@Composable
fun Choice(name: String, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (chosen) Green else Color(0xFF333333), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Label(name, color = if (chosen) Color.Black else Color.White)
    }
}
