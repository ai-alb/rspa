package app.rsmusa.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback

private const val HISTORY = "search_history"
private const val KEPT = 20
private val Remove = ColorFilter.tint(Color(0xFFE53935))

/** Search over the whole library, with the words searched before. [shown] is true once the page is in view. */
@Composable
fun SearchPage(
    state: PlayState,
    shown: Boolean,
    onBack: () -> Unit,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val songs by Library.songs.collectAsStateWithLifecycle()
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var history by remember {
        mutableStateOf(prefs.getString(HISTORY, "").orEmpty().split('\n').filter { it.isNotEmpty() })
    }
    var query by rememberSaveable { mutableStateOf("") }
    val found = rememberFound(songs?.list, query, ::matches)
    val list = if (query.isBlank()) emptyList() else found.orEmpty()
    val ids = remember(list) { idsOf(list) }
    val listState = rememberLazyListState()
    val selection = selectionOf("search")
    val menus = remember { Menus() }
    menus.queueName = "Search: ${query.trim()}"
    val field = remember { FocusRequester() }

    fun keep(words: List<String>) {
        history = words
        prefs.edit().putString(HISTORY, words.joinToString("\n")).apply()
    }
    fun keepQuery() {
        val word = query.trim()
        if (word.isNotEmpty()) keep((listOf(word) + history.filter { it != word }).take(KEPT))
    }

    LaunchedEffect(shown) { if (shown && query.isEmpty()) field.requestFocus() }
    // To the top for new words only: a delete or a rescan keeps the place.
    var scrolledFor by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(list) {
        if (list.isNotEmpty() && scrolledFor != query) {
            listState.scrollToItem(0)
            scrolledFor = query
        }
    }

    Box(Modifier.fillMaxSize()) {
        // The strip behind the status bar has the colour of the search box under it.
        val top = WindowInsets.safeDrawing.getTop(LocalDensity.current)
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .drawBehind { drawRect(Panel, size = Size(size.width, top.toFloat())) }
                .safeDrawingPadding(),
        ) {
            Row(
                Modifier.fillMaxWidth().height(shot(136f)).background(Panel),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShotButton(Icons.Back, "Back", 80f, onBack)
                Column(Modifier.weight(1f).padding(end = shot(10f))) {
                    SearchField(
                        query,
                        { query = it },
                        "Search by title, album, artist",
                        shotText(47f),
                        Modifier.fillMaxWidth().padding(bottom = shot(14f)).focusRequester(field),
                        onSearch = { keepQuery() },
                    )
                    Box(Modifier.fillMaxWidth().height(shot(4f)).background(Green))
                }
                if (query.isNotEmpty()) ShotButton(Icons.Cancel, "Clear search", 48f) { query = "" }
            }
            val reveal = rememberReveal()
            Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal)) {
                if (query.isBlank()) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(history.size, key = { history[it] }) { index ->
                            val word = history[index]
                            Row(
                                Modifier.fillMaxWidth().height(shot(127f)).clickable { query = word }
                                    .padding(start = shot(24f)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(Icons.History, null, Modifier.size(shot(56f)), alpha = 0.75f)
                                Label(word, Modifier.weight(1f).padding(start = shot(46f)), size = shotText(42f))
                                TipBox("Remove", { keep(history - word) }, Modifier.size(shot(127f))) {
                                    Image(Icons.Close, "Remove", Modifier.size(shot(48f)), colorFilter = Remove)
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
                        }
                    }
                } else if (list.isEmpty()) {
                    Label("No songs found", Modifier.align(Alignment.Center), color = Grey)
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
                                    keepQuery()
                                    Playback.play(ids, index, "Search: ${query.trim()}")
                                    onPlayer()
                                }
                            }
                        }
                    }
                    Scrollbar(listState, list.size, reveal, Modifier.align(Alignment.CenterEnd))
                }
            }
            if (state.message != null) {
                Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
            }
            if (query.isBlank() && history.isNotEmpty()) {
                val shape = RoundedCornerShape(shot(10f))
                Box(
                    Modifier
                        .padding(shot(22f))
                        .border(shot(3f), RowLine, shape)
                        .clickable { keep(emptyList()) }
                        .padding(horizontal = shot(42f), vertical = shot(32f)),
                ) {
                    Label("CLEAR SEARCH HISTORY", color = Green, size = shotText(36f), bold = true)
                }
            }
            bar()
        }
        SelectionLayer(selection, list, onPlayer)
        MenuLayer(menus, selection, ids, onPlayer, onFolder)
    }
}
