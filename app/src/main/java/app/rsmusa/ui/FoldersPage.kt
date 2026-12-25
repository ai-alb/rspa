package app.rsmusa.ui

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Art
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.Songs
import app.rsmusa.play.PlayState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A folder with songs lying directly in it. [first] stands for the folder when looking for a cover. */
private class MusicFolder(val path: String, val name: String, val shown: String, val first: Song)

/** The last list made, so that coming back to the tab does not start from an empty page. */
private var made: Pair<Songs, List<MusicFolder>>? = null

private fun musicFolders(songs: Songs): List<MusicFolder> {
    val phone = Environment.getExternalStorageDirectory().path
    val firsts = LinkedHashMap<String, Song>()
    for (song in songs.list) {
        val dir = song.path.substringBeforeLast('/')
        if (dir !in firsts) firsts[dir] = song
    }
    return firsts.map { (path, first) ->
        val onPhone = path == phone || path.startsWith("$phone/")
        val root = if (onPhone) phone else path.split('/').take(3).joinToString("/")
        val card = if (onPhone) "Phone" else "SD card"
        val name = if (path == root) card else path.substringAfterLast('/')
        val shown = card + path.removePrefix(root).replace("/", " \u203a ")
        MusicFolder(path, name, shown, first)
    }.sortedWith(compareBy<MusicFolder, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.path })
}

/** Every folder that holds music, all in one list. */
@Composable
fun FoldersPage(
    state: PlayState,
    listState: LazyListState,
    onOpen: (String) -> Unit,
    bar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val songs by Library.songs.collectAsStateWithLifecycle()
    val folders by produceState(made?.second, songs) {
        val library = songs ?: return@produceState
        val last = made
        val list = if (last != null && last.first === library) {
            last.second
        } else {
            withContext(Dispatchers.Default) { musicFolders(library) }
        }
        made = library to list
        value = list
    }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().height(shot(119f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).height(shot(119f)).clickable { later(context) }.padding(start = shot(41f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(Icons.Search, "Search", Modifier.size(shot(53f)), alpha = 0.7f)
                Spacer(Modifier.width(shot(32f)))
                Label("Search a folder\u2026", color = Grey, size = shotText(38f))
            }
            ShotButton(Icons.Sort, "Sort", 52f) { later(context) }
            ShotButton(Icons.Gear, "Settings", 54f) { later(context) }
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = folders
            if (list == null || list.isEmpty()) {
                Label(
                    if (list == null) "Loading\u2026" else "No folders found",
                    Modifier.align(Alignment.Center),
                    color = Grey,
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(list.size, key = { list[it].path }) { index ->
                        val folder = list[index]
                        FolderLine(folder) { onOpen(folder.path) }
                    }
                }
                Scrollbar(listState, list.size, Modifier.align(Alignment.CenterEnd))
            }
        }
        if (state.message != null) {
            Label(state.message, Modifier.padding(start = shot(41f), end = shot(41f)), color = Color(0xFFFF8080), lines = 2)
        }
        bar()
    }
}

@Composable
private fun FolderLine(folder: MusicFolder, onClick: () -> Unit) {
    val context = LocalContext.current
    val artSize = shot(105f)
    val px = with(LocalDensity.current) { artSize.roundToPx() }
    // The second value says that the search is over, so the folder icon does not flash before a cover.
    val art by produceState<Pair<Bitmap?, Boolean>>(null to false, folder.path, folder.first.id, folder.first.modified) {
        value = Art.folderCover(context, folder.first, px) to true
    }
    val (cover, looked) = art
    Row(
        Modifier
            .fillMaxWidth()
            .height(shot(157f))
            .clickable(onClick = onClick)
            .padding(start = shot(26f), end = shot(58f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(artSize), contentAlignment = Alignment.Center) {
            if (cover != null) {
                Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (looked) {
                Image(Icons.FolderOutline, null, Modifier.size(shot(80f)))
            }
        }
        Column(Modifier.weight(1f).padding(start = shot(26f))) {
            Label(folder.name, size = shotText(47f), lineHeight = shotText(56f))
            Label(
                folder.shown,
                color = Grey,
                size = shotText(32f),
                lineHeight = shotText(40f),
                overflow = TextOverflow.MiddleEllipsis,
            )
        }
    }
}
