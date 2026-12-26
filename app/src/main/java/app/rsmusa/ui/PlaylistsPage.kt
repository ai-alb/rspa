package app.rsmusa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
fun PlaylistsPage(state: PlayState, onOpen: (SmartList) -> Unit, bar: @Composable () -> Unit) {
    val context = LocalContext.current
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
                Modifier.padding(start = shot(41f), top = shot(40f), bottom = shot(30f)),
                size = shotText(37f),
                color = Green,
                bold = true,
            )
            Outlined("+  New Playlist") { later(context) }
            Box(Modifier.padding(vertical = shot(48f)).fillMaxWidth().height(shot(2f)).background(RowLine))
            Outlined("External playlists") { later(context) }
        }
        if (state.message != null) {
            Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
        }
        bar()
    }
}

@Composable
private fun Outlined(name: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(start = shot(41f))
            .border(shot(3f), RowLine, RoundedCornerShape(shot(14f)))
            .clickable(onClick = onClick)
            .padding(horizontal = shot(44f), vertical = shot(28f)),
    ) {
        Label(name, size = shotText(36f), bold = true)
    }
}
