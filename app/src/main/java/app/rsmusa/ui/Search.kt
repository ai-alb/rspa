package app.rsmusa.ui

import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whether [query] is part of the song's title, album or artist. */
fun matches(song: Song, query: String): Boolean =
    song.title.contains(query, ignoreCase = true) ||
        song.album.contains(query, ignoreCase = true) ||
        song.artist.contains(query, ignoreCase = true) ||
        SongNames.files && song.fileName.contains(query, ignoreCase = true)

/** [list] cut down to what [match]es [query], off the main thread. All of it for a blank query. */
@Composable
fun <T> rememberFound(list: List<T>?, query: String, match: (T, String) -> Boolean): List<T>? {
    val found by produceState(list, list, query) {
        value = if (query.isBlank() || list == null) {
            list
        } else {
            withContext(Dispatchers.Default) { list.filter { match(it, query.trim()) } }
        }
    }
    return if (query.isBlank()) list else found
}

/** A one line text field with a hint in it while it is empty. */
@Composable
fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    hint: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    val text = remember { TextFieldState(query) }
    // The words last passed between the field and [query]: any other [query] was set from outside.
    var passed by remember { mutableStateOf(query) }
    val report by rememberUpdatedState(onQuery)
    // Right after composing, so that typing cannot slip in between and be overwritten.
    SideEffect {
        if (query != passed) {
            passed = query
            text.setTextAndPlaceCursorAtEnd(query)
        }
    }
    LaunchedEffect(text) {
        snapshotFlow { text.text.toString() }.collect {
            if (it != passed) {
                passed = it
                report(it)
            }
        }
    }
    BasicTextField(
        state = text,
        modifier = modifier,
        textStyle = TextStyle(color = Color.White, fontSize = size),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(Green),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = {
            focus.clearFocus()
            onSearch()
        },
        decorator = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Label(hint, color = Grey, size = size)
                field()
            }
        },
    )
}

/**
 * The search line of a list. A tap on it opens a floating box; what is typed there is looked for
 * in [items] and the matches show in the box, each drawn by [row]. A tap on one closes the box and
 * hands it to [onPick]. The list behind stays as it is.
 */
@Composable
fun <T : Any> SearchLine(
    hint: String,
    height: Float,
    items: List<T>?,
    match: (T, String) -> Boolean,
    row: @Composable (T) -> Unit,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var typing by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier
            .height(shot(height))
            .clickable(onClickLabel = "Search") { typing = true }
            .padding(start = shot(41f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Icons.Search, null, Modifier.size(shot(53f)), alpha = 0.7f)
        Spacer(Modifier.width(shot(33f)))
        Label(hint, color = Grey, size = shotText(38f))
    }
    if (typing) {
        SearchBox(hint, items, match, row, onPick = {
            typing = false
            onPick(it)
        }) { typing = false }
    }
}

/**
 * The box to type in, over the dimmed list, in the middle of what the keyboard leaves free; it
 * grows with the matches. Back or a tap outside closes it.
 */
@Composable
private fun <T : Any> SearchBox(
    hint: String,
    items: List<T>?,
    match: (T, String) -> Boolean,
    row: @Composable (T) -> Unit,
    onPick: (T) -> Unit,
    onClose: () -> Unit,
) {
    // Measured here: inside the dialog the window is the dialog's own.
    val width = shot(938f)
    val height = shot(117f)
    val corner = shot(20f)
    val side = shot(51f)
    val left = shot(56f)
    val icon = shot(39f)
    val gap = shot(51f)
    val line = shot(4f)
    val lift = shot(6f)
    val size = shotText(46f)
    val around = shot(44f)
    val bar = shot(10f)
    val barEnd = shot(41f)
    var query by rememberSaveable { mutableStateOf("") }
    val found by produceState(emptyList<T>(), items, query) {
        val words = query.trim()
        value = if (words.isEmpty() || items == null) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) { items.filter { match(it, words) } }
        }
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val cursor = remember { FocusRequester() }
        val list = rememberLazyListState()
        LaunchedEffect(Unit) { cursor.requestFocus() }
        LaunchedEffect(found) { list.scrollToItem(0) }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onClose() } }
                .safeDrawingPadding()
                .padding(vertical = around),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(width)
                    .clip(RoundedCornerShape(corner))
                    .background(Panel)
                    // A tap on the box itself must not close it.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Row(
                    Modifier.fillMaxWidth().height(height).padding(start = left, end = side),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(Icons.Search, null, Modifier.size(icon), alpha = 0.7f)
                    Spacer(Modifier.width(gap))
                    // The line runs under the icon too.
                    val back = left + icon + gap - side
                    val underline = Modifier.drawBehind {
                        val y = this.size.height + lift.toPx()
                        drawLine(Green, Offset(-back.toPx(), y), Offset(this.size.width, y), line.toPx())
                    }
                    SearchField(query, { query = it }, hint, size, Modifier.weight(1f).then(underline).focusRequester(cursor))
                }
                if (query.isNotBlank() && found.isNotEmpty()) {
                    LazyColumn(
                        Modifier.weight(1f, fill = false).fillMaxWidth().drawWithContent {
                            drawContent()
                            val all = list.layoutInfo.totalItemsCount
                            val seen = list.layoutInfo.visibleItemsInfo.size
                            if (seen in 1 until all) {
                                drawRect(
                                    Grey.copy(alpha = 0.6f),
                                    topLeft = Offset(
                                        this.size.width - barEnd.toPx(),
                                        this.size.height * list.firstVisibleItemIndex / all,
                                    ),
                                    size = Size(bar.toPx(), this.size.height * seen / all),
                                )
                            }
                        },
                        state = list,
                    ) {
                        items(found.size) { index ->
                            val item = found[index]
                            Box(Modifier.clickable { onPick(item) }) { row(item) }
                        }
                    }
                }
            }
        }
    }
}
