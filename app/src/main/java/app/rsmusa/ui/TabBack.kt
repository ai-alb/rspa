package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.rsmusa.play.Behaviour
import kotlinx.coroutines.launch

/**
 * Back from a tab's first page: to the tabs seen before, or to the player at [player], as the
 * settings say. Returns true while the bar that asks for a second Back should show. A page's own
 * back handlers are added later, so they come first.
 */
@Composable
fun TabBack(pager: PagerState, player: Int, pages: List<Int>, toPlayer: () -> Unit): Boolean {
    val scope = rememberCoroutineScope()
    // The tabs seen, each once, the shown one last.
    // Forgotten when the tabs are arranged anew: it holds places in the pager.
    var trail by rememberSaveable(pages.joinToString()) { mutableStateOf(intArrayOf(player)) }
    LaunchedEffect(pager.settledPage, pages) {
        val page = pager.settledPage
        trail = (trail.filter { it != page } + page).toIntArray()
    }
    val history = Behaviour.backThroughTabs
    BackHandler(enabled = history && trail.size > 1) {
        val before = trail.copyOf(trail.size - 1)
        trail = before
        scope.launch { pager.scrollToPage(before.last()) }
    }
    BackHandler(enabled = !history && pager.currentPage != player, onBack = toPlayer)
    // Nowhere left to go back to: the next Back leaves the app.
    val last = if (history) trail.size <= 1 else pager.currentPage == player
    return BackToExit(last && Behaviour.confirmExit)
}
