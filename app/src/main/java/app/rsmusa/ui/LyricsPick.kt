package app.rsmusa.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.LyricLine

/** The bar above the words while lines are being picked. */
@Composable
fun PickBar(lines: List<LyricLine>, picked: Set<Int>, onPicked: (Set<Int>) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current

    /** The picked lines' words in song order, or null (and a word about it) when none are picked. */
    fun text(): String? {
        if (picked.isEmpty()) {
            Toast.makeText(context, "No lines selected", Toast.LENGTH_SHORT).show()
            return null
        }
        return picked.sorted().mapNotNull { lines.getOrNull(it)?.text }.joinToString("\n")
    }

    Row(Modifier.fillMaxWidth().height(shot(128f)), verticalAlignment = Alignment.CenterVertically) {
        Label("${picked.size}/${lines.size}", Modifier.padding(start = shot(44f)), size = shotText(36f), color = Grey)
        Spacer(Modifier.weight(1f))
        val button = Modifier.size(shot(127f))
        IconButton(Icons.SelectAll, "Select all", button, shot(52f)) { onPicked(lines.indices.toSet()) }
        IconButton(Icons.Deselect, "Deselect all", button, shot(52f)) { onPicked(emptySet()) }
        IconButton(Icons.Copy, "Copy", button, shot(48f)) { text()?.let { copy(context, it) } }
        IconButton(Icons.Share, "Share", button, shot(48f)) { text()?.let { send(context, it) } }
        IconButton(Icons.RepeatQueue, "A-B repeat", button, shot(52f)) { later(context) }
        IconButton(Icons.Close, "Stop selecting", button, shot(48f), onClick = onClose)
    }
}

/** A line with its box; a press anywhere on it picks or unpicks. */
@Composable
fun PickRow(on: Boolean, onToggle: () -> Unit, line: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(shot(6f))
        val look = if (on) Modifier.background(Green, shape) else Modifier.border(shot(5f), Grey, shape)
        Box(
            Modifier.padding(start = shot(20f)).size(shot(48f)).then(look),
            contentAlignment = Alignment.Center,
        ) {
            if (on) Image(Icons.Check, "Selected", Modifier.size(shot(44f)), colorFilter = ColorFilter.tint(Color.Black))
        }
        Box(Modifier.weight(1f)) { line() }
    }
}

private fun copy(context: Context, text: String) {
    // Android itself shows that something was copied.
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("Lyrics", text))
}

private fun send(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent.createChooser(send, "Share"))
    } catch (e: RuntimeException) {
        Toast.makeText(context, "Could not share", Toast.LENGTH_SHORT).show()
    }
}
