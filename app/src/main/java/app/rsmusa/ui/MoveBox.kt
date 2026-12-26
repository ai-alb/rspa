package app.rsmusa.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import android.content.Context
import android.os.storage.StorageManager
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Mover
import app.rsmusa.data.Song
import app.rsmusa.data.nameOrder
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

private val PathBlue = Color(0xFF8AB4F8)
private val AudioRed = Color(0xFFE5483F)

/** "Move to a folder" and "Copy to a folder": the songs waiting for a folder to be picked. */
object ToMove {
    class Ask(val songs: List<Song>, val copy: Boolean, val after: () -> Unit)

    var asked by mutableStateOf<Ask?>(null)
        private set

    fun ask(songs: List<Song>, copy: Boolean = false, after: () -> Unit = {}) {
        if (songs.isNotEmpty()) asked = Ask(songs.toList(), copy, after)
    }

    fun done() {
        asked = null
    }
}

class Storage(val name: String, val top: File, val primary: Boolean)

fun storages(context: Context): List<Storage> =
    context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { volume ->
        val top = volume.directory ?: return@mapNotNull null
        Storage(if (volume.isPrimary) "Internal Storage" else volume.getDescription(context), top, volume.isPrimary)
    }

/** Where [path] is, said with the storage's name: `128 GB › Music › Hindi`. */
fun shownFolder(storage: Storage?, path: String): String {
    if (storage == null) return path
    val parts = path.removePrefix(storage.top.path).split('/').filter { it.isNotEmpty() }
    return (listOf(storage.name) + parts).joinToString(" › ")
}

/** The progress words of a move or copy of more than one file. */
private val MANY_FILES = Regex("""(Moving|Copying) \d+ / (?!1$)\d+""")

/** First the storage is picked, then the folder in it. While files move, their count is shown. */
@Composable
fun MoveBox() {
    val moving by Library.moving.collectAsStateWithLifecycle()
    val progress = moving
    if (progress != null) {
        // Nothing to press: it goes by itself, and Back does not leave the page under it.
        Popup({}) {
            Label(progress, Modifier.padding(shot(63f)), size = shotText(42f))
            // Work on many files can be long: it can be stopped between two of them.
            if (progress.startsWith(Library.SAVING_MANY) || MANY_FILES.matches(progress)) {
                Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
                    Spacer(Modifier.weight(1f))
                    BoxButton("STOP", Library::stopRetag)
                }
            }
        }
        return
    }
    val renaming = ToRename.asked
    if (renaming != null) {
        RenameBox(renaming)
        return
    }
    val ask = ToMove.asked ?: return
    val context = LocalContext.current
    val all = remember { storages(context) }
    var storage by remember(ask) { mutableStateOf<Storage?>(null) }
    val chosen = storage
    if (chosen == null) {
        StorageBox(if (ask.copy) "Copy to a folder" else "Move to a folder", all, onPick = { storage = it }, onClose = ToMove::done)
    } else {
        key(chosen) {
            FolderList(
                chosen,
                chosen.top,
                "USE THIS FOLDER",
                newFolder = true,
                onUse = { dir ->
                    ToMove.done()
                    if (ask.copy) {
                        copySongs(context.applicationContext, ask, dir)
                    } else {
                        move(context.applicationContext, ask, dir)
                    }
                },
                onLeave = { storage = null },
            )
        }
    }
}

/** The bottom box of storages. [onAll], where given, is the choice of every folder. */
@Composable
fun StorageBox(
    title: String,
    all: List<Storage>,
    onPick: (Storage) -> Unit,
    onClose: () -> Unit,
    onAll: (() -> Unit)? = null,
) {
    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Sheet)
                .pointerInput(Unit) { detectTapGestures {} }
                .navigationBarsPadding()
                .padding(shot(50f)),
        ) {
            Label(title, size = shotText(44f), bold = true)
            Label("Select a folder from:", Modifier.padding(top = shot(60f), start = shot(40f)), size = shotText(34f))
            Row(
                Modifier.fillMaxWidth().padding(start = shot(40f), top = shot(40f), bottom = shot(40f)),
                horizontalArrangement = Arrangement.spacedBy(shot(30f)),
            ) {
                for (one in all) {
                    val round = RoundedCornerShape(shot(12f))
                    Row(
                        Modifier
                            .border(shot(3f), Edge, round)
                            .clickable { onPick(one) }
                            .padding(horizontal = shot(45f), vertical = shot(28f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            if (one.primary) Icons.Phone else Icons.SdCard,
                            null,
                            Modifier.size(shot(56f)),
                            colorFilter = ColorFilter.tint(Grey),
                        )
                        Label(one.name, Modifier.padding(start = shot(28f)), size = shotText(34f), medium = true)
                    }
                }
            }
            if (onAll != null) {
                Box(
                    Modifier
                        .padding(start = shot(40f), bottom = shot(20f))
                        .border(shot(3f), Edge, RoundedCornerShape(shot(12f)))
                        .clickable(onClick = onAll)
                        .padding(horizontal = shot(45f), vertical = shot(28f)),
                ) {
                    Label("Scan all folders", size = shotText(34f), medium = true)
                }
            }
        }
    }
}

/**
 * The folders in [from] and below, read straight from the disk, with the files of each for reference.
 * [button] takes the folder that is open, which cannot be [from] itself. Back from [from] leaves.
 */
@Composable
fun FolderList(
    storage: Storage,
    from: File,
    button: String,
    newFolder: Boolean,
    onUse: (File) -> Unit,
    onLeave: () -> Unit,
    /** Set, folders can be ticked, also in different places, and are taken together. */
    onUseMany: ((List<File>) -> Unit)? = null,
) {
    val context = LocalContext.current
    var ticked by remember { mutableStateOf(emptySet<File>()) }
    val scope = rememberCoroutineScope()
    var dir by remember { mutableStateOf(from) }
    var made by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var peeked by remember { mutableStateOf<File?>(null) }
    val top = dir == from
    val entries by produceState<List<Entry>?>(null, dir, made) {
        value = null
        value = withContext(Dispatchers.IO) { contents(context, dir) }
    }
    fun up() {
        val parent = dir.parentFile
        if (dir == from || parent == null) {
            onLeave()
        } else {
            dir = parent
        }
    }
    BackHandler { up() }
    Column(
        Modifier
            .fillMaxSize()
            .background(Panel)
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures {} }
            .safeDrawingPadding(),
    ) {
        Row(Modifier.fillMaxWidth().height(shot(160f)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(shot(130f)).clickable(onClickLabel = "Back") { up() }, Alignment.Center) {
                Image(Icons.Back, "Back", Modifier.size(shot(62f)), colorFilter = ColorFilter.tint(Color.White))
            }
            Label(if (dir == storage.top) storage.name else dir.name, Modifier.weight(1f), size = shotText(48f), medium = true)
            if (newFolder) BoxButton("NEW FOLDER") { naming = true }
        }
        Label(
            shownFolder(storage, dir.path),
            Modifier.padding(horizontal = shot(50f), vertical = shot(20f)),
            size = shotText(34f),
            color = PathBlue,
            lines = 3,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = entries
            if (list != null) {
                // A list of its own for each folder, so that it starts at the top.
                key(dir) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(list, key = { it.file.path }) { entry ->
                            val folder = entry.file
                            if (entry.detail != null) {
                                val open = if (peekKind(folder) == null) null else ({ peeked = folder })
                                FileRow(folder.name, entry.detail, entry.audio, open)
                                return@items
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { dir = folder }
                                    .padding(horizontal = shot(50f), vertical = shot(40f)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(Icons.Folder, null, Modifier.size(shot(62f)), colorFilter = ColorFilter.tint(Grey))
                                Label(folder.name, Modifier.weight(1f).padding(start = shot(50f)), size = shotText(38f), lines = 2)
                                if (onUseMany != null) {
                                    val on = folder in ticked
                                    Box(
                                        Modifier
                                            .size(shot(100f))
                                            .toggleable(value = on, role = Role.Checkbox) {
                                                ticked = if (it) ticked + folder else ticked - folder
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CheckMark(on)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // As Android's own box: the top of a storage cannot be chosen.
        val round = RoundedCornerShape(50)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(shot(30f))
                .background(if (top && ticked.isEmpty()) Color(0xFF333333) else Green, round)
                .clickable(enabled = !top || ticked.isNotEmpty()) {
                    if (ticked.isEmpty()) onUse(dir) else onUseMany?.invoke(ticked.toList())
                }
                .padding(vertical = shot(34f)),
            contentAlignment = Alignment.Center,
        ) {
            val words = when (ticked.size) {
                0 -> button
                1 -> "$button (1 TICKED)"
                else -> "$button (${ticked.size} TICKED)"
            }
            Label(words, size = shotText(36f), color = if (top && ticked.isEmpty()) Grey else Color.Black, medium = true)
        }
    }
    peeked?.let { file -> FilePeek(file) { peeked = null } }
    if (naming) {
        NameBox(
            onName = { name ->
                naming = false
                val folder = File(dir, name)
                scope.launch {
                    val there = withContext(Dispatchers.IO) {
                        '/' !in name && name != "." && name != ".." && (folder.isDirectory || folder.mkdir())
                    }
                    if (there) {
                        made++
                        dir = folder
                    } else {
                        Toast.makeText(context, "Folder not made", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            title = "New folder",
            ok = "CREATE",
            hint = "Name of folder",
            onClose = { naming = false },
        )
    }
}

/** One row of the folder list; [detail] is null for a folder. */
private class Entry(val file: File, val detail: String?, val audio: Boolean)

/** The folders of [dir] and then its files, each by name. Reads the disk. */
private fun contents(context: Context, dir: File): List<Entry> {
    val order = nameOrder()
    val (folders, files) = dir.listFiles().orEmpty()
        .sortedWith { a, b -> order.compare(a.name, b.name) }
        .partition { it.isDirectory }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM)
    return folders.map { Entry(it, null, false) } + files.map { file ->
        val extension = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        val audio = mime?.startsWith("audio/") == true
        val size = Formatter.formatShortFileSize(context, file.length())
        val type = if (extension.isEmpty()) "file" else "${extension.uppercase()} ${if (audio) "audio" else "file"}"
        Entry(file, "${date.format(Date(file.lastModified()))}, $size, $type", audio)
    }
}

/** A file of the open folder: shown, not picked. [onOpen] is given where it can be looked into. */
@Composable
private fun FileRow(name: String, detail: String, audio: Boolean, onOpen: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = shot(50f), vertical = shot(28f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            if (audio) Icons.AudioFile else Icons.OtherFile,
            null,
            Modifier.size(shot(62f)),
            colorFilter = ColorFilter.tint(if (audio) AudioRed else Grey),
        )
        Column(Modifier.weight(1f).padding(start = shot(50f))) {
            Label(name, size = shotText(38f))
            Label(detail, size = shotText(30f), color = Grey)
        }
        if (onOpen != null) {
            Box(Modifier.size(shot(100f)).clickable(onClickLabel = "Open", onClick = onOpen), Alignment.Center) {
                Image(Icons.Expand, "Open", Modifier.size(shot(56f)), colorFilter = ColorFilter.tint(Color.White))
            }
        }
    }
}

/** "Rename this folder": the folder waiting for its new name. */
object ToRename {
    var asked by mutableStateOf<String?>(null)
        private set

    fun ask(path: String) {
        asked = path
    }

    fun done() {
        asked = null
    }
}

@Composable
private fun RenameBox(path: String) {
    val app = LocalContext.current.applicationContext
    val old = path.substringAfterLast('/')
    NameBox(
        onName = { name ->
            ToRename.done()
            if (name != old) rename(app, path, name)
        },
        title = "Rename folder",
        start = old,
        ok = "RENAME",
        hint = "Name of folder",
        onClose = ToRename::done,
    )
}

private fun rename(app: Context, path: String, name: String) {
    Library.renameFolder(path, name) { result ->
        if (result.failed == 0) moveFolderSorts(app, path, path.substringBeforeLast('/') + "/" + name)
        Playback.renumber(result.ids)
        Playback.forget(result.gone)
        if (result.failed == 0) {
            val main = TabSettings.mainFolder
            if (main == path || main.startsWith("$path/")) {
                TabSettings.useMainFolder(path.substringBeforeLast('/') + "/" + name + main.removePrefix(path))
            }
        }
        val said = if (result.failed == 0) "Done" else "Folder not renamed"
        Toast.makeText(app, said, Toast.LENGTH_SHORT).show()
    }
}

/** "Duplicate song": a second file beside the first, to try changes on. */
fun duplicateSong(context: Context, song: Song) {
    val app = context.applicationContext
    Library.duplicate(song) { name ->
        val said = if (name == null) "Not duplicated" else "Duplicated: $name"
        Toast.makeText(app, said + wordsNote(), Toast.LENGTH_LONG).show()
    }
}

private fun copySongs(app: Context, ask: ToMove.Ask, dir: File) {
    Library.copy(ask.songs, dir) { failed ->
        ask.after()
        val said = if (failed == 0) "Done" else "$failed not copied"
        sayDone(app, said)
    }
}

private fun move(app: Context, ask: ToMove.Ask, dir: File) {
    Library.move(ask.songs, dir) { result ->
        Playback.renumber(result.ids)
        Playback.forget(result.gone)
        ask.after()
        val said = if (result.failed == 0) "Done" else "${result.failed} not moved"
        sayDone(app, said)
    }
}

private fun sayDone(app: Context, said: String) {
    val words = wordsNote()
    val length = if (words.isEmpty()) Toast.LENGTH_SHORT else Toast.LENGTH_LONG
    Toast.makeText(app, said + words, length).show()
}

/** Empty, or a note that some `.lrc` files stayed where they were. */
private fun wordsNote(): String {
    val left = Mover.takeWordsLeft()
    return if (left == 0) "" else ". Lyrics files left behind: $left"
}
