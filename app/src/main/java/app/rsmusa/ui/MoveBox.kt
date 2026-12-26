package app.rsmusa.ui

import android.content.Context
import android.os.storage.StorageManager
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
import app.rsmusa.data.Song
import app.rsmusa.data.nameOrder
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val PathBlue = Color(0xFF8AB4F8)

/** "Move to a folder": the songs waiting for a folder to be picked for them. */
object ToMove {
    class Ask(val songs: List<Song>, val after: () -> Unit)

    var asked by mutableStateOf<Ask?>(null)
        private set

    fun ask(songs: List<Song>, after: () -> Unit = {}) {
        if (songs.isNotEmpty()) asked = Ask(songs.toList(), after)
    }

    fun done() {
        asked = null
    }
}

private class Storage(val name: String, val top: File)

private fun storages(context: Context): List<Storage> =
    context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { volume ->
        val top = volume.directory ?: return@mapNotNull null
        Storage(if (volume.isPrimary) "Internal Storage" else volume.getDescription(context), top)
    }

/** First the storage is picked, then the folder in it. While files move, their count is shown. */
@Composable
fun MoveBox() {
    val moving by Library.moving.collectAsStateWithLifecycle()
    val progress = moving
    if (progress != null) {
        // Nothing to press: it goes by itself, and Back does not leave the page under it.
        Popup({}) {
            Label(progress, Modifier.padding(shot(63f)), size = shotText(42f))
        }
        return
    }
    val ask = ToMove.asked ?: return
    var storage by remember(ask) { mutableStateOf<Storage?>(null) }
    val chosen = storage
    if (chosen == null) StorageBox { storage = it } else key(chosen) { Folders(ask, chosen) { storage = null } }
}

@Composable
private fun StorageBox(onPick: (Storage) -> Unit) {
    val context = LocalContext.current
    val all = remember { storages(context) }
    BackHandler(onBack = ToMove::done)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures { ToMove.done() } },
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
            Label("Move to a folder", size = shotText(44f), bold = true)
            Label("Select a folder from:", Modifier.padding(top = shot(60f), start = shot(40f)), size = shotText(34f))
            Row(
                Modifier.fillMaxWidth().padding(vertical = shot(40f)),
                horizontalArrangement = Arrangement.spacedBy(shot(30f), Alignment.CenterHorizontally),
            ) {
                for (one in all) {
                    val round = RoundedCornerShape(shot(12f))
                    Box(
                        Modifier
                            .border(shot(3f), Edge, round)
                            .clickable { onPick(one) }
                            .padding(horizontal = shot(45f), vertical = shot(28f)),
                    ) {
                        Label(one.name, size = shotText(34f), medium = true)
                    }
                }
            }
        }
    }
}

/** The folders of one storage, read straight from the disk: only folders, so that it is quick. */
@Composable
private fun Folders(ask: ToMove.Ask, storage: Storage, onLeave: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dir by remember { mutableStateOf(storage.top) }
    var made by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    val top = dir == storage.top
    val folders by produceState<List<File>?>(null, dir, made) {
        value = null
        value = withContext(Dispatchers.IO) {
            val order = nameOrder()
            dir.listFiles { file -> file.isDirectory }.orEmpty().sortedWith { a, b -> order.compare(a.name, b.name) }
        }
    }
    fun up() {
        val parent = dir.parentFile
        if (dir == storage.top || parent == null) {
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
            Label(if (top) storage.name else dir.name, Modifier.weight(1f), size = shotText(48f), medium = true)
            BoxButton("NEW FOLDER") { naming = true }
        }
        val path = dir.path.removePrefix(storage.top.path).split('/').filter { it.isNotEmpty() }
        Label(
            (listOf(storage.name) + path).joinToString(" › "),
            Modifier.padding(horizontal = shot(50f), vertical = shot(20f)),
            size = shotText(34f),
            color = PathBlue,
            lines = 3,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = folders
            if (list != null) {
                // A list of its own for each folder, so that it starts at the top.
                key(dir) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(list, key = { it.path }) { folder ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { dir = folder }
                                    .padding(horizontal = shot(50f), vertical = shot(40f)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(Icons.Folder, null, Modifier.size(shot(62f)), colorFilter = ColorFilter.tint(Grey))
                                Label(folder.name, Modifier.padding(start = shot(50f)), size = shotText(38f), lines = 2)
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
                .background(if (top) Color(0xFF333333) else Green, round)
                .clickable(enabled = !top) {
                    val target = dir
                    ToMove.done()
                    move(context.applicationContext, ask, target)
                }
                .padding(vertical = shot(34f)),
            contentAlignment = Alignment.Center,
        ) {
            Label("USE THIS FOLDER", size = shotText(36f), color = if (top) Grey else Color.Black, medium = true)
        }
    }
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

private fun move(app: Context, ask: ToMove.Ask, dir: File) {
    Library.move(ask.songs, dir) { result ->
        Playback.renumber(result.ids)
        Playback.forget(result.gone)
        ask.after()
        val said = if (result.failed == 0) "Done" else "${result.failed} not moved"
        Toast.makeText(app, said, Toast.LENGTH_SHORT).show()
    }
}
