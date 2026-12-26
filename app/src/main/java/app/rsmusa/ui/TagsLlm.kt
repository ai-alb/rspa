package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.Song
import app.rsmusa.data.TagLlm
import app.rsmusa.data.TagWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The paths of the songs last copied: answer lines are matched by number, so they must be the same
// ones. Kept on disk, as the app can be closed while the user is in the LLM's app.
private const val COPIED_TAGS = "tag_paths"

/** `LLM COPY` and `LLM PASTE` of the tag editor. [onPaste] gets the pasted answer. */
@Composable
fun TagLlmButtons(songs: List<Song>, onPaste: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        LlmButton("LLM COPY") {
            val wanted = songs.distinctBy { it.id }
            scope.launch {
                val tags = withContext(Dispatchers.IO) { wanted.map { TagWriter.read(it.path) } }
                val count = tags.count { it != null }
                if (count == 0) {
                    say("No songs to copy")
                } else {
                    llmPrefs(context).edit().putString(COPIED_TAGS, wanted.joinToString("\n") { it.path }).apply()
                    copyText(context, "tags", TagLlm.request(tags))
                    say("Copied the tags of $count songs with the prompt. Paste into your LLM, copy its answer, press LLM PASTE")
                }
            }
        }
        LlmButton("LLM PASTE") {
            val text = pastedText(context)
            when {
                text.isBlank() -> say("Nothing to paste. Copy the answer of the LLM first")
                TagLlm.isRequest(text) -> say("The clipboard still holds the copied text. Copy the answer of the LLM first")
                llmPrefs(context).getString(COPIED_TAGS, null)
                    .let { it != null && it != songs.distinctBy { s -> s.id }.joinToString("\n") { s -> s.path } } ->
                    say("These songs are not the ones that were copied. Press LLM COPY again for them")
                else -> onPaste(text)
            }
        }
    }
}

/** What the pasted answer would change. Only ticked songs are written, after "YES". */
@Composable
fun TagsLlm(songs: List<Song>, answer: String, onClose: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val rows = remember(answer) { mutableStateListOf<TagChange>() }
    val ticked = remember(answer) { mutableStateListOf<Long>() }
    var said by remember(answer) { mutableStateOf("Reading\u2026") }

    LaunchedEffect(answer) {
        val wanted = songs.distinctBy { it.id }
        val seen = HashSet<Int>()
        var skipped = 0
        val found = mutableListOf<TagChange>()
        for (line in TagLlm.parse(answer)) {
            val song = wanted.getOrNull(line.number - 1)
            if (song == null || !seen.add(line.number)) {
                skipped++
                continue
            }
            val own = withContext(Dispatchers.IO) { TagWriter.read(song.path) }
            if (own == null) {
                skipped++
                continue
            }
            val new = TagLlm.changes(own, line)
            if (new.isNotEmpty()) found.add(TagChange(song, own, new, line.sure))
        }
        rows.addAll(found)
        ticked.addAll(found.filter { it.sure }.map { it.song.id })
        val left = if (skipped > 0) ", $skipped lines of the answer skipped" else ""
        said = if (found.isEmpty()) {
            "Nothing to change in the pasted text$left. Expected lines like: 1 | Artist | Album | Title | Track | Year | Genre"
        } else {
            "${found.size} to change$left"
        }
    }

    TagReview("LLM tags", rows, ticked, { writeTicked(app, rows, ticked) }, onClose) {
        Label(said, Modifier.padding(horizontal = shot(50f), vertical = shot(25f)), size = shotText(36f), color = Grey, lines = 4)
    }
}
