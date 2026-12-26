package app.rsmusa.ui

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import android.content.Context
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import app.rsmusa.R
import app.rsmusa.data.Library

/** Whether the first-run pages are still to be gone through. */
object Welcome {
    private const val KEY = "done"

    private fun prefs(context: Context) = context.getSharedPreferences("welcome", Context.MODE_PRIVATE)

    /**
     * True on a fresh install, until [finish]. An app updated from before these pages already has
     * file access and does not see them.
     */
    fun due(context: Context): Boolean {
        val prefs = prefs(context)
        // Saved as false while the pages are open, as file access is given on the way through.
        if (prefs.contains(KEY)) return !prefs.getBoolean(KEY, false)
        val had = Environment.isExternalStorageManager()
        prefs.edit().putBoolean(KEY, had).apply()
        return !had
    }

    fun finish(context: Context) {
        prefs(context).edit().putBoolean(KEY, true).apply()
    }
}

private const val PAGES = 3

/** The first-run pages: what the app is, file access, the folders to scan. */
@Composable
fun WelcomePages(granted: Boolean, onAsk: () -> Unit, onDone: () -> Unit) {
    // Without file access there is nothing to swipe to beyond the second page.
    val pager = rememberPagerState { if (granted) PAGES else 2 }
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(Library.chosenFolders) }
    var adding by remember { mutableStateOf(false) }
    var into by remember { mutableStateOf<Storage?>(null) }
    val context = LocalContext.current
    val all = remember { storages(context) }
    fun choose(folders: Set<String>) {
        chosen = folders
        // Kept at once, so that a restart does not lose the choice.
        Library.setFolders(folders, Library.excludedFolders)
    }
    val at = pager.currentPage
    fun go(to: Int) {
        scope.launch { pager.animateScrollToPage(to) }
    }
    BackHandler(at > 0) { go(at - 1) }
    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        HorizontalPager(pager, Modifier.fillMaxSize().padding(bottom = shot(260f))) { index ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = shot(63f)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (index) {
                    0 -> About()
                    1 -> Access(granted, onAsk)
                    else -> WelcomeFolders(chosen, onChange = ::choose, onAdd = { adding = true })
                }
            }
        }
        if (at > 0) {
            Round(Icons.Back, "Back", Panel, Color.White, Modifier.align(Alignment.BottomStart)) { go(at - 1) }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = shot(125f)),
            horizontalArrangement = Arrangement.spacedBy(shot(20f)),
        ) {
            repeat(PAGES) {
                Box(Modifier.size(shot(18f)).background(if (it == at) Green else Edge, CircleShape))
            }
        }
        // No way past the second page without file access.
        if (at != 1 || granted) {
            val last = at == PAGES - 1
            Round(
                if (last) Icons.Check else Icons.Back,
                if (last) "Done" else "Next",
                Green,
                Color.Black,
                Modifier.align(Alignment.BottomEnd),
                turned = !last,
            ) {
                if (last) onDone() else go(at + 1)
            }
        }
    }
    // Over the page, outside its scrolling column.
    val storage = into
    if (storage != null) {
        FolderList(
            storage,
            storage.top,
            "USE THIS FOLDER",
            newFolder = false,
            onUse = { dir ->
                choose(chosen + dir.path)
                into = null
                adding = false
            },
            onLeave = { into = null },
            onUseMany = { dirs ->
                choose(chosen + dirs.map { it.path })
                into = null
                adding = false
            },
        )
    } else if (adding) {
        StorageBox(
            "Select a folder",
            all,
            onPick = { into = it },
            onClose = { adding = false },
            onAll = {
                choose(emptySet())
                adding = false
            },
        )
    }
}

/** The library is being built for the first time. */
@Composable
fun FirstScan() {
    val progress by Library.scanning.collectAsState()
    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Box(Modifier.align(Alignment.Center)) { Logo() }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(shot(63f)).height(shot(280f)),
        ) {
            Label("Building the song library…", size = shotText(44f), bold = true)
            val now = progress
            val done = if (now == null || now.total == 0) 0f else now.found.toFloat() / now.total
            Box(Modifier.padding(top = shot(40f)).fillMaxWidth().height(shot(10f)).background(Panel)) {
                Box(Modifier.fillMaxWidth(done).fillMaxHeight().background(Green))
            }
            val text = Modifier.padding(top = shot(20f))
            if (now == null || now.path.isEmpty()) {
                Label("Preparing for the scan", text, color = Grey, size = shotText(32f))
            } else {
                Label("${now.found} audio-files found", text, color = Grey, size = shotText(32f))
                Label(shownPath(now.path), color = Grey, size = shotText(32f), lines = 2)
            }
        }
    }
}

@Composable
private fun Logo() {
    Box(
        Modifier.size(shot(240f)).clip(CircleShape).background(colorResource(R.color.launcher_green)),
        contentAlignment = Alignment.Center,
    ) {
        // Only the middle two thirds of the launcher drawing are meant to show.
        Image(painterResource(R.drawable.ic_launcher_front), null, Modifier.requiredSize(shot(360f)))
    }
}

@Composable
private fun Centred(text: String, top: Float, size: Float, color: Color = Color.White, bold: Boolean = false) {
    Label(
        text,
        Modifier.fillMaxWidth().padding(top = shot(top)),
        size = shotText(size),
        color = color,
        bold = bold,
        lines = 5,
        align = TextAlign.Center,
    )
}

@Composable
private fun About() {
    Box(Modifier.padding(top = shot(220f))) { Logo() }
    Centred("Welcome to rsmusa", 80f, 64f, bold = true)
    Centred("A small yet feature-rich music player.", 40f, 40f, Grey)
    Centred("It can organise and play audio files stored on your phone, SD card or USB storage.", 120f, 38f, Grey)
}

@Composable
private fun Access(granted: Boolean, onAsk: () -> Unit) {
    Image(
        Icons.Note,
        null,
        Modifier.padding(top = shot(320f)).size(shot(220f)),
        colorFilter = ColorFilter.tint(Green),
    )
    Centred("rsmusa needs All files access to find and play your music.", 100f, 42f)
    if (granted) {
        Centred("Access allowed.", 100f, 38f, Green, bold = true)
    } else {
        Box(
            Modifier
                .padding(top = shot(100f))
                .background(Green, RoundedCornerShape(shot(12f)))
                .clickable(onClick = onAsk)
                .padding(horizontal = shot(55f), vertical = shot(40f)),
        ) {
            Label("ALL FILES ACCESS", color = Color.Black, size = shotText(38f), bold = true)
        }
    }
}

/** "Folders to scan", before the first scan: all folders, or the ones added. */
@Composable
private fun WelcomeFolders(chosen: Set<String>, onChange: (Set<String>) -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    val all = remember { storages(context) }
    Centred("Folders to scan", 160f, 64f, bold = true)
    Centred("Select the folders where you keep your audio files.", 40f, 36f, Grey)
    Column(
        Modifier
            .padding(top = shot(60f))
            .fillMaxWidth()
            .border(shot(4f), Edge, RoundedCornerShape(shot(20f)))
            .padding(vertical = shot(20f)),
    ) {
        if (chosen.isEmpty()) Label("Scan all folders", Modifier.padding(shot(45f)), size = shotText(38f))
        for (path in chosen.sorted()) {
            val storage = all.firstOrNull { path == it.top.path || path.startsWith("${it.top.path}/") }
            FolderEntry(path, storage, onClick = null, onRemove = { onChange(chosen - path) })
        }
    }
    Row(
        Modifier
            .padding(top = shot(60f))
            .border(shot(3f), Edge, RoundedCornerShape(shot(12f)))
            .clickable(onClick = onAdd)
            .padding(horizontal = shot(55f), vertical = shot(40f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Icons.FolderMove, null, Modifier.size(shot(56f)), colorFilter = ColorFilter.tint(Green))
        Label("ADD FOLDER", Modifier.padding(start = shot(35f)), size = shotText(36f), color = Green, medium = true)
    }
}

@Composable
private fun Round(
    icon: ImageVector,
    name: String,
    fill: Color,
    tint: Color,
    modifier: Modifier,
    turned: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .padding(shot(60f))
            .size(shot(150f))
            .background(fill, CircleShape)
            .clickable(onClickLabel = name, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, name, Modifier.size(shot(70f)).rotate(if (turned) 180f else 0f), colorFilter = ColorFilter.tint(tint))
    }
}
