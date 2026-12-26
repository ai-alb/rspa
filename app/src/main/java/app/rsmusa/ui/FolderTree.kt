package app.rsmusa.ui

import android.os.Environment
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.NameOrder
import app.rsmusa.data.Song
import app.rsmusa.data.Songs
import app.rsmusa.data.SortTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One folder of the hierarchical view. [dirs] are the folders directly in it that hold music at any
 * depth, [own] the songs lying in it, [all] those and every song below, both in title order.
 */
class TreeFolder(
    val path: String,
    val name: String,
    val dirs: List<String>,
    val own: List<Song>,
    val all: List<Song>,
    /** How many folders there are below, at any depth. */
    val below: Int,
) {
    /** Changes when a song at or below the folder does. */
    val stamp: Long by lazy { all.fold(0L) { sum, song -> (sum * 31 + song.id) * 31 + song.modified } }

    /** The songs a row cover is looked for in: a few of its own, then a few from further down. */
    fun coverSongs(): List<Song> = (own.take(COVER_TRIES) + all.take(COVER_TRIES)).distinct()
}

/** A folder high up holds thousands of songs; a row does not read them all for one picture. */
private const val COVER_TRIES = 20

/** The folders by path. [top] is the path of the first page: "" when there is more than one storage. */
class FolderTree(val top: String, private val folders: Map<String, TreeFolder>, private val parents: Map<String, String>) {
    /** The folder at [path]; "" is the first page. */
    fun folder(path: String): TreeFolder? = folders[path.ifEmpty { top }]

    /** Where Back goes from [path]; "" for the first page. */
    fun parent(path: String): String = parents[path].orEmpty().let { if (it == top) "" else it }

    /** The same folders with [main] as the first page; this tree if [main] holds no music now. */
    fun startingAt(main: String): FolderTree =
        if (main.isEmpty() || main !in folders) this else FolderTree(main, folders, parents)
}

private var made: Pair<Songs, FolderTree>? = null

private fun folderTree(songs: Songs): FolderTree {
    val phone = Environment.getExternalStorageDirectory().path
    val parents = HashMap<String, String>()
    val dirs = HashMap<String, MutableSet<String>>()
    val own = HashMap<String, MutableList<Song>>()
    val all = HashMap<String, MutableList<Song>>()
    val roots = HashSet<String>()
    // The songs come in title order, so every list made here is in that order too.
    for (song in songs.list) {
        var path = song.path.substringBeforeLast('/')
        val root = storageRoot(path, phone)
        roots.add(root)
        own.getOrPut(path) { ArrayList() }.add(song)
        all.getOrPut(path) { ArrayList() }.add(song)
        while (path != root) {
            val up = path.substringBeforeLast('/')
            parents[path] = up
            dirs.getOrPut(up) { HashSet() }.add(path)
            all.getOrPut(up) { ArrayList() }.add(song)
            path = up
        }
    }
    val order = NameOrder(SortTag.FOLDER)
    val folders = HashMap<String, TreeFolder>()
    fun nameOf(path: String) = if (path in roots) shownPath(path, phone) else path.substringAfterLast('/')
    fun make(path: String): TreeFolder {
        val inside = dirs[path].orEmpty().sortedWith { a, b -> order.compare(nameOf(a), nameOf(b)) }
        val below = inside.sumOf { make(it).below + 1 }
        val folder = TreeFolder(path, nameOf(path), inside, own[path].orEmpty(), all[path].orEmpty(), below)
        folders[path] = folder
        return folder
    }
    val tops = roots.map { make(it) }.sortedBy { it.name }
    val top = tops.singleOrNull()?.path ?: ""
    if (tops.size > 1) {
        folders[""] = TreeFolder(
            "",
            "Folders",
            tops.map { it.path },
            emptyList(),
            songs.list,
            tops.sumOf { it.below + 1 },
        )
    }
    return FolderTree(top, folders, parents)
}

/** The tree of the shown songs, made off the main thread; null until it is ready or if not [wanted]. */
@Composable
fun rememberFolderTree(wanted: Boolean): FolderTree? {
    val songs by Library.songs.collectAsStateWithLifecycle()
    val tree by produceState(made?.second, songs, wanted) {
        val library = songs ?: return@produceState
        if (!wanted) return@produceState
        val last = made
        val tree = if (last != null && last.first === library) {
            last.second
        } else {
            withContext(Dispatchers.Default) { folderTree(library) }
        }
        made = library to tree
        value = tree
    }
    val main = TabSettings.mainFolder
    return remember(tree, main) { tree?.startingAt(main) }
}

/**
 * The page of one folder in the hierarchical view: the folders in it, and a row for its own songs.
 * [onBack] is null on the first page. [folder] is null while the tree is being made.
 */
@Composable
fun FolderTreePage(
    folder: TreeFolder?,
    tree: FolderTree?,
    onBack: (() -> Unit)?,
    onOpen: (String) -> Unit,
    /** Opens the page of the songs directly in the folder at a path. */
    onOwnSongs: (String) -> Unit,
    onSettings: () -> Unit,
    onPlayer: () -> Unit,
    bar: @Composable () -> Unit,
) {
    // The folder whose menu is open.
    var held by remember { mutableStateOf<TreeFolder?>(null) }
    val listState = rememberLazyListState()
    val dirs = remember(folder, tree) { folder?.dirs?.mapNotNull { tree?.folder(it) } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            val head = remember { HeadScroll() }
            head.keep = with(LocalDensity.current) { shot(138f).roundToPx() }
            val pointer = rememberPointer(listState, { head.fold() }) { path -> dirs?.indexOfFirst { it.path == path } ?: -1 }
            Box {
                Column(Modifier.scrollsAway(head)) {
                    Row(
                        Modifier.fillMaxWidth().height(shot(136f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack == null) {
                            Image(Icons.FolderOutline, null, Modifier.padding(start = shot(30f), end = shot(20f)).size(shot(60f)))
                        } else {
                            ShotButton(Icons.Back, "Back", 80f, onBack)
                        }
                        Label(folder?.name.orEmpty(), Modifier.weight(1f), size = shotText(47f), bold = true)
                        ShotButton(Icons.Gear, "Settings", 54f, onSettings)
                    }
                    if (folder != null) {
                        if (folder.path.isNotEmpty()) {
                            Label(
                                shownPath(folder.path),
                                Modifier.padding(horizontal = shot(39f), vertical = shot(15f)),
                                color = Grey,
                                size = shotText(36f),
                                overflow = TextOverflow.MiddleEllipsis,
                            )
                        }
                        val total = remember(folder) { folder.all.sumOf { it.durationMs } }
                        Row(
                            Modifier.fillMaxWidth().height(shot(93f)).padding(start = shot(39f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val count = if (folder.below == 1) "1 subfolder" else "${folder.below} subfolders"
                            Label("$count, ${songCount(folder.all.size)}", color = Grey, size = shotText(37f))
                            Spacer(Modifier.width(shot(33f)))
                            Image(Icons.Stopwatch, "Total time", Modifier.size(shot(37f)), alpha = 0.7f)
                            Spacer(Modifier.width(shot(9f)))
                            Label(time(total), color = Grey, size = shotText(37f))
                        }
                        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
                        Row(
                            Modifier.fillMaxWidth().height(shot(141f)),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShotButton(Icons.MoreBox, "More", 73f) { held = folder }
                        }
                    }
                }
                // Covers what is left of the head once it has scrolled away.
                if (head.small && folder != null) {
                    Column(Modifier.fillMaxWidth().height(shot(138f)).background(Color.Black)) {
                        Row(
                            Modifier.fillMaxWidth().height(shot(136f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onBack == null) {
                                Spacer(Modifier.width(shot(39f)))
                            } else {
                                ShotButton(Icons.Back, "Back", 80f, onBack)
                            }
                            Label(folder.name, Modifier.weight(1f), size = shotText(37f), bold = true)
                            ShotButton(Icons.MoreBox, "More", 73f) { held = folder }
                        }
                        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
                    }
                }
            }
            val reveal = rememberReveal()
            Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal).nestedScroll(head)) {
                val list = dirs
                if (list == null) {
                    // A made tree without the folder: there are no songs.
                    val words = if (tree != null && folder == null) "No folders found" else "Loading\u2026"
                    Label(words, Modifier.align(Alignment.Center), color = Grey)
                } else {
                    val songs = folder?.own?.size ?: 0
                    val ownRow = songs > 0
                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        items(list, key = { it.path }) { dir ->
                            TreeLine(dir.name, dir, pointer.fade(dir.path), onLongClick = { held = dir }) { onOpen(dir.path) }
                        }
                        if (ownRow) {
                            item(key = "") {
                                val words = if (songs == 1) "1 song in this folder" else "$songs songs in this folder"
                                TreeLine(words, null, Modifier, onLongClick = null) { folder?.let { onOwnSongs(it.path) } }
                            }
                        }
                    }
                    Scrollbar(listState, list.size + if (ownRow) 1 else 0, reveal, Modifier.align(Alignment.CenterEnd))
                }
            }
            if (onBack != null) {
                Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
                SearchLine(
                    "Search in this list\u2026",
                    104f,
                    dirs,
                    { dir, words -> dir.name.contains(words, ignoreCase = true) },
                    { dir ->
                        val songs = remember(dir) { dir.coverSongs() }
                        FoundRow(dir.name, songCount(dir.all.size)) {
                            FolderThumb(dir.path, songs, dir.stamp, tree = true)
                        }
                    },
                    { pointer.point(it.path) },
                    Modifier.fillMaxWidth(),
                )
            }
            bar()
        }
        held?.let {
            val name = if (it.path.isEmpty()) "Folders" else it.name
            val menuFolder = MusicFolder(it.path, name, name, it.all, 0L, it.all.size, 0L, 0L)
            // Not for the list of storages, which is no folder.
            val setMain: (() -> Unit)? = if (it.path.isEmpty()) {
                null
            } else {
                {
                    TabSettings.useMainFolder(it.path)
                    onOpen("")
                }
            }
            val select: (() -> Unit)? = if (it.own.isEmpty()) null else ({ onOwnSongs(it.path) })
            FolderMenu(menuFolder, onPlayer, onOpen = select, onSetMain = setMain) { held = null }
        }
    }
}

@Composable
private fun TreeLine(name: String, folder: TreeFolder?, fade: Modifier, onLongClick: (() -> Unit)?, onClick: () -> Unit) {
    Row(
        fade
            .fillMaxWidth()
            .height(shot(152f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = shot(26f), end = shot(58f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (folder != null) {
            val songs = remember(folder) { folder.coverSongs() }
            FolderThumb(folder.path, songs, folder.stamp, tree = true)
        } else {
            Box(Modifier.size(shot(105f)), contentAlignment = Alignment.Center) {
                Image(Icons.FolderOutline, null, Modifier.size(shot(80f)))
            }
        }
        Label(name, Modifier.weight(1f).padding(start = shot(26f)), size = shotText(47f))
    }
}
