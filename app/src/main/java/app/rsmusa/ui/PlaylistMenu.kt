package app.rsmusa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Playlists
import app.rsmusa.data.Song
import app.rsmusa.play.Playback

/** What is open about a playlist: each holds the playlist's id, or null. */
class PlaylistBox(exporting: Long? = null) {
    var menu by mutableStateOf<Long?>(null)
    var rename by mutableStateOf<Long?>(null)
    var remove by mutableStateOf<Long?>(null)

    /** The playlist being saved to a file. Kept while the system's save box is open. */
    var exporting by mutableStateOf(exporting)
}

@Composable
fun rememberPlaylistBox(): PlaylistBox = rememberSaveable(
    saver = Saver<PlaylistBox, Long>(save = { it.exporting ?: -1L }, restore = { PlaylistBox(it.takeIf { id -> id >= 0 }) }),
) { PlaylistBox() }

/** The menu of a playlist and the boxes it opens. [onPage] is true on the playlist's own page. */
@Composable
fun PlaylistMenuLayer(
    box: PlaylistBox,
    onPage: Boolean,
    onEdit: (Long) -> Unit,
    onPlayer: () -> Unit,
    onSelect: (Long, LongArray) -> Unit,
    onRemoved: () -> Unit = {},
) {
    val context = LocalContext.current
    val playlists by Playlists.all.collectAsStateWithLifecycle()
    val library by Library.songs.collectAsStateWithLifecycle()
    fun playlist(id: Long?) = playlists.firstOrNull { it.id == id }

    // The songs of the playlist that is in use, in its order.
    val wanted = box.menu ?: box.exporting
    val songs: List<Song> = remember(library, playlists, wanted) {
        val paths = playlist(wanted)?.paths ?: return@remember emptyList()
        val byPath = library?.all.orEmpty().associateBy { it.path }
        paths.mapNotNull { byPath[it] }
    }
    // Held here, not in the menu: the menu is gone while the save box is open.
    val export = rememberM3uExport(songs, playlist(box.exporting)?.name ?: "Playlist")
    var saveNow by remember { mutableStateOf(false) }
    // One step later, so that the save box gets this playlist's songs and name.
    LaunchedEffect(saveNow) {
        if (saveNow) {
            saveNow = false
            export()
        }
    }

    playlist(box.menu)?.let { list ->
        val ids = idsOf(songs)
        val close = { box.menu = null }
        fun item(act: () -> Unit) = {
            act()
            close()
        }
        Popup(close) {
            Label(
                list.name,
                Modifier.padding(start = shot(63f), top = shot(55f), bottom = shot(30f)),
                size = shotText(48f),
                medium = true,
            )
            // An empty playlist has nothing to play or export: it can only be renamed or removed.
            val empty = list.paths.isEmpty()
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = shot(24f))) {
                if (!empty) {
                    MenuItem(Icons.Export, "Export as .M3U file", onClick = item {
                        box.exporting = list.id
                        saveNow = true
                    })
                }
                MenuItem(Icons.Edit, "Rename playlist", onClick = item { box.rename = list.id })
                // The playlist's own page has its Edit button instead.
                if (!onPage && !empty) MenuItem(Icons.EditList, "Edit playlist", onClick = item { onEdit(list.id) })
                MenuItem(Icons.Remove, "Remove playlist", onClick = item {
                    // Nothing is lost with an empty one, so there is no question.
                    if (empty) {
                        Playlists.remove(list.id)
                        dropPlaylistShortcut(context, list.id)
                        onRemoved()
                    } else {
                        box.remove = list.id
                    }
                })
                if (!empty) {
                    MenuItem(Icons.Shortcut, "Add shortcut to HomeScreen", onClick = item { addPlaylistShortcut(context, list.id, list.name) })
                    MenuDivider()
                    if (!onPage) {
                        MenuItem(Icons.Shuffle, "Shuffle and play", onClick = item {
                            if (ids.isNotEmpty()) {
                                Playback.shuffleAll(ids, list.name)
                                onPlayer()
                            }
                        })
                    }
                    MenuItem(Icons.AdvancedShuffle, "Advanced shuffle", onClick = item { later(context) })
                    MenuItem(Icons.Play, "Play", onClick = item {
                        if (ids.isNotEmpty()) {
                            Playback.play(ids, 0, list.name)
                            onPlayer()
                        }
                    })
                    MenuDivider(inset = 63f)
                    MenuItem(Icons.Next, "Play after current song", onClick = item { Playback.playNext(ids) })
                    MenuItem(Icons.QueuePlay, "Add to currently playing queue", onClick = item { Playback.addToQueue(ids) })
                    MenuItem(Icons.Queue, "Add to a queue", onClick = item { ToQueue.ask(songs.map { it.id }) })
                    MenuItem(Icons.PlaylistAdd, "Add to playlists", onClick = item { ToPlaylists.ask(songs.map { it.path }) })
                    MenuDivider(inset = 63f)
                    MenuItem(Icons.Edit, "Edit tags", onClick = item { later(context) })
                    MenuItem(Icons.Speed, "Play speed and Pitch", onClick = item { later(context) })
                    MenuItem(Icons.Share, "Share", onClick = item { share(context, songs) })
                    MenuDivider(inset = 63f)
                    MenuItem(
                        Icons.SelectAll,
                        if (onPage) "Select multiple" else "select all from this list",
                        onClick = item { onSelect(list.id, if (onPage) LongArray(0) else ids) },
                    )
                }
            }
        }
    }
    playlist(box.rename)?.let { list ->
        NameBox(
            onName = {
                Playlists.rename(list.id, it)
                renamePlaylistShortcut(context, list.id, it)
                box.rename = null
            },
            title = "Name of playlist",
            start = list.name,
            ok = "RENAME",
        ) { box.rename = null }
    }
    playlist(box.remove)?.let { list ->
        Popup({ box.remove = null }) {
            Label(
                "Do you want to remove this playlist?",
                Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(30f)),
                size = shotText(42f),
                lines = 3,
            )
            Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
                Spacer(Modifier.weight(1f))
                BoxButton("NO") { box.remove = null }
                BoxButton("YES") {
                    box.remove = null
                    Playlists.remove(list.id)
                    dropPlaylistShortcut(context, list.id)
                    onRemoved()
                }
            }
        }
    }
}
