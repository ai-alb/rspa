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
import androidx.compose.foundation.shape.RoundedCornerShape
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

private val Line = Color(0xFF2A2A2A)
private val HeldHandle = Color(0xFF1DB954)

@Composable
fun SongsPage(state: PlayState, onBack: () -> Unit, bar: @Composable () -> Unit) {
    val context = LocalContext.current
    val songs by Library.songs.collectAsStateWithLifecycle()
    var settings by remember { mutableStateOf(false) }
    val ids = remember(songs) {
        val list = songs?.list.orEmpty()
        LongArray(list.size) { list[it].id }
    }
    val listState = rememberLazyListState()

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(Icons.Back, "Back", tint = Color.White, onClick = onBack)
            Spacer(Modifier.width(6.dp))
            Label("All songs", Modifier.weight(1f), size = 18.sp, bold = true)
            IconButton(Icons.Gear, "Settings") { settings = true }
        }
        Summary(songs)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(Icons.Shuffle, "Shuffle all", tint = Color.White) { Playback.shuffleAll(ids) }
            Spacer(Modifier.width(6.dp))
            IconButton(Icons.Sort, "Sort", tint = Color.White) { later(context) }
            Spacer(Modifier.width(6.dp))
            IconButton(Icons.MoreBox, "More", tint = Color.White) { later(context) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = songs?.list
            if (list == null || list.isEmpty()) {
                Label(
                    if (list == null) "Loading\u2026" else "No songs found",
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
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(
            Modifier.fillMaxWidth().clickable { later(context) }.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(Icons.Search, "Search", Modifier.size(20.dp), alpha = 0.7f)
            Spacer(Modifier.width(16.dp))
            Label("Search in this list\u2026", color = Grey)
        }
        bar()
    }
    if (settings) SettingsDialog(state) { settings = false }
}

@Composable
private fun Summary(songs: Songs?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label("${songs?.list?.size ?: 0} songs", color = Grey)
        Spacer(Modifier.width(14.dp))
        Image(Icons.Stopwatch, "Total time", Modifier.size(14.dp), alpha = 0.7f)
        Spacer(Modifier.width(4.dp))
        Label(time(songs?.totalMs ?: 0), color = Grey)
    }
}

@Composable
private fun SongRow(song: Song, onClick: () -> Unit) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 50.dp.roundToPx() }
    val cover by produceState<Bitmap?>(Art.cached(song), song.id, song.albumId) {
        value = Art.thumbnail(context, song, px)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp).background(Panel)) {
            cover?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Label(song.title, size = 16.sp)
            Label(song.artist, size = 12.sp)
            Row {
                Label(song.album, Modifier.weight(1f), size = 12.sp)
                Label(time(song.durationMs), Modifier.padding(start = 8.dp), size = 12.sp)
            }
        }
        IconButton(Icons.MoreBox, "Song menu", tint = Color.White) { later(context) }
    }
}

/** The draggable handle at the right edge, for moving through a long list. */
@Composable
private fun Scrollbar(listState: LazyListState, count: Int, modifier: Modifier) {
    var height by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val thumb = with(LocalDensity.current) { 40.dp.toPx() }
    Box(
        modifier
            .fillMaxHeight()
            .width(16.dp)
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
                .width(7.dp)
                .height(40.dp)
                .background(if (held) HeldHandle else Color(0xFF555555), RoundedCornerShape(4.dp)),
        )
    }
}

@Composable
private fun SettingsDialog(state: PlayState, onClose: () -> Unit) {
    val timings by Library.timings.collectAsStateWithLifecycle()
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(20.dp),
        ) {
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
        }
    }
}

@Composable
private fun Choice(name: String, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (chosen) Green else Color(0xFF333333), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Label(name, color = if (chosen) Color.Black else Color.White)
    }
}
