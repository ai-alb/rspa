package app.rsmusa.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import app.rsmusa.play.PlaybackService

private enum class Open { MENU, SLEEP, SCAN, SETTINGS, FOLDERS }

/** The bottom bar's menu and the boxes opened from it. [onClose] is called when all are closed. */
@Composable
fun AppMenu(state: PlayState, onClose: () -> Unit) {
    val library by Library.songs.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(Open.MENU) }
    when (open) {
        Open.MENU -> MenuList(
            state,
            onSleep = { open = Open.SLEEP },
            onScan = { open = Open.SCAN },
            onSettings = { open = Open.SETTINGS },
            onClose = onClose,
        )
        Open.SLEEP -> SleepBox(onClose)
        Open.SCAN -> ScanBox(onSettings = { open = Open.SETTINGS }, onClose)
        Open.SETTINGS -> SettingsDialog(state, library, onPick = { open = Open.FOLDERS }, onClose = onClose)
        Open.FOLDERS -> library?.let { songs -> FolderPicker(songs, onClose) }
    }
}

@Composable
private fun MenuList(
    state: PlayState,
    onSleep: () -> Unit,
    onScan: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val soon = { later(context) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    // Just over the bottom bar and its line.
                    .padding(bottom = shot(142f) + 2.dp)
                    .width(shot(520f))
                    .background(Sheet, RoundedCornerShape(shot(12f)))
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(vertical = shot(20f)),
            ) {
                val start = 54f
                MenuItem(Icons.Sleep, "Sleep timer", start, onSleep)
                MenuItem(Icons.Scan, "Scan", start, onScan)
                MenuItem(Icons.Gear, "Settings", start, onSettings)
                MenuItem(Icons.InfoFull, "Help and info", start, soon)
                MenuItem(Icons.Power, "Close app", start) {
                    onClose()
                    if (state.playing) Playback.toggle()
                    context.stopService(Intent(context, PlaybackService::class.java))
                    activity?.finishAndRemoveTask()
                }
            }
        }
    }
}

/** Looks for new and removed files, and says how many songs the library holds. */
@Composable
private fun ScanBox(onSettings: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val library by Library.songs.collectAsStateWithLifecycle()
    val total = library?.all?.size ?: 0
    val shown = library?.list?.size ?: 0
    Popup(onClose) {
        Row(
            Modifier.fillMaxWidth().padding(start = shot(63f), end = shot(32f), top = shot(32f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label("Scan", Modifier.weight(1f), size = shotText(52f), bold = true)
            ShotButton(Icons.Gear, "Settings", 54f, onSettings)
        }
        Box(
            Modifier
                .padding(horizontal = shot(63f), vertical = shot(20f))
                .fillMaxWidth()
                .height(shot(155f))
                .background(Green, RoundedCornerShape(shot(12f)))
                .clickable {
                    Library.rescan()
                    Toast.makeText(context, "Scanning", Toast.LENGTH_SHORT).show()
                },
            contentAlignment = Alignment.Center,
        ) {
            Label("SCAN NOW", color = Color.Black, size = shotText(38f), bold = true)
        }
        ScanLine("Advanced scan") { later(context) }
        Box(Modifier.height(shot(30f)))
        ScanLine("Total songs in library: $total")
        ScanLine("Total accessible songs in library: $shown")
        ScanLine("Excluded or missing: ${total - shown}") { later(context) }
        val folders = library?.folders?.size?.toString() ?: "All"
        ScanLine("Folders to scan: $folders", onSettings)
        Box(Modifier.fillMaxWidth().height(shot(150f)), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.clickable(onClick = onClose).padding(horizontal = shot(52f), vertical = shot(30f))) {
                Label("CLOSE", color = Green, size = shotText(38f), bold = true)
            }
        }
    }
}

/** One line of the scan box, underlined when it can be tapped. */
@Composable
private fun ScanLine(text: String, onClick: (() -> Unit)? = null) {
    val row = Modifier.fillMaxWidth().height(shot(84f))
    Box(
        (if (onClick == null) row else row.clickable(onClick = onClick)).padding(horizontal = shot(74f)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Label(
            text,
            color = Grey,
            size = shotText(38f),
            decoration = if (onClick == null) null else TextDecoration.Underline,
        )
    }
}
