package app.rsmusa.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.LyricLine
import app.rsmusa.data.LyricsTl
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** `LLM copy` and `LLM paste`, for timed words. */
@Composable
fun LyricsTlBar(song: Song, lines: List<LyricLine>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    val clipboard = { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton("LLM copy") {
            val text = LyricsTl.request(song.path, song.title, song.artist, lines)
            clipboard().setPrimaryClip(ClipData.newPlainText("lyrics", text))
            say("Copied ${LyricsTl.usable(lines).size} lines with the prompt. Paste into your LLM, copy its answer, press LLM paste")
        }
        TextButton("LLM paste") {
            val text = clipboard().primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (text.isBlank()) {
                say("Nothing to paste. Copy the answer of the LLM first")
                return@TextButton
            }
            scope.launch {
                val result = withContext(Dispatchers.IO) { LyricsTl.apply(song.path, lines, text) }
                say(result.message)
                if (result.saved) lyricsSaves++
            }
        }
    }
}

@Composable
private fun TextButton(name: String, onClick: () -> Unit) {
    Label(
        name,
        Modifier.clickable(onClick = onClick).padding(horizontal = shot(36f), vertical = shot(20f)),
        color = Green,
        size = shotText(34f),
    )
}
