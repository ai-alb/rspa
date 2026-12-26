package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
 * The search line of a list. A tap on it opens a floating box to type in; the line then shows the
 * words. Back empties it before anything else happens.
 */
@Composable
fun SearchLine(query: String, onQuery: (String) -> Unit, hint: String, height: Float, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    var typing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = query.isNotEmpty()) {
        focus.clearFocus()
        onQuery("")
    }
    Row(
        modifier.height(shot(height)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(onClickLabel = "Search") { typing = true }
                .padding(start = shot(41f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(Icons.Search, null, Modifier.size(shot(53f)), alpha = 0.7f)
            Spacer(Modifier.width(shot(33f)))
            Label(query.ifEmpty { hint }, color = if (query.isEmpty()) Grey else Color.White, size = shotText(38f))
        }
        if (query.isNotEmpty()) {
            ShotButton(Icons.Cancel, "Clear search", 48f) { onQuery("") }
        }
    }
    if (typing) SearchBox(query, onQuery, hint) { typing = false }
}

/**
 * The box to type in, over the dimmed list, in the middle of what the keyboard leaves free. The
 * list behind follows each letter. The keyboard's search key, Back or a tap outside closes it.
 */
@Composable
private fun SearchBox(query: String, onQuery: (String) -> Unit, hint: String, onClose: () -> Unit) {
    // Measured here: inside the dialog the window is the dialog's own.
    val width = shot(936f)
    val height = shot(117f)
    val corner = shot(20f)
    val side = shot(45f)
    val icon = shot(48f)
    val gap = shot(36f)
    val line = shot(4f)
    val lift = shot(8f)
    val size = shotText(42f)
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val cursor = remember { FocusRequester() }
        LaunchedEffect(Unit) { cursor.requestFocus() }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onClose() } }
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .size(width, height)
                    .clip(RoundedCornerShape(corner))
                    .background(Panel)
                    // A tap on the box itself must not close it.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(horizontal = side),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(Icons.Search, null, Modifier.size(icon), alpha = 0.7f)
                Spacer(Modifier.width(gap))
                val underline = Modifier.drawBehind {
                    val y = this.size.height + lift.toPx()
                    drawLine(Green, Offset(0f, y), Offset(this.size.width, y), line.toPx())
                }
                SearchField(
                    query,
                    onQuery,
                    hint,
                    size,
                    Modifier.weight(1f).then(underline).focusRequester(cursor),
                    onSearch = onClose,
                )
            }
        }
    }
}
