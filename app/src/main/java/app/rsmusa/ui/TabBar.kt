package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Places in the bar, as in `Pages.kt`. */
private const val PLAYER_PLACE = 1
private const val MENU_PLACE = 8

/** The tab bar of one page, moved against the swipe so that it seems to stay where it is. */
@Composable
fun StillBar(pager: PagerState, index: Int, pages: List<Int>, onPage: (Int) -> Unit) {
    Box(
        Modifier.graphicsLayer {
            translationX = (pager.currentPage + pager.currentPageOffsetFraction - index) * size.width
        },
        contentAlignment = Alignment.Center,
    ) {
        TabBar(pages.getOrElse(pager.currentPage) { PLAYER_PLACE }, pages + MENU_PLACE, onPage)
    }
}

@Composable
private fun TabBar(page: Int, places: List<Int>, onPage: (Int) -> Unit) {
    val items = listOf(
        Icons.Queue to "Queue",
        Icons.Player to "Player",
        Icons.Folder to "Folders",
        Icons.Album to "Albums",
        Icons.Person to "Artists",
        Icons.Genre to "Genres",
        Icons.Playlists to "Playlists",
        Icons.Search to "Search",
        Icons.MoreVert to "Menu",
    )
    val mark = if (page == PLAYER_PLACE) Color.White else Green
    // The line marking the open tab is on the side away from the screen's edge.
    val line: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().height(2.dp).background(Color(0x33FFFFFF))) {
            for (i in places) {
                Box(Modifier.weight(1f).height(2.dp).background(if (i == page) mark else Color.Transparent))
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        if (!TabBarSettings.top) line()
        Row(Modifier.fillMaxWidth().height(shot(142f)), verticalAlignment = Alignment.CenterVertically) {
            for (i in places) {
                val (icon, name) = items[i]
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    // Over the player's background a solid grey can match it and vanish (light covers).
                    val rest = if (page == PLAYER_PLACE) Color(0x80FFFFFF) else Color(0xFF808080)
                    val tint = if (i == page) Color.White else rest
                    IconButton(icon, name, size = shot(if (icon == Icons.MoreVert) 68f else 64f), tint = tint) {
                        onPage(i)
                    }
                }
            }
        }
        if (TabBarSettings.top) line()
    }
}
