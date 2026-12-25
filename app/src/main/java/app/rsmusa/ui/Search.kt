package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.TextUnit
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whether [query] is part of the song's title, album or artist. */
fun matches(song: Song, query: String): Boolean =
    song.title.contains(query, ignoreCase = true) ||
        song.album.contains(query, ignoreCase = true) ||
        song.artist.contains(query, ignoreCase = true)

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
    BasicTextField(
        query,
        onQuery,
        modifier,
        textStyle = TextStyle(color = Color.White, fontSize = size),
        singleLine = true,
        cursorBrush = SolidColor(Green),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            focus.clearFocus()
            onSearch()
        }),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Label(hint, color = Grey, size = size)
                field()
            }
        },
    )
}

/** The search line of a list. Back empties it before anything else happens. */
@Composable
fun SearchLine(query: String, onQuery: (String) -> Unit, hint: String, height: Float, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    BackHandler(enabled = query.isNotEmpty()) {
        focus.clearFocus()
        onQuery("")
    }
    Row(
        modifier.height(shot(height)).padding(start = shot(41f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Icons.Search, "Search", Modifier.size(shot(53f)), alpha = 0.7f)
        Spacer(Modifier.width(shot(33f)))
        SearchField(query, onQuery, hint, shotText(38f), Modifier.weight(1f))
        if (query.isNotEmpty()) {
            ShotButton(Icons.Cancel, "Clear search", 48f) { onQuery("") }
        }
    }
}
