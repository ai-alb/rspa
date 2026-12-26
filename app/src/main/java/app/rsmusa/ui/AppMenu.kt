package app.rsmusa.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import app.rsmusa.data.ScanProgress
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import app.rsmusa.play.PlaybackService

private val ScanBar = Color(0xFF3A5F46)

private enum class Open { MENU, SLEEP, SCAN, SETTINGS, LIBRARY_SETTINGS, FOLDERS, EXCLUDED }

/** The tab bar's menu and the boxes opened from it. [onClose] is called when all are closed. */
@Composable
fun AppMenu(state: PlayState, onClose: () -> Unit) {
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
        Open.SCAN -> ScanBox(
            onSettings = { open = Open.LIBRARY_SETTINGS },
            onFolders = { open = Open.FOLDERS },
            onExcluded = { open = Open.EXCLUDED },
            onClose = onClose,
        )
        Open.SETTINGS -> MainSettings(state, SettingsAt.TOP, onClose = onClose)
        Open.LIBRARY_SETTINGS -> MainSettings(state, SettingsAt.LIBRARY, onClose = onClose)
        Open.FOLDERS -> FolderPicker(onClose = onClose)
        Open.EXCLUDED -> FolderPicker(excluded = true, onClose = onClose)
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
                    // At the three dots: over a bar on top, else just above the bar and its line.
                    .align(if (TabBarSettings.top) Alignment.TopEnd else Alignment.BottomEnd)
                    .padding(bottom = if (TabBarSettings.top) 0.dp else shot(142f) + 2.dp)
                    .width(shot(520f))
                    .background(Sheet, RoundedCornerShape(shot(12f)))
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(vertical = shot(20f)),
            ) {
                CompositionLocalProvider(LocalMenuKind provides MenuKind.MAIN) {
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
}

/** Looks for new and removed files, and says how many songs the library holds. */
@Composable
internal fun ScanBox(
    onSettings: () -> Unit,
    onFolders: () -> Unit,
    onExcluded: () -> Unit,
    onClose: () -> Unit,
) {
    val library by Library.songs.collectAsStateWithLifecycle()
    val scanning by Library.scanning.collectAsStateWithLifecycle()
    val error by Library.scanError.collectAsStateWithLifecycle()
    scanning?.let {
        Popup(onClose) { ScanRunning(it, Library::cancelScan, onClose) }
        return
    }
    val total = library?.all?.size ?: 0
    val shown = library?.list?.size ?: 0
    var advanced by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(false) }
    Popup(onClose) {
        Row(
            Modifier.fillMaxWidth().padding(start = shot(63f), end = shot(32f), top = shot(32f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label("Scan", Modifier.weight(1f), size = shotText(52f), bold = true)
            ShotButton(Icons.Gear, "Settings", 54f, onSettings)
        }
        if (advanced) Check(reload, "Reload metadata tags of all songs") { reload = !reload }
        Box(
            Modifier
                .padding(horizontal = shot(63f), vertical = shot(20f))
                .fillMaxWidth()
                .height(shot(155f))
                .background(Green, RoundedCornerShape(shot(12f)))
                .clickable { Library.rescan(reload = advanced && reload) },
            contentAlignment = Alignment.Center,
        ) {
            Label("SCAN NOW", color = Color.Black, size = shotText(38f), bold = true)
        }
        error?.let { Label("Scan failed: $it", Modifier.padding(horizontal = shot(63f)), color = Color(0xFFFF8080), lines = 4) }
        ScanLine(if (advanced) "Normal scan" else "Advanced scan") { advanced = !advanced }
        // Scrolls where the screen is too low for all lines, as in landscape.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Box(Modifier.height(shot(30f)))
            ScanLine("Total songs in library: $total")
            ScanLine("Total accessible songs in library: $shown")
            ScanLine("Excluded or missing: ${total - shown}", onExcluded)
            // One line for each cause; a tap opens what sets it.
            library?.let {
                if (it.outside > 0) ScanLine("  Outside folders to scan: ${it.outside}", onFolders)
                if (it.inExcluded > 0) ScanLine("  In excluded folders: ${it.inExcluded}", onExcluded)
                if (it.tooShort > 0) ScanLine("  Too short: ${it.tooShort}", onSettings)
            }
            val folders = library?.folders?.size?.toString() ?: "All"
            ScanLine("Folders to scan: $folders", onFolders)
        }
        Box(Modifier.fillMaxWidth().height(shot(150f)), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.clickable(onClick = onClose).padding(horizontal = shot(52f), vertical = shot(30f))) {
                Label("CLOSE", color = Green, size = shotText(38f), bold = true)
            }
        }
    }
}

/** The scan box while a scan runs: what was found so far, to stop it or to leave it running. */
@Composable
private fun ScanRunning(progress: ScanProgress, onCancel: () -> Unit, onBackground: () -> Unit) {
    val side = Modifier.padding(horizontal = shot(63f))
    Label("Scan", side.padding(top = shot(32f)), size = shotText(52f), bold = true)
    val done = if (progress.total == 0) 0f else progress.found.toFloat() / progress.total
    Box(side.padding(top = shot(45f)).fillMaxWidth().height(shot(10f)).background(ScanBar)) {
        Box(Modifier.fillMaxWidth(done).fillMaxHeight().background(Green))
    }
    // Two lines are kept free for a long folder, so that the buttons do not move.
    Column(side.padding(top = shot(18f)).fillMaxWidth().height(shot(140f))) {
        if (progress.path.isEmpty()) {
            Label("Preparing for the scan", color = Grey, size = shotText(32f))
        } else {
            Label("${progress.found} audio-files found", color = Grey, size = shotText(32f))
            Label(shownPath(progress.path), color = Grey, size = shotText(32f), lines = 2)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(start = shot(18f), end = shot(11f), bottom = shot(14f)),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ScanButton("CANCEL", onCancel)
        ScanButton("CONTINUE IN BACKGROUND", onBackground)
    }
}

@Composable
private fun ScanButton(text: String, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).padding(horizontal = shot(52f), vertical = shot(30f))) {
        Label(text, color = Green, size = shotText(38f), bold = true)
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
