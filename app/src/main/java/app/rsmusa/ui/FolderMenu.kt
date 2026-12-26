package app.rsmusa.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Outlives the menu, which closes before its order is made. */
private val sorting = MainScope()

/** The menu of a folder held down in the folder list. */
@Composable
fun FolderMenu(
    folder: MusicFolder,
    onPlayer: () -> Unit,
    /** Opens the folder's page, for picking its songs there; null where it has none. */
    onOpen: (() -> Unit)? = null,
    /** Set on the hierarchical view, where this row takes the place of renaming. */
    onSetMain: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val start = 77f
    // Its songs in the order its pages show them. Sorted aside: a top folder can hold thousands.
    fun ordered(action: (List<Song>) -> Unit) {
        onClose()
        val app = context.applicationContext
        val songs = folder.songs
        sorting.launch { action(withContext(Dispatchers.Default) { inFolderSorts(app, songs) }) }
    }
    fun act(showPlayer: Boolean, action: (LongArray) -> Unit) {
        ordered {
            action(idsOf(it))
            if (showPlayer) onPlayer()
        }
    }
    Popup(onClose, MenuKind.FOLDER) {
        Label(
            folder.name,
            Modifier.padding(start = shot(63f), top = shot(70f), bottom = shot(35f), end = shot(30f)),
            size = shotText(52f),
            bold = true,
            lines = 2,
        )
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = shot(24f)),
        ) {
            if (onSetMain == null) {
                MenuItem(Icons.Edit, "Rename this folder", start) {
                    onClose()
                    ToRename.ask(folder.path)
                }
            } else {
                MenuItem(Icons.FolderOutline, "Set as main music folder", start) {
                    onClose()
                    onSetMain()
                }
            }
            MenuItem(Icons.Cancel, "Exclude this folder from scanning", start) {
                onClose()
                val path = folder.path
                ToConfirm.ask("Exclude \"${path.substringAfterLast('/')}\" from scanning? The files stay.") {
                    Library.setFolders(Library.chosenFolders, Library.excludedFolders + path)
                }
            }
            MenuDivider(inset = 76f)
            MenuItem(Icons.Shuffle, "Shuffle and play", start) { act(true) { Playback.shuffleAll(it, folder.name) } }
            MenuItem(Icons.AdvancedShuffle, "Advanced shuffle", start) {
                act(false) { ToAdvancedShuffle.ask(it, folder.name) }
            }
            MenuItem(Icons.Play, "Play", start) { act(true) { Playback.play(it, 0, folder.name) } }
            MenuDivider(inset = 76f)
            MenuItem(Icons.Next, "Play after current song", start) { act(false, Playback::playNext) }
            MenuItem(Icons.QueuePlay, "Add to currently playing queue", start) { act(false, Playback::addToQueue) }
            MenuItem(Icons.Queue, "Add to a queue", start) {
                ordered { songs -> ToQueue.ask(songs.map { it.id }) }
            }
            MenuItem(Icons.PlaylistAdd, "Add to playlists", start) {
                ordered { songs -> ToPlaylists.ask(songs.map { it.path }) }
            }
            MenuDivider(inset = 76f)
            MenuItem(Icons.Edit, "Edit tags", start) {
                onClose()
                ToEdit.ask(folder.songs)
            }
            MenuItem(Icons.FolderOutline, "Open in file manager", start) {
                onClose()
                openInFileManager(context, folder.path)
            }
            // Only the folder's own files: moving those of subfolders would mix them all together.
            fun toFolder(copy: Boolean) {
                onClose()
                val own = folder.songs.filter { it.path.substringBeforeLast('/') == folder.path }
                if (own.isEmpty()) {
                    Toast.makeText(context, "No songs directly in this folder", Toast.LENGTH_SHORT).show()
                } else {
                    ToMove.ask(own, copy)
                }
            }
            MenuItem(Icons.FolderMove, "Move to a folder", start) { toFolder(copy = false) }
            MenuItem(Icons.FolderCopy, "Copy to a folder", start) { toFolder(copy = true) }
            MenuItem(Icons.Delete, "Delete permanently", start) {
                onClose()
                val deeper = folder.songs.any { it.path.substringBeforeLast('/') != folder.path }
                val name = folder.path.substringAfterLast('/')
                askDelete(context, folder.songs, if (deeper) " from \"$name\" and its subfolders" else "")
            }
            MenuDivider(inset = 76f)
            MenuItem(Icons.SelectAll, "Select all songs in this folder", start) {
                onClose()
                // The folder's page lists its own songs, not those of folders below it.
                val own = folder.songs.filter { it.path.substringBeforeLast('/') == folder.path }
                if (onOpen == null || own.isEmpty()) {
                    Toast.makeText(context, "No songs directly in this folder", Toast.LENGTH_SHORT).show()
                } else {
                    val selection = selectionOf("folder:${folder.path}")
                    selection.begin()
                    selection.pick(own.mapTo(HashSet()) { it.id })
                    onOpen()
                }
            }
        }
    }
}
