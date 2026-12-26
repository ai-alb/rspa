package app.rsmusa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Playlists
import app.rsmusa.play.PlayState
import kotlin.math.abs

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
    // The playlist being dragged by its handle, and how far from its row the finger has taken it.
    var dragged by remember { mutableStateOf<Long?>(null) }
    var moved by remember { mutableFloatStateOf(0f) }
    val rowHeight = with(LocalDensity.current) { shot(148f).toPx() }
    fun drag(id: Long, by: Float) {
        moved += by
        while (abs(moved) > rowHeight / 2) {
            val down = moved > 0
            if (!Playlists.move(id, down)) break
            moved += if (down) -rowHeight else rowHeight
        }
    }
    fun drop() {
        dragged = null
        moved = 0f
        Playlists.saveOrder()
    }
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
                // Keyed, so that a row keeps its drag while it changes places.
                key(playlist.id) {
                    val held = playlist.id == dragged
                    Row(
                        Modifier
                            .zIndex(if (held) 1f else 0f)
                            .graphicsLayer { translationY = if (held) moved else 0f }
                            .fillMaxWidth()
                            .height(shot(148f))
                            .background(if (held) Sheet else Color.Transparent)
                            .combinedClickable(
                                onLongClick = { box.menu = playlist.id },
                                onClick = { onOpenOwn(playlist.id) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.padding(start = shot(49f)).size(shot(70f)), contentAlignment = Alignment.Center) {
                            Image(Icons.ListRows, null, Modifier.fillMaxSize())
                        }
                        Label(playlist.name, Modifier.weight(1f).padding(start = shot(55f)), size = shotText(48f))
                        if (playlists.size > 1) {
                            ReorderHandle(
                                Modifier.pointerInput(playlist.id, rowHeight) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            dragged = playlist.id
                                            moved = 0f
                                        },
                                        onDragEnd = { drop() },
                                        onDragCancel = { drop() },
                                    ) { change, amount ->
                                        change.consume()
                                        drag(playlist.id, amount)
                                    }
                                },
                            )
                        }
                    }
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
