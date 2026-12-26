package app.rsmusa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Playlists
import app.rsmusa.play.PlayState

/** The entries of the Playlists tab. All songs has its own page; the others share [SmartListPage]. */
enum class SmartList(val title: String) {
    ALL("All songs"),
    FAVORITES("Favorites"),
    ADDED("Recently added"),
    PLAYED("Recently played"),
    MOST("Most played"),
    NEVER("Not played"),
}

private fun iconOf(list: SmartList): ImageVector = when (list) {
    SmartList.ALL -> Icons.Playlists
    SmartList.FAVORITES -> Icons.HeartFull
    SmartList.ADDED -> Icons.ClockAdded
    SmartList.PLAYED -> Icons.ClockPlayed
    SmartList.MOST -> Icons.Flame
    SmartList.NEVER -> Icons.Blocked
}

@Composable
fun PlaylistsPage(
    state: PlayState,
    onOpen: (SmartList) -> Unit,
    onOpenOwn: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onPlayer: () -> Unit,
    bar: @Composable () -> Unit,
) {
    val playlists by Playlists.all.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf(false) }
    val box = rememberPlaylistBox()
    val bringIn = rememberM3uImport()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = shot(12f))) {
            for (list in SmartList.entries) {
                Row(
                    Modifier.fillMaxWidth().height(shot(148f)).clickable { onOpen(list) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.padding(start = shot(49f)).size(shot(70f)), contentAlignment = Alignment.Center) {
                        Image(iconOf(list), null, Modifier.fillMaxSize())
                    }
                    Label(list.title, Modifier.padding(start = shot(55f)), size = shotText(48f))
                }
            }
            Label(
                "Your playlists",
                Modifier.padding(start = shot(41f), top = shot(40f), bottom = shot(if (playlists.isEmpty()) 30f else 0f)),
                size = shotText(37f),
                color = Green,
                medium = true,
            )
            for (playlist in playlists) {
                Row(
                    Modifier.fillMaxWidth().height(shot(148f)).combinedClickable(
                        onLongClick = { box.menu = playlist.id },
                        onClick = { onOpenOwn(playlist.id) },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.padding(start = shot(49f)).size(shot(70f)), contentAlignment = Alignment.Center) {
                        Image(Icons.ListRows, null, Modifier.fillMaxSize())
                    }
                    Label(playlist.name, Modifier.weight(1f).padding(start = shot(55f)), size = shotText(48f))
                }
            }
            if (playlists.isNotEmpty()) Spacer(Modifier.height(shot(35f)))
            Outlined("New Playlist", plus = true) { naming = true }
            Box(
                Modifier.padding(top = shot(68f), bottom = shot(60f), end = shot(44f))
                    .fillMaxWidth().height(shot(3f)).background(RowLine),
            )
            Outlined("External playlists", color = Grey, onClick = bringIn)
        }
        if (state.message != null) {
            Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
        }
        bar()
    }
    if (naming) {
        NameBox(onName = {
            Playlists.create(it)
            naming = false
        }) { naming = false }
    }
    PlaylistMenuLayer(
        box,
        onPage = false,
        onEdit = onEdit,
        onPlayer = onPlayer,
        onSelect = { id, ids ->
            val selection = selectionOf("own:$id")
            selection.begin()
            selection.pick(ids.toSet())
            onOpenOwn(id)
        },
    )
    }
}

/** A button with a thin frame, as under the playlists and in the add box; [plus] puts a green + first. */
@Composable
fun Outlined(
    name: String,
    modifier: Modifier = Modifier,
    plus: Boolean = false,
    color: Color = Color.White,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .padding(start = shot(41f))
            .height(shot(98f))
            .border(shot(3f), RowLine, RoundedCornerShape(shot(14f)))
            .clickable(onClick = onClick)
            .padding(horizontal = shot(44f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (plus) {
            Label("+", Modifier.padding(end = shot(36f)), size = shotText(48f), color = Green, medium = true)
        }
        Label(name, size = shotText(36f), color = color, medium = true, spacing = shotText(2f))
    }
}
