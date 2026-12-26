package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import app.rsmusa.data.Library
import java.io.File

/** What is open over the page. */
private sealed interface Over {
    data object None : Over
    data object Add : Over
    data object Exclude : Over
    class Into(val storage: Storage) : Over
    class Row(val folder: String) : Over
    class Sub(val folder: String, val storage: Storage) : Over
}

/**
 * "Folders to scan": the folders music is shown from, and those below them that are left out. With
 * [excluded] it opens on the left out ones. Changes are kept by the check button, Back drops them.
 * No file is touched.
 */
@Composable
fun FolderPicker(excluded: Boolean = false, onClose: () -> Unit) {
    val context = LocalContext.current
    val all = remember { storages(context) }
    var chosen by remember { mutableStateOf(Library.chosenFolders) }
    var left by remember { mutableStateOf(Library.excludedFolders) }
    var leftPage by remember { mutableStateOf(excluded) }
    var over by remember { mutableStateOf<Over>(Over.None) }

    fun storageOf(path: String) = all.firstOrNull { path == it.top.path || path.startsWith("${it.top.path}/") }

    Box(Modifier.fillMaxSize().background(Color.Black).noSwipe().pointerInput(Unit) { detectTapGestures {} }) {
        BackHandler { if (leftPage && !excluded) leftPage = false else onClose() }
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = shot(63f))) {
                Label(
                    if (leftPage) "Excluded folders" else "Folders to scan",
                    Modifier.padding(top = shot(100f), bottom = shot(50f)),
                    size = shotText(80f),
                )
                Label(
                    if (leftPage) {
                        "Songs in folders listed below will not be scanned. Songs in the sub-folders of these folders will also not be scanned."
                    } else {
                        "Select the folders where you keep your audio files."
                    },
                    size = shotText(36f),
                    color = Grey,
                    lines = 4,
                )
                val shown = (if (leftPage) left else chosen).sorted()
                val round = RoundedCornerShape(shot(20f))
                Column(
                    Modifier
                        .padding(top = shot(60f))
                        .fillMaxWidth()
                        .border(shot(4f), Edge, round)
                        .padding(vertical = shot(20f)),
                ) {
                    if (shown.isEmpty()) {
                        Label(
                            if (leftPage) "No folder is excluded." else "All folders are scanned.",
                            Modifier.padding(shot(45f)),
                            size = shotText(38f),
                            color = Grey,
                        )
                    }
                    for (path in shown) {
                        val storage = storageOf(path)
                        FolderEntry(
                            path,
                            storage,
                            onClick = if (leftPage) null else ({ over = Over.Row(path) }),
                            onRemove = { if (leftPage) left = left - path else chosen = chosen - path },
                        )
                    }
                }
                if (leftPage) {
                    Row(
                        Modifier
                            .padding(top = shot(60f))
                            .border(shot(3f), Edge, RoundedCornerShape(shot(12f)))
                            .clickable { over = Over.Exclude }
                            .padding(horizontal = shot(55f), vertical = shot(40f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(Icons.FolderMove, null, Modifier.size(shot(56f)), colorFilter = ColorFilter.tint(Green))
                        Label("Add folder", Modifier.padding(start = shot(35f)), size = shotText(38f), medium = true)
                    }
                } else {
                    Row(
                        Modifier
                            .padding(top = shot(60f))
                            .border(shot(3f), Edge, RoundedCornerShape(shot(12f)))
                            .clickable { over = Over.Add }
                            .padding(horizontal = shot(55f), vertical = shot(40f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(Icons.FolderMove, null, Modifier.size(shot(56f)), colorFilter = ColorFilter.tint(Green))
                        Label("ADD FOLDER", Modifier.padding(start = shot(35f)), size = shotText(36f), color = Green, medium = true)
                    }
                    Label(
                        "Excluded folders: ${left.size}",
                        Modifier.clickable { leftPage = true }.padding(vertical = shot(60f)),
                        size = shotText(38f),
                        color = Grey,
                        decoration = TextDecoration.Underline,
                    )
                }
                // Room to scroll the last line clear of the check button.
                Box(Modifier.size(shot(250f)))
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(shot(60f))
                    .size(shot(150f))
                    .background(Green, CircleShape)
                    .clickable(onClickLabel = "Done") {
                        Library.setFolders(chosen, left)
                        onClose()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(Icons.Check, "Done", Modifier.size(shot(70f)), colorFilter = ColorFilter.tint(Color.Black))
            }
        }
        val close = { over = Over.None }
        when (val open = over) {
            Over.None -> Unit
            Over.Add -> StorageBox(
                "Select a folder",
                all,
                onPick = { over = Over.Into(it) },
                onClose = close,
                onAll = {
                    chosen = emptySet()
                    over = Over.None
                },
            )
            is Over.Into -> FolderList(
                open.storage,
                open.storage.top,
                "USE THIS FOLDER",
                newFolder = false,
                onUse = { dir ->
                    chosen = chosen + dir.path
                    // Picking a folder says it is wanted.
                    left = left - dir.path
                    over = Over.None
                },
                onLeave = { over = Over.Add },
                onUseMany = { dirs ->
                    val paths = dirs.map { it.path }
                    chosen = chosen + paths
                    left = left - paths.toSet()
                    over = Over.None
                },
            )
            // The folder to leave one out of: a scanned one, or a whole storage when all are.
            Over.Exclude -> Popup(close) {
                Label(
                    "Select a folder",
                    Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
                    size = shotText(48f),
                    bold = true,
                )
                val roots = chosen.sorted().ifEmpty { all.map { it.top.path } }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    for (root in roots) {
                        val storage = storageOf(root)
                        if (storage != null) {
                            BoxLine(shownFolder(storage, root)) { over = Over.Sub(root, storage) }
                        }
                    }
                }
                Box(Modifier.size(shot(30f)))
            }
            is Over.Row -> Popup(close) {
                Label(
                    open.folder.substringAfterLast('/'),
                    Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
                    size = shotText(48f),
                    bold = true,
                    lines = 2,
                )
                val storage = storageOf(open.folder)
                if (storage != null) {
                    BoxLine("Exclude some subfolders of this folder") { over = Over.Sub(open.folder, storage) }
                }
                BoxLine("Remove this folder from the list") {
                    chosen = chosen - open.folder
                    over = Over.None
                }
                Box(Modifier.size(shot(30f)))
            }
            is Over.Sub -> FolderList(
                open.storage,
                File(open.folder),
                "EXCLUDE THIS FOLDER FROM SCANNING",
                newFolder = false,
                onUse = { dir ->
                    left = left + dir.path
                    over = Over.None
                },
                onLeave = close,
                onUseMany = { dirs ->
                    left = left + dirs.map { it.path }
                    over = Over.None
                },
            )
        }
    }
}

@Composable
private fun BoxLine(text: String, onClick: () -> Unit) {
    Label(
        text,
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = shot(63f), vertical = shot(40f)),
        size = shotText(40f),
        lines = 2,
    )
}

/** A folder of the box: its name, where it is, and the cross that takes it off the list. */
@Composable
fun FolderEntry(path: String, storage: Storage?, onClick: (() -> Unit)?, onRemove: () -> Unit) {
    val row = Modifier.fillMaxWidth()
    Row(
        (if (onClick == null) row else row.clickable(onClick = onClick))
            .padding(start = shot(45f), end = shot(20f), top = shot(12f), bottom = shot(12f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Icons.Folder, null, Modifier.size(shot(50f)), colorFilter = ColorFilter.tint(Grey))
        Column(Modifier.weight(1f).padding(start = shot(45f))) {
            Label(path.substringAfterLast('/'), size = shotText(38f), lines = 2)
            Label(shownFolder(storage, path), size = shotText(32f), color = Grey, lines = 2)
        }
        Box(Modifier.size(shot(100f)).clickable(onClickLabel = "Remove", onClick = onRemove), Alignment.Center) {
            Image(Icons.Close, "Remove", Modifier.size(shot(50f)), colorFilter = ColorFilter.tint(Color.White))
        }
    }
}
