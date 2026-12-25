package app.rsmusa.ui

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.Songs
import app.rsmusa.data.inFolders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Folder(val path: String, val name: String, val songs: Int)

/**
 * Every folder that has music in it or below it, with its song count. Stops below the top of the
 * phone storage or SD card; the top itself is listed only if it holds songs directly.
 */
private fun folders(songs: List<Song>): List<Folder> {
    val phone = Environment.getExternalStorageDirectory().path
    fun top(dir: String): String =
        if (dir == phone || dir.startsWith("$phone/")) phone else dir.split('/').take(3).joinToString("/")

    val counts = HashMap<String, Int>()
    val direct = HashSet<String>()
    for ((dir, inside) in songs.groupBy { it.path.substringBeforeLast('/') }) {
        direct.add(dir)
        val root = top(dir)
        var at = dir
        while (at.length > root.length) {
            counts[at] = (counts[at] ?: 0) + inside.size
            at = at.substringBeforeLast('/')
        }
    }
    for (root in direct.filter { it == top(it) }) {
        counts[root] = songs.count { top(it.path.substringBeforeLast('/')) == root }
    }
    return counts.map { (path, count) ->
        val root = top(path)
        val card = if (root == phone) "Phone" else "SD card"
        Folder(path, card + path.removePrefix(root), count)
    }.sortedBy { it.name.lowercase() }
}

/** Checks the folders music is shown from. A checked folder includes everything below it. */
@Composable
fun FolderPicker(library: Songs, onClose: () -> Unit) {
    val list by produceState(emptyList<Folder>(), library.all) {
        value = withContext(Dispatchers.Default) { folders(library.all) }
    }
    val chosen = library.folders.orEmpty()
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Panel, RoundedCornerShape(12.dp))
                .padding(20.dp),
        ) {
            Label("Music folders", size = 16.sp, bold = true)
            Label("${library.list.size} songs shown", Modifier.padding(vertical = 6.dp), color = Grey)
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(list, key = { it.path }) { folder ->
                    val own = folder.path in chosen
                    val covered = !own && inFolders(folder.path, chosen)
                    FolderRow(folder, own || covered, covered) {
                        Library.chooseFolders(true, if (own) chosen - folder.path else chosen + folder.path)
                    }
                }
            }
            Box(Modifier.align(Alignment.End).padding(top = 12.dp)) {
                Choice("DONE", true, onClose)
            }
        }
    }
}

/** A row that is [covered] by a checked folder above it cannot be changed by itself. */
@Composable
private fun FolderRow(folder: Folder, checked: Boolean, covered: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !covered, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val box = RoundedCornerShape(4.dp)
        val fill = when {
            covered -> Color(0xFF555555)
            checked -> Green
            else -> Color.Transparent
        }
        Box(Modifier.size(22.dp).background(fill, box).border(2.dp, if (checked) fill else Grey, box))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Label(folder.name, lines = 3)
            Label("${folder.songs} songs", color = Grey, size = 12.sp)
        }
    }
}
