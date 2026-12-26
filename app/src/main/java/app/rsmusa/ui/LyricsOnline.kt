package app.rsmusa.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import app.rsmusa.data.FoundLyrics
import app.rsmusa.data.LyricsAnswer
import app.rsmusa.data.LyricsSearch
import app.rsmusa.data.LyricsWant
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A box that looks for the words of [song] online; [onPick] gets the chosen text. */
@Composable
fun LyricsOnline(song: Song, onClose: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val artist = song.artist.takeIf { it != "<unknown>" }.orEmpty()
    val first = remember { listOf(song.title, artist).filter { it != "<unknown>" && it.isNotEmpty() }.joinToString(" ") }
    val words = rememberTextFieldState(first)
    var busy by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<LyricsAnswer?>(null) }

    // One request at a time, as the site asks.
    fun run() {
        val asked = words.text.toString().trim()
        if (busy || asked.isEmpty()) return
        busy = true
        val seconds = (song.durationMs / 1000).toInt()
        // Words typed by hand say what is wanted better than the song's own tags.
        val want = if (asked == first) LyricsWant(song.title, artist, seconds) else LyricsWant(asked, "", seconds)
        scope.launch {
            val version = withContext(Dispatchers.IO) {
                val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
                info.versionName.orEmpty()
            }
            answer = LyricsSearch.search(asked, want, version)
            busy = false
        }
    }

    LaunchedEffect(Unit) { run() }

    Popup(onClose) {
        Label(
            "Online lyrics",
            Modifier.padding(start = shot(50f), top = shot(40f), bottom = shot(30f)),
            size = shotText(48f),
            color = Green,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = shot(40f))
                .border(shot(3f), Color(0xFF5E5E5E), RoundedCornerShape(shot(14f))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                state = words,
                modifier = Modifier.weight(1f).padding(horizontal = shot(30f)),
                textStyle = TextStyle(color = Color.White, fontSize = shotText(42f)),
                cursorBrush = SolidColor(Green),
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { run() },
            )
            Box(
                Modifier.size(shot(110f)).clickable(onClickLabel = "Search", onClick = ::run),
                contentAlignment = Alignment.Center,
            ) {
                Image(Icons.Search, "Search", Modifier.size(shot(52f)), colorFilter = ColorFilter.tint(Green))
            }
        }
        val shown = answer
        val said = when {
            busy -> "Searching\u2026"
            shown != null && shown.found.isEmpty() -> shown.problem ?: "Nothing found"
            else -> null
        }
        if (said != null) {
            Label(
                said,
                Modifier.padding(horizontal = shot(50f), vertical = shot(36f)),
                size = shotText(40f),
                color = Grey,
                lines = 3,
            )
        } else if (shown != null) {
            // One site failed: say so above what the other one sent.
            shown.problem?.let {
                Label(
                    it,
                    Modifier.padding(start = shot(50f), end = shot(50f), top = shot(20f)),
                    size = shotText(34f),
                    color = Grey,
                    lines = 3,
                )
            }
            LazyColumn(Modifier.weight(1f, fill = false).padding(top = shot(20f))) {
                items(shown.found) { found -> Found(found) { onPick(found.text) } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CLOSE", onClose)
        }
    }
}

@Composable
private fun Found(found: FoundLyrics, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = shot(50f), vertical = shot(20f)),
    ) {
        Label(found.title, size = shotText(40f), bold = true)
        Label("${found.artist} \u00b7 ${found.album}", size = shotText(34f), color = Grey)
        Label(
            "${time(found.seconds * 1000L)} \u00b7 ${if (found.synced) "Synced" else "Plain"} \u00b7 ${found.source}",
            size = shotText(34f),
            color = if (found.synced) Green else Grey,
        )
    }
}
