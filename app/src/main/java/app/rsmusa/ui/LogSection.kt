package app.rsmusa.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.rsmusa.data.ErrorLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The error log in the settings: how big it is, and buttons to read, copy or empty it. */
@Composable
fun LogSection() {
    val context = LocalContext.current
    var cleared by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }
    val log by produceState("", cleared) {
        value = withContext(Dispatchers.IO) {
            if (cleared > 0) ErrorLog.clear()
            ErrorLog.read()
        }
    }
    Label("Error log", Modifier.padding(top = 20.dp), size = 16.sp, bold = true)
    Label(if (log.isEmpty()) "Empty" else "${log.length} characters", color = Grey)
    Row(Modifier.padding(top = 10.dp)) {
        LogButton("VIEW LOG", Color(0xFF333333)) { shown = true }
    }
    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LogButton("COPY LOG", Color(0xFF333333)) {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Error log", log))
        }
        LogButton("CLEAR LOG", Color(0xFFB3261E)) { cleared++ }
    }
    if (shown) {
        // A window of its own: the settings dialog scrolls and is too narrow to read a log in.
        Dialog(onDismissRequest = { shown = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            val text = log.trimEnd().ifEmpty { "Empty" }
            TextBox("Error log", text, "CLOSE", { shown = false }, atEnd = true)
        }
    }
}

@Composable
private fun LogButton(name: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .background(color, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Label(name)
    }
}
