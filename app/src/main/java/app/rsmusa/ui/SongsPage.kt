package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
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

val RowLine = Color(0xFF2E2E2E)
private val HeldHandle = Color(0xFF00FF66)
private val Selected = Color(0xFF205032)
private val PickedInQueue = Color(0xFF0A1B11)
private val PressedRow = Color(0xFF1A3F27)

@Composable
fun SongsPage(
    state: PlayState,
    onBack: () -> Unit,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val songs by Library.songs.collectAsStateWithLifecycle()
    var settings by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sorting by remember { mutableStateOf(false) }
    val (choice, setChoice) = rememberSortChoice("sort_all")
    val sorted = rememberSorted("all", songs?.list, choice)
    val list = rememberFound(sorted.list, query, ::matches)
    val ids = remember(list) { idsOf(list) }
    // A new order starts at its top.
    val listState = rememberSaveable(sorted.choice, saver = LazyListState.Saver) { LazyListState() }
    LaunchedEffect(list) { if (query.isNotBlank()) listState.scrollToItem(0) }
    val selection = selectionOf("songs")
    val menus = remember { Menus() }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().height(shot(136f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShotButton(Icons.Back, "Back", 80f, onBack)
            Label("All songs", Modifier.weight(1f), size = shotText(47f), bold = true)
            ShotButton(Icons.Gear, "Settings", 54f) { settings = true }
        }
        Summary(songs?.list?.size ?: 0, songs?.totalMs ?: 0)
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        Row(
            Modifier.fillMaxWidth().height(shot(141f)).padding(bottom = shot(10f)),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShotButton(Icons.Shuffle, "Shuffle all", 68f) { Playback.shuffleAll(ids) }
            ShotButton(Icons.Sort, "Sort", 69f) { sorting = true }
            ShotButton(Icons.MoreBox, "More", 73f) { menus.list = true }
        }
        val reveal = rememberReveal()
        Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal)) {
            if (list == null || list.isEmpty()) {
                Label(
                    when {
                        list == null -> "Loading\u2026"
                        query.isBlank() && songs?.folders?.isEmpty() == true -> "No folder chosen. Pick folders in settings."
                        else -> "No songs found"
                    },
                    Modifier.align(Alignment.Center),
                    color = Grey,
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = selectionSpace(selection)),
                ) {
                    items(list.size, key = { list[it].id }) { index ->
                        val song = list[index]
                        SongRow(
                            song,
                            selected = song.id in selection.ids,
                            picking = selection.active,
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
                val byFile = sorted.choice / 2 == 1
                val name = remember(list, byFile) { { i: Int -> if (byFile) list[i].fileName else list[i].title } }
                Scrollbar(listState, list.size, reveal, Modifier.align(Alignment.CenterEnd), name.takeIf { sorted.choice / 2 <= 1 })
            }
        }
        if (state.message != null) {
            Label(state.message, Modifier.padding(horizontal = 16.dp), color = Color(0xFFFF8080), lines = 2)
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        SearchLine(query, { query = it }, "Search in this list\u2026", 104f, Modifier.fillMaxWidth())
        bar()
    }
    SelectionLayer(selection, list.orEmpty(), onPlayer)
    MenuLayer(menus, selection, ids, onPlayer, onFolder)
    if (sorting) SortBox("Sort songs by\u2026", SONG_SORTS, choice, setChoice) { sorting = false }
    }
    if (settings) {
        SettingsDialog(state, songs, onPick = { picking = true }) { settings = false }
    }
    if (picking) songs?.let { library -> FolderPicker(library) { picking = false } }
}

fun idsOf(list: List<Song>?): LongArray = LongArray(list?.size ?: 0) { list?.get(it)?.id ?: 0L }

/** A tappable icon in a cell as wide as the screenshot's icon spacing. */
@Composable
fun ShotButton(icon: ImageVector, name: String, size: Float, onClick: () -> Unit) {
    TipBox(name, onClick, Modifier.width(shot(131f)).height(shot(131f))) {
        Image(icon, name, Modifier.size(shot(size)))
    }
}

/** The count and total time over a list. */
@Composable
fun Summary(count: Int, totalMs: Long, modifier: Modifier = Modifier.fillMaxWidth().height(shot(93f))) {
    Row(
        modifier.padding(start = shot(39f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label("$count songs", color = Grey, size = shotText(37f))
        Spacer(Modifier.width(shot(33f)))
        Image(Icons.Stopwatch, "Total time", Modifier.size(shot(37f)), alpha = 0.7f)
        Spacer(Modifier.width(shot(9f)))
        Label(time(totalMs), color = Grey, size = shotText(37f))
    }
}

@Composable
fun SongRow(
    song: Song,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    /** True while songs are being picked in this list: every cover is dimmed and boxed. */
    picking: Boolean = false,
    /** The queue's look: the fill is a rounded box inside the row. */
    boxed: Boolean = false,
    /** Colour of the words and the menu icon when they are not white. */
    tint: Color? = null,
    start: Float = 26f,
    end: Float = 40f,
    /** Room at the right that the selected green leaves free, for the scroll handle. */
    gap: Float = 44f,
    /** A number shown over the duration: how often the song was played. */
    badge: Int? = null,
    onMenu: () -> Unit,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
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
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val fill = when {
        pressed -> PressedRow
        !selected -> null
        boxed -> PickedInQueue
        else -> Selected
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(shot(195f))
            .then(if (fill != null) Modifier.rowBack(fill, boxed, shot(gap)) else Modifier)
            .combinedClickable(
                interactionSource = press,
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(start = shot(start), end = shot(end)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(coverSize).background(Panel)) {
            if (cover != null) {
                Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (missing) {
                NoArt()
            }
            if (picking) {
                PickBox(Modifier.fillMaxSize())
            }
            if (selected) {
                PickedMark(Modifier.fillMaxSize())
            }
        }
        Box(Modifier.weight(1f).padding(start = shot(27f))) {
            Column {
                val words = tint ?: Color.White
                Label(
                    song.shownTitle,
                    Modifier.padding(end = if (badge == null) 0.dp else shot(90f)),
                    size = shotText(42f),
                    color = words,
                    bold = tint != null,
                    lineHeight = shotText(50f),
                )
                Label(song.artist, size = small, color = words, lineHeight = smallLine)
                Row {
                    Label(song.album, Modifier.weight(1f), size = small, color = words, lineHeight = smallLine)
                    Label(
                        time(song.durationMs),
                        Modifier.padding(start = shot(20f)),
                        size = small,
                        color = words,
                        lineHeight = smallLine,
                    )
                }
            }
            if (badge != null) PlayBadge(badge, Modifier.align(Alignment.TopEnd))
        }
        // The cell is wider than its place, so that the icon centre sits where the screenshot has it.
        TipBox("Song menu", onMenu, Modifier.width(shot(131f)).height(shot(131f)), Alignment.CenterEnd) {
            Image(
                Icons.MoreBox,
                "Song menu",
                Modifier.padding(end = shot(16f)).size(shot(73f)),
                colorFilter = tint?.let { ColorFilter.tint(it) },
            )
        }
    }
}

@Composable
private fun PlayBadge(plays: Int, modifier: Modifier) {
    Box(
        modifier.height(shot(65f)).widthIn(min = shot(50f)).background(Green).padding(horizontal = shot(16f)),
        contentAlignment = Alignment.Center,
    ) {
        Label(plays.toString(), size = shotText(32f), color = Color(0xFF102418), bold = true)
    }
}

/** The fill behind a picked or pressed row. */
private fun Modifier.rowBack(color: Color, boxed: Boolean, gap: Dp): Modifier = drawBehind {
    if (boxed) {
        // Pixels of the 1080 wide reference.
        val unit = size.width / 1080f
        drawRoundRect(
            color,
            topLeft = Offset(12f * unit, 0f),
            size = Size(size.width - (12f + 43f) * unit, size.height - 5f * unit),
            cornerRadius = CornerRadius(20f * unit),
        )
    } else {
        drawRect(color, size = Size(size.width - gap.toPx(), size.height))
    }
}

/** The draggable handle at the right edge, for moving through a long list. */
@Composable
fun Scrollbar(
    listState: LazyListState,
    count: Int,
    reveal: Reveal,
    modifier: Modifier,
    /** Names of the entries, when the list is in their order: the held handle then shows the letter. */
    name: ((Int) -> String)? = null,
    /** How far in from the right edge that letter's box sits, in screenshot pixels. */
    boxEnd: Float = 56f,
) {
    var height by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val length = shot(111f)
    val thumb = with(LocalDensity.current) { length.toPx() }
    val alpha = reveal.alpha()
    reveal.ShowWhileScrolling(listState) { held }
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
                    reveal.press()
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
                        reveal.lift()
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
                .graphicsLayer { this.alpha = alpha.value }
                .width(shot(21f))
                .height(length)
                .background(if (held) HeldHandle else Color(0xFF555555), RoundedCornerShape(shot(11f))),
        )
        if (held && name != null && count > 0) {
            val letter by remember(name, count) {
                derivedStateOf { initial(name(listState.firstVisibleItemIndex.coerceIn(0, count - 1))) }
            }
            LetterBox(
                letter,
                end = boxEnd,
                // The middle of the handle.
                fingerY = {
                    val last = (count - listState.layoutInfo.visibleItemsInfo.size).coerceAtLeast(1)
                    val fraction = (listState.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
                    fraction * (height - thumb) + thumb / 2
                },
                height = { height.toFloat() },
                // Wider than the handle's column, so it reaches out to the left of it.
                modifier = Modifier.align(Alignment.TopEnd).wrapContentSize(Alignment.TopEnd, unbounded = true),
            )
        }
    }
}

@Composable
fun SettingsDialog(state: PlayState, library: Songs?, onPick: () -> Unit, onClose: () -> Unit) {
    val timings by Library.timings.collectAsStateWithLifecycle()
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
            Label("Song names", size = 16.sp, bold = true)
            val context = LocalContext.current
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice("Title", !SongNames.files) { SongNames.show(context, false) }
                Choice("File name", SongNames.files) { SongNames.show(context, true) }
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
