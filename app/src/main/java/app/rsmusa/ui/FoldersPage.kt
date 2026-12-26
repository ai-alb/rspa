package app.rsmusa.ui

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Art
import app.rsmusa.data.Library
import app.rsmusa.data.NameOrder
import app.rsmusa.data.Song
import app.rsmusa.data.Songs
import app.rsmusa.data.SortRules
import app.rsmusa.data.SortTag
import app.rsmusa.play.PlayState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A folder with songs lying directly in it. [stamp] changes when one of [songs] does. */
class MusicFolder(
    val path: String,
    val name: String,
    val shown: String,
    val songs: List<Song>,
    val stamp: Long,
    val count: Int,
    val durationMs: Long,
    /** The date of its newest song. */
    val modified: Long,
)

private enum class FolderSort(val title: String) {
    NAME("Folder name"),
    PATH("Folder address"),
    COUNT("Number of songs"),
    DURATION("Duration"),
    MODIFIED("Date updated"),
}

private val FOLDER_SORTS: List<String> = FolderSort.entries.flatMap { directions(it.title) }

/** The third line of a row, or null for none. [info] is the saved choice, [sort] the sort in use. */
private fun extraInfo(folder: MusicFolder, info: Int, sort: Int): String? {
    val shown = when (info) {
        0 -> FolderSort.entries.getOrNull(sort / 2)
        2 -> FolderSort.COUNT
        3 -> FolderSort.DURATION
        4 -> FolderSort.MODIFIED
        else -> null
    }
    return when (shown) {
        FolderSort.COUNT -> if (folder.count == 1) "1 song" else "${folder.count} songs"
        FolderSort.DURATION -> time(folder.durationMs)
        FolderSort.MODIFIED -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(folder.modified * 1000))
        // By name or address there is nothing to add.
        FolderSort.NAME, FolderSort.PATH, null -> null
    }
}

/** The last list made, so that coming back to the tab does not start from an empty page. */
private var made: Pair<Songs, List<MusicFolder>>? = null

/** The top of the storage that holds [path]; [phone] is the top of the phone's own. */
fun storageRoot(path: String, phone: String): String =
    if (path == phone || path.startsWith("$phone/")) phone else path.split('/').take(3).joinToString("/")

/** The folder [path] as shown to the user, from the top of its storage. */
fun shownPath(path: String, phone: String = Environment.getExternalStorageDirectory().path): String {
    val root = storageRoot(path, phone)
    val card = if (root == phone) "Phone" else "SD card"
    return card + path.removePrefix(root).replace("/", " \u203a ")
}

private fun musicFolders(songs: Songs): List<MusicFolder> {
    val phone = Environment.getExternalStorageDirectory().path
    val inside = songs.list.groupBy { it.path.substringBeforeLast('/') }
    return inside.map { (path, own) ->
        val shown = shownPath(path, phone)
        val name = if (path == storageRoot(path, phone)) shown else path.substringAfterLast('/')
        val stamp = own.fold(0L) { sum, song -> (sum * 31 + song.id) * 31 + song.modified }
        MusicFolder(path, name, shown, own, stamp, own.size, own.sumOf { it.durationMs }, own.maxOf { it.modified })
    }.sortedWith(compareBy<MusicFolder, String>(NameOrder(SortTag.FOLDER)) { it.name }.thenBy { it.path })
}

/** [list], already in name order, sorted as [choice] says. Equal ones stay in name order. */
private fun sortFolders(list: List<MusicFolder>, choice: Int): List<MusicFolder> {
    val up = when (FolderSort.entries.getOrElse(choice / 2) { FolderSort.NAME }) {
        FolderSort.NAME -> list
        FolderSort.PATH -> list.sortedWith(compareBy<MusicFolder, String>(NameOrder(SortTag.FOLDER)) { it.path })
        FolderSort.COUNT -> list.sortedBy { it.count }
        FolderSort.DURATION -> list.sortedBy { it.durationMs }
        FolderSort.MODIFIED -> list.sortedBy { it.modified }
    }
    return if (choice % 2 == 0) up else up.asReversed()
}

/** Every folder that holds music, all in one list. */
@Composable
fun FoldersPage(
    state: PlayState,
    listState: LazyListState,
    onOpen: (String) -> Unit,
    onPlayer: () -> Unit,
    onSettings: () -> Unit,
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
    var sorting by remember { mutableStateOf(false) }
    // The folder whose menu is open.
    var held by remember { mutableStateOf<MusicFolder?>(null) }
    val searching = TabSettings.folderSearch
    val (choice, setChoice) = rememberSortChoice("sort_folders")
    // A few thousand folders at most, and only when the list or the choice changes.
    val sorted = remember(folders, choice) { folders?.let { sortFolders(it, choice) } }
    val pointer = rememberPointer(listState) { path -> sorted?.indexOfFirst { it.path == path } ?: -1 }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().height(shot(119f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (searching) {
                SearchLine(
                    "Search a folder\u2026",
                    119f,
                    sorted,
                    { folder, words -> folder.name.contains(words, ignoreCase = true) },
                    { folder ->
                        FoundRow(folder.name, folder.shown) { FolderThumb(folder.path, folder.songs, folder.stamp) }
                    },
                    { pointer.point(it.path) },
                    Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            ShotButton(Icons.Sort, "Sort", 52f) { sorting = true }
            ShotButton(Icons.Gear, "Settings", 54f, onSettings)
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        val reveal = rememberReveal()
        Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal)) {
            val list = sorted
            if (list == null || list.isEmpty()) {
                Label(
                    if (list == null) "Loading\u2026" else "No folders found",
                    Modifier.align(Alignment.Center),
                    color = Grey,
                )
            } else {
                // Letters only make sense while the folders are in name order.
                val scrolls = rememberScrolls(listState)
                val strip = choice / 2 == 0 && scrolls
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(list.size, key = { list[it].path }) { index ->
                        val folder = list[index]
                        FolderLine(
                            folder,
                            pointer.fade(folder.path),
                            extraInfo(folder, TabSettings.folderInfo, choice),
                            // The strip is at the edge and the handle moves over it.
                            if (strip) STRIP_PIXELS - 44f else 0f,
                            onLongClick = { held = folder },
                        ) { onOpen(folder.path) }
                    }
                }
                val name = remember(list) { { i: Int -> SortRules.sortName(SortTag.FOLDER, list[i].name) } }
                if (strip) {
                    LetterStrip(listState, list.size, reveal, choice % 2 == 1, name, 0.dp)
                }
                // After the strip, so that the handle is on top of it.
                Scrollbar(
                    listState,
                    list.size,
                    reveal,
                    Modifier.align(Alignment.CenterEnd),
                    name.takeIf { choice / 2 == 0 },
                    boxEnd = STRIP_PIXELS + 12f,
                )
            }
        }
        if (state.message != null) {
            Label(state.message, Modifier.padding(start = shot(41f), end = shot(41f)), color = Color(0xFFFF8080), lines = 2)
        }
        bar()
    }
    if (sorting) {
        SortBox("Sort folders by\u2026", FOLDER_SORTS, choice, {
            setChoice(it)
            listState.requestScrollToItem(0)
        }) { sorting = false }
    }
    held?.let { folder -> FolderMenu(folder, onPlayer, onOpen = { onOpen(folder.path) }) { held = null } }
    }
}

@Composable
private fun FolderLine(folder: MusicFolder, fade: Modifier, extra: String?, room: Float, onLongClick: () -> Unit, onClick: () -> Unit) {
    Row(
        fade
            .fillMaxWidth()
            .height(shot(157f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = shot(26f), end = shot(58f + room)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FolderThumb(folder.path, folder.songs, folder.stamp)
        Column(Modifier.weight(1f).padding(start = shot(26f))) {
            Label(folder.name, size = shotText(47f), lineHeight = shotText(56f))
            Label(
                folder.shown,
                color = Grey,
                size = shotText(32f),
                lineHeight = shotText(40f),
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (extra != null) Label(extra, color = Grey, size = shotText(32f), lineHeight = shotText(40f))
        }
    }
}

/** The square at the start of a folder row: the folder's cover, else the outline folder. */
@Composable
fun FolderThumb(path: String, songs: List<Song>, stamp: Long, tree: Boolean = false) {
    val context = LocalContext.current
    val artSize = shot(105f)
    val px = with(LocalDensity.current) { artSize.roundToPx() }
    // The second value says that the search is over, so the folder icon does not flash before a cover.
    val art by produceState<Pair<Bitmap?, Boolean>>(null to false, path, stamp) {
        value = Art.folderCover(context, songs, stamp, px, path.takeIf { tree }) to true
    }
    val (cover, looked) = art
    Box(Modifier.size(artSize).clip(RoundedCornerShape(shot(18f))), contentAlignment = Alignment.Center) {
        if (cover != null) {
            Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (looked) {
            Image(Icons.FolderOutline, null, Modifier.size(shot(80f)))
        }
    }
}
