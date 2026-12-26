package app.rsmusa.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextDecoration
import kotlin.math.abs

/** Stands in the order of tabs for the line under which tabs are hidden. */
private const val HIDE = -1

/** The tabs the user may move or hide, by their place in the bar: Folders, Albums, Artists, Genres. */
private val MOVABLE = listOf(2, 3, 4, 5)
private val NAMES = mapOf(2 to "Folders", 3 to "Albums", 4 to "Artists", 5 to "Genres")
private val ICONS = mapOf(2 to Icons.Folder, 3 to Icons.Album, 4 to Icons.Person, 5 to Icons.Genre)

/** Where the tab bar is and which tabs it has. */
object TabBarSettings {
    private const val TOP = "tabs_top"
    private const val ORDER = "tabs_order"

    private lateinit var prefs: SharedPreferences

    var top by mutableStateOf(false)
        private set

    /** The movable tabs in order, with [HIDE] among them. */
    var order by mutableStateOf(MOVABLE + HIDE)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
        top = prefs.getBoolean(TOP, false)
        val kept = prefs.getString(ORDER, null)?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty()
        order = if (kept.sorted() == (MOVABLE + HIDE).sorted()) kept else MOVABLE + HIDE
    }

    /** The pages there are, in bar order: Queue, Player, the shown tabs, Playlists, Search. */
    fun pages(): List<Int> = listOf(0, 1) + order.takeWhile { it != HIDE } + listOf(6, 7)

    fun useTop(on: Boolean) {
        top = on
        prefs.edit().putBoolean(TOP, on).apply()
    }

    fun useOrder(tabs: List<Int>) {
        order = tabs
        prefs.edit().putString(ORDER, tabs.joinToString(",")).apply()
    }
}

/** Drag a tab by its handle; below the line it is hidden. Nothing changes until SAVE. */
@Composable
fun ArrangeTabsBox(onClose: () -> Unit) {
    var tabs by remember { mutableStateOf(TabBarSettings.order) }
    val step = shot(125f)
    Popup(onClose) {
        Label(
            "Arrange tabs",
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(52f),
            bold = true,
        )
        // Scrolls where the screen is too low for all rows, as in landscape.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            FixedTab(Icons.Queue, "Queues")
            FixedTab(Icons.Player, "Now playing")
            for (tab in tabs) {
                key(tab) {
                    if (tab == HIDE) {
                        // Playlists is always shown, so it stays over the line.
                        FixedTab(Icons.Playlists, "Playlists")
                        Box(Modifier.fillMaxWidth().height(step).padding(start = shot(39f)), Alignment.CenterStart) {
                            Label(
                                "Tabs below this position will be hidden.",
                                size = shotText(37f),
                                color = Grey,
                                decoration = TextDecoration.Underline,
                            )
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().height(step), verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                Modifier
                                    .pointerInput(tab) {
                                        var moved = 0f
                                        detectVerticalDragGestures(onDragStart = { moved = 0f }) { change, amount ->
                                            change.consume()
                                            moved += amount
                                            val height = step.toPx()
                                            val from = tabs.indexOf(tab)
                                            val to = when {
                                                moved > 0 -> from + 1
                                                else -> from - 1
                                            }
                                            if (to in tabs.indices) {
                                                // The hide line has the Playlists row with it.
                                                val span = if (tabs[to] == HIDE) height * 2 else height
                                                if (abs(moved) > span / 2) {
                                                    tabs = tabs.toMutableList().apply { add(to, removeAt(from)) }
                                                    moved -= span * (to - from)
                                                }
                                            }
                                        }
                                    }
                                    .padding(horizontal = shot(44f), vertical = shot(45f)),
                                verticalArrangement = Arrangement.spacedBy(shot(10f)),
                            ) {
                                repeat(2) { Box(Modifier.size(shot(40f), shot(6f)).background(Color.White)) }
                            }
                            TabName(ICONS.getValue(tab), NAMES[tab].orEmpty())
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton("SAVE") {
                TabBarSettings.useOrder(tabs)
                onClose()
            }
        }
    }
}

/** A tab that stays where it is. */
@Composable
private fun FixedTab(icon: ImageVector, name: String) {
    Row(Modifier.fillMaxWidth().height(shot(125f)), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(shot(128f)))
        TabName(icon, name)
    }
}

@Composable
private fun TabName(icon: ImageVector, name: String) {
    Image(icon, null, Modifier.size(shot(56f)), colorFilter = ColorFilter.tint(Grey))
    Spacer(Modifier.width(shot(47f)))
    Label(name, size = shotText(42f))
}
