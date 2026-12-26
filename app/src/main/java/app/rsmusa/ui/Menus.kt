package app.rsmusa.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.Stats
import app.rsmusa.play.Playback

val Sheet = Color(0xFF212121)
val Edge = Color(0xFF4D4D4D)
private val ThinLine = Color(0xFF494949)
private val ThickLine = Color(0xFF3C3C3C)

/** A box over the page. Back or a tap outside closes it. */
@Composable
fun Popup(
    onClose: () -> Unit,
    /** Set on a menu whose lines can be hidden in the settings. */
    menu: MenuKind? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .padding(vertical = shot(20f))
                    .width(shot(940f))
                    .background(Sheet, RoundedCornerShape(shot(20f)))
                    .pointerInput(Unit) { detectTapGestures {} },
            ) {
                CompositionLocalProvider(LocalMenuKind provides menu) { content() }
            }
        }
    }
}

/** One line of a menu: icon, then words. */
@Composable
fun MenuItem(icon: ImageVector, name: String, start: Float = 64f, onClick: () -> Unit) {
    val menu = LocalMenuKind.current
    if (menu != null && MenuChoices.hides(menu, name)) return
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = shot(127f))
            .clickable(onClick = onClick)
            .padding(start = shot(start), end = shot(30f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(icon, null, Modifier.size(shot(60f)), alpha = 0.75f)
        Label(name, Modifier.padding(start = shot(55f)), size = shotText(42f), lines = 2)
    }
}

/** A line between two groups of a menu: thick from edge to edge, thin when drawn [inset] from both sides. */
@Composable
fun MenuDivider(inset: Float = 0f, thick: Boolean = inset == 0f) {
    Box(
        Modifier
            .padding(horizontal = shot(inset), vertical = shot(if (thick) 11f else 12f))
            .fillMaxWidth()
            .height(shot(if (thick) 5f else 3f))
            .background(if (thick) ThickLine else ThinLine),
    )
}

/** One choice out of [choices]; picking one closes the box. */
@Composable
fun SortBox(heading: String, choices: List<String>, chosen: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    Popup(onClose) {
        Row(
            Modifier.padding(start = shot(65f), top = shot(70f), bottom = shot(35f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(Icons.Sort, null, Modifier.size(shot(64f)))
            Label(heading, Modifier.padding(start = shot(40f)), size = shotText(52f), medium = true)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            choices.forEachIndexed { i, name ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(133f))
                        .clickable {
                            onPick(i)
                            onClose()
                        }
                        .padding(start = shot(78f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(shot(54f)).border(shot(5f), if (i == chosen) Green else Grey, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (i == chosen) Box(Modifier.size(shot(28f)).background(Green, CircleShape))
                    }
                    Label(name, Modifier.padding(start = shot(73f)), size = shotText(42f), color = Grey)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(Edge))
        Box(Modifier.fillMaxWidth().height(shot(160f)), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.clickable(onClick = onClose).padding(horizontal = shot(64f), vertical = shot(30f))) {
                Label("CANCEL", color = Green, size = shotText(38f), bold = true)
            }
        }
    }
}

/** What is open over a list of songs. */
class Menus {
    /** The name a queue made from this list gets. */
    var queueName = "Queue"

    /** The menu of the whole list. */
    var list by mutableStateOf(false)

    /** Whether that menu offers to edit the tags of all its songs. */
    var tags = true

    /** Whether it offers to move, copy and delete their files: on pages of one folder or group. */
    var files = false

    /** The song whose own menu is open. */
    var row by mutableStateOf<Song?>(null)

    /** The song whose info is shown. */
    var info by mutableStateOf<Song?>(null)

    /** Saves the list as a .csv file; set on the list that offers it (Most played). */
    var csv: (() -> Unit)? = null
}

@Composable
fun MenuLayer(
    menus: Menus,
    selection: Selection,
    ids: LongArray,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    /** Set on the queue page, whose song menu takes the song out of the queue and has no "Play". */
    onRemove: ((Song) -> Unit)? = null,
    /** Set on a playlist's page, whose song menu takes the song out of the playlist. */
    onDrop: ((Song) -> Unit)? = null,
) {
    if (menus.list) ListMenu(menus, selection, ids, onPlayer)
    menus.row?.let { song -> SongMenu(song, menus, onRemove, onDrop) }
    menus.info?.let { song ->
        SongInfo(
            song,
            onFolder = {
                menus.info = null
                onFolder(it, song.id)
            },
        ) { menus.info = null }
    }
}

/** The menu of a whole list of songs. */
@Composable
private fun ListMenu(menus: Menus, selection: Selection, ids: LongArray, onPlayer: () -> Unit) {
    val context = LocalContext.current
    val close = { menus.list = false }
    fun songs(): List<Song> {
        val byId = Library.songs.value?.byId ?: return emptyList()
        return ids.toList().mapNotNull { byId[it] }
    }
    // Closes the menu, then acts on the songs if the list has any.
    fun act(action: (List<Song>) -> Unit) {
        close()
        val all = songs()
        if (all.isNotEmpty()) action(all)
    }
    Popup(close) {
        Label(
            menus.queueName,
            Modifier.padding(start = shot(63f), top = shot(50f), bottom = shot(25f), end = shot(30f)),
            size = shotText(52f),
            bold = true,
            lines = 2,
        )
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = shot(24f)),
        ) {
            MenuItem(Icons.Play, "Play") {
                close()
                if (ids.isNotEmpty()) {
                    Playback.play(ids, 0, menus.queueName)
                    onPlayer()
                }
            }
            MenuItem(Icons.Shuffle, "Shuffle and play") {
                close()
                if (ids.isNotEmpty()) {
                    Playback.shuffleAll(ids, menus.queueName)
                    onPlayer()
                }
            }
            MenuItem(Icons.AdvancedShuffle, "Advanced shuffle") {
                close()
                ToAdvancedShuffle.ask(ids, menus.queueName)
            }
            MenuDivider(inset = 76f)
            MenuItem(Icons.Next, "Play after current song") {
                close()
                Playback.playNext(ids)
            }
            MenuItem(Icons.QueuePlay, "Add to currently playing queue") {
                close()
                Playback.addToQueue(ids)
            }
            MenuItem(Icons.Queue, "Add to a queue") { act { all -> ToQueue.ask(all.map { it.id }) } }
            MenuItem(Icons.PlaylistAdd, "Add to playlists") { act { all -> ToPlaylists.ask(all.map { it.path }) } }
            MenuDivider(inset = 76f)
            if (menus.tags) MenuItem(Icons.Edit, "Edit tags") { act { ToEdit.ask(it) } }
            if (menus.files) {
                MenuItem(Icons.FolderMove, "Move to a folder") { act { ToMove.ask(it) } }
                MenuItem(Icons.FolderCopy, "Copy to a folder") { act { ToMove.ask(it, copy = true) } }
                MenuItem(Icons.Delete, "Delete permanently") { act { askDelete(context, it) } }
            }
            MenuItem(Icons.SelectAll, "Select multiple") {
                close()
                selection.begin()
            }
            menus.csv?.let { export ->
                MenuItem(Icons.Save, "Export to CSV file") {
                    close()
                    export()
                }
            }
        }
    }
}

/** The menu of one song in a list. */
@Composable
private fun SongMenu(
    song: Song,
    menus: Menus,
    onRemove: ((Song) -> Unit)?,
    onDrop: ((Song) -> Unit)?,
) {
    val context = LocalContext.current
    val close = { menus.row = null }
    val one = longArrayOf(song.id)
    val start = 77f
    val preview = {
        close()
        Previewing.song = song
    }
    Popup(close, MenuKind.SONG) {
        SongHeader(song)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = shot(24f)),
        ) {
            MenuItem(Icons.Info, "Song info", start) {
                close()
                menus.info = song
            }
            if (onRemove != null) {
                MenuItem(Icons.Remove, "Remove from this queue", start) {
                    close()
                    onRemove(song)
                }
            } else if (onDrop != null) {
                MenuItem(Icons.Remove, "Remove from this playlist", start) {
                    close()
                    onDrop(song)
                }
            }
            MenuDivider(inset = 76f)
            MenuItem(Icons.Next, "Play after current song", start) {
                close()
                Playback.playNext(one)
            }
            if (onRemove == null) {
                MenuItem(Icons.QueuePlay, "Add to currently playing queue", start) {
                    close()
                    Playback.addToQueue(one)
                }
            }
            MenuItem(Icons.Queue, "Add to a queue", start) {
                close()
                ToQueue.ask(listOf(song.id))
            }
            MenuItem(Icons.PlaylistAdd, "Add to playlists", start) {
                close()
                ToPlaylists.ask(listOf(song.path))
            }
            MenuDivider(inset = 76f)
            if (onRemove != null) {
                MenuItem(Icons.Preview, "Preview", start, preview)
                MenuItem(Icons.StopAfter, "Stop after this song", start) {
                    close()
                    val set = Playback.toggleStopAfter(song.id)
                    val said = if (set) "Will stop after this song" else "Will not stop after this song"
                    Toast.makeText(context, said, Toast.LENGTH_SHORT).show()
                }
            }
            // In a queue it came above, with "Stop after this song".
            if (onRemove == null) MenuItem(Icons.Preview, "Preview", start, preview)
            MenuItem(Icons.Edit, "Edit tags", start) {
                close()
                ToEdit.ask(song)
            }
            MenuItem(Icons.FolderOutline, "Open in file manager", start) {
                close()
                openInFileManager(context, song)
            }
            MenuItem(Icons.FolderMove, "Move to a folder", start) {
                close()
                ToMove.ask(listOf(song))
            }
            if (onDrop != null) {
                MenuItem(Icons.Share, "Share", start) {
                    close()
                    share(context, listOf(song))
                }
            } else {
                MenuItem(Icons.FolderCopy, "Copy to a folder", start) {
                    close()
                    ToMove.ask(listOf(song), copy = true)
                }
            }
            MenuItem(Icons.Copy, "Duplicate song", start) {
                close()
                duplicateSong(context, song)
            }
            MenuItem(Icons.Delete, "Delete permanently", start) {
                close()
                askDelete(context, listOf(song))
            }
        }
    }
}

/** A song menu's top: the song's name, a short upright line, and its favourite heart. */
@Composable
private fun SongHeader(song: Song) {
    val stats by Stats.all.collectAsStateWithLifecycle()
    val favorite = stats[song.path]?.favorite == true
    Row(
        Modifier.fillMaxWidth().padding(top = shot(30f), bottom = shot(6f), end = shot(10f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(
            song.shownTitle,
            Modifier.weight(1f).padding(start = shot(27f), end = shot(20f)),
            size = shotText(52f),
            medium = true,
            lines = 2,
        )
        Box(Modifier.size(shot(2f), shot(63f)).background(Edge))
        TipBox("Favourite", { Stats.toggleFavorite(song.path) }, Modifier.size(shot(143f), shot(115f))) {
            Image(
                if (favorite) Icons.HeartFull else Icons.Heart,
                "Favourite",
                Modifier.size(shot(66f)),
            )
        }
    }
}

/** Opens the "Most played" list from wherever it is offered. */
val LocalOpenMost = staticCompositionLocalOf<() -> Unit> { {} }

/** The player's "More" menu. */
@Composable
fun PlayerMenu(song: Song?, onInfo: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val openMost = LocalOpenMost.current
    Popup(onClose, MenuKind.NOW_PLAYING) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = shot(25f)),
        ) {
            val start = 77f
            MenuItem(Icons.Info, "Song info", start) {
                onClose()
                onInfo()
            }
            if (song != null) FavoriteItem(song, start, onClose)
            MenuDivider(inset = 76f)
            MenuItem(Icons.QueuePlay, "Add to a queue", start) {
                onClose()
                if (song != null) ToQueue.ask(listOf(song.id))
            }
            MenuItem(Icons.PlaylistAdd, "Add to playlists", start) {
                onClose()
                if (song != null) ToPlaylists.ask(listOf(song.path))
            }
            MenuDivider(inset = 76f)
            MenuItem(Icons.Edit, "Edit tags", start) {
                onClose()
                if (song != null) ToEdit.ask(song)
            }
            MenuItem(Icons.FolderOutline, "Open in file manager", start) {
                onClose()
                if (song != null) openInFileManager(context, song)
            }
            MenuItem(Icons.FolderMove, "Move to a folder", start) {
                onClose()
                if (song != null) ToMove.ask(listOf(song))
            }
            MenuItem(Icons.FolderCopy, "Copy to a folder", start) {
                onClose()
                if (song != null) ToMove.ask(listOf(song), copy = true)
            }
            MenuItem(Icons.Copy, "Duplicate song", start) {
                onClose()
                if (song != null) duplicateSong(context, song)
            }
            MenuItem(Icons.Delete, "Delete permanently", start) {
                onClose()
                if (song != null) askDelete(context, listOf(song))
            }
            Label(
                "#RSMUSA",
                Modifier.padding(start = shot(34f), top = shot(24f), bottom = shot(8f)),
                size = shotText(38f),
                color = Grey,
                medium = true,
            )
            // No gap under this line: the next row starts at it.
            Box(Modifier.padding(horizontal = shot(13f)).fillMaxWidth().height(shot(5f)).background(ThickLine))
            MenuItem(Icons.Flame, "Most played", start) {
                onClose()
                openMost()
            }
        }
    }
}

/** Adds the song to the favorites, or takes it out if it is one. */
@Composable
private fun FavoriteItem(song: Song, start: Float = 64f, onDone: () -> Unit) {
    val stats by Stats.all.collectAsStateWithLifecycle()
    val favorite = stats[song.path]?.favorite == true
    val name = if (favorite) "Remove from favorites" else "Add to favorites"
    MenuItem(if (favorite) Icons.Heart else Icons.HeartFull, name, start) {
        Stats.toggleFavorite(song.path)
        onDone()
    }
}
