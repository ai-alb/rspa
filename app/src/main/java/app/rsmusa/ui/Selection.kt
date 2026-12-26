package app.rsmusa.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.rsmusa.data.Song
import app.rsmusa.data.Stats
import app.rsmusa.play.Playback
import kotlinx.coroutines.withContext

private const val PREFS = "ui"
private const val CLOSE_AFTER = "close_selection"

/**
 * The songs picked in one list. [active] stays on until it is cancelled or the last pick is taken
 * out. It can be on with none picked only when it was started that way.
 */
class Selection {
    var active by mutableStateOf(false)
        private set
    var ids by mutableStateOf(emptySet<Long>())
        private set

    /** Changes what is picked. Taking out the last one ends the picking. */
    fun pick(next: Set<Long>) {
        val emptied = ids.isNotEmpty() && next.isEmpty()
        ids = next
        if (emptied) active = false
    }

    fun start(id: Long) {
        active = true
        ids = ids + id
    }

    /** Starts with nothing picked. */
    fun begin() {
        active = true
    }

    fun toggle(id: Long) {
        pick(if (id in ids) ids - id else ids + id)
    }

    fun clear() {
        active = false
        ids = emptySet()
    }
}

private val kept = HashMap<String, Selection>()

/** The picking of [list]. Kept apart from its page, so that it outlives a move to another tab. */
fun selectionOf(list: String): Selection = kept.getOrPut(list) { Selection() }

/** Room under the list, so that its last rows can be scrolled clear of the selection card. */
@Composable
fun selectionSpace(selection: Selection): Dp = if (selection.active) shot(160f) else 0.dp

private val PressedCard = Color(0xFF366648)
private const val SLIDE_MS = 200

/** The card over the bottom of a list while songs are picked, and what it opens. */
@Composable
fun SelectionLayer(
    selection: Selection,
    list: List<Song>,
    onPlayer: () -> Unit,
    /** Set on the queue page: the options then start with removing from it. */
    onRemove: ((Set<Long>) -> Unit)? = null,
) {
    // 0 with the card in place, 1 with it below the screen.
    val away = remember { Animatable(if (selection.active) 0f else 1f) }
    LaunchedEffect(selection.active) {
        val easing = if (selection.active) LinearOutSlowInEasing else FastOutLinearInEasing
        // Slides with phone animations off too, as the other measured motions do.
        withContext(FullMotion) {
            away.animateTo(if (selection.active) 0f else 1f, tween(SLIDE_MS, easing = easing))
        }
    }
    val gone by remember { derivedStateOf { away.value >= 1f } }
    if (!selection.active && gone) return
    var advanced by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    // The list of picked songs and the menus go when the picking ends.
    LaunchedEffect(selection.active) {
        if (!selection.active) {
            advanced = false
            options = false
            expanded = false
        }
    }
    // In list order; songs that have left the list are not counted.
    val picked = remember(list, selection.ids) { list.filter { it.id in selection.ids } }
    // The card sits this far above the lower edge: the bottom bar, if it is there, and a gap.
    val above = shot(if (TabBarSettings.top) 48f else 190f) + 2.dp

    BackHandler(enabled = selection.active) {
        when {
            options -> options = false
            advanced -> advanced = false
            expanded -> expanded = false
            else -> selection.clear()
        }
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        val shape = RoundedCornerShape(shot(20f))
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    translationY = away.value * size.height
                    alpha = 1f - away.value / 2
                }
                .padding(start = shot(33f), end = shot(33f), bottom = above)
                .fillMaxWidth()
                .background(Sheet, shape)
                .border(shot(4f), Edge, shape)
                // Taps on the card do not reach the list under it.
                .pointerInput(Unit) { detectTapGestures {} },
        ) {
            val head = remember { MutableInteractionSource() }
            val headPressed by head.collectIsPressedAsState()
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(shot(75f))
                    .background(if (headPressed) PressedCard else Color.Transparent, shape)
                    .clickable(head, null) {
                        advanced = false
                        expanded = !expanded
                    },
            ) {
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    val songs = if (picked.size == 1) "song" else "songs"
                    Label("${picked.size} $songs selected", size = shotText(39f))
                    Spacer(Modifier.width(shot(14f)))
                    Image(Icons.Stopwatch, "Total time", Modifier.size(shot(34f)))
                    Spacer(Modifier.width(shot(9f)))
                    Label(time(picked.sumOf { it.durationMs }), size = shotText(39f))
                }
                Image(
                    Icons.ExpandLess,
                    if (expanded) "Collapse" else "Expand",
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = shot(16f))
                        .size(shot(48f))
                        .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
                )
            }
            if (expanded) {
                Box(Modifier.fillMaxWidth().height(shot(2f)).background(Edge))
                PickedList(picked, selection)
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(Edge))
            Row(Modifier.fillMaxWidth().height(shot(137f))) {
                CardButton(Icons.MoreBox, "Options", Modifier.weight(1f)) {
                    advanced = false
                    if (picked.isNotEmpty()) options = true
                }
                CardButton(Icons.SelectAll, "advanced select", Modifier.weight(1f)) {
                    expanded = false
                    advanced = !advanced
                }
                CardButton(Icons.Cancel, "Cancel", Modifier.weight(1f)) { selection.clear() }
            }
        }
        if (advanced) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { advanced = false } })
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = above + shot(141f))
                    .width(shot(840f))
                    .background(Sheet, RoundedCornerShape(shot(8f)))
                    .padding(vertical = shot(20f)),
            ) {
                fun repick(change: () -> Set<Long>) {
                    selection.pick(change())
                    advanced = false
                }
                val all = { list.mapTo(LinkedHashSet()) { it.id } }
                MenuItem(Icons.SelectAll, "select all from this list") { repick { selection.ids + all() } }
                MenuItem(Icons.Deselect, "deselect all from this list") { repick { selection.ids - all() } }
                MenuItem(Icons.SelectBetween, "select songs in-between first and last selected songs") {
                    repick {
                        val first = list.indexOfFirst { it.id in selection.ids }
                        val last = list.indexOfLast { it.id in selection.ids }
                        if (first < 0) {
                            selection.ids
                        } else {
                            selection.ids + list.subList(first, last + 1).map { it.id }
                        }
                    }
                }
                MenuItem(Icons.SelectInvert, "invert selection") {
                    repick {
                        val every = all()
                        (selection.ids - every) + (every - selection.ids)
                    }
                }
            }
        }
    }
    if (options && picked.isNotEmpty()) {
        Options(picked, selection, onPlayer, onRemove) { options = false }
    }
}

/** The picked songs by name, in the order picked; a press on one takes it out. */
@Composable
private fun PickedList(picked: List<Song>, selection: Selection) {
    val shown = remember(picked) {
        val byId = picked.associateBy { it.id }
        selection.ids.mapNotNull { byId[it] }
    }
    LazyColumn(Modifier.fillMaxWidth().height(shot(528f))) {
        items(shown, key = { it.id }) { song ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(shot(105f))
                    .clickable { selection.toggle(song.id) }
                    .padding(horizontal = shot(43f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(Icons.Remove, "Remove", Modifier.size(shot(44f)))
                Label(song.shownTitle, Modifier.padding(start = shot(23f)), color = Grey, size = shotText(46f))
            }
        }
    }
}

@Composable
private fun CardButton(icon: ImageVector, name: String, modifier: Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Column(
        modifier
            .height(shot(137f))
            .background(if (pressed) PressedCard else Color.Transparent)
            .clickable(press, null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(shot(14f)))
        Image(icon, null, Modifier.size(shot(64f)))
        Spacer(Modifier.height(shot(10f)))
        Label(name, size = shotText(36f))
    }
}

/** Everything that can be done with the picked songs. */
@Composable
private fun Options(
    picked: List<Song>,
    selection: Selection,
    onPlayer: () -> Unit,
    onRemove: ((Set<Long>) -> Unit)?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var closeAfter by remember { mutableStateOf(prefs.getBoolean(CLOSE_AFTER, true)) }

    // Not kept: asked for each time.
    var shuffled by remember { mutableStateOf(false) }

    /** The picked songs as they are handed on by the choices under `Shuffle and then`. */
    fun handed(): List<Song> = if (shuffled) picked.shuffled() else picked

    fun act(action: (LongArray) -> Unit, showPlayer: Boolean = false, songs: List<Song> = picked) {
        action(LongArray(songs.size) { songs[it].id })
        onClose()
        if (closeAfter) selection.clear()
        if (showPlayer) onPlayer()
    }

    CompositionLocalProvider(LocalMenuKind provides MenuKind.MULTI) {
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
                    .background(Sheet, RoundedCornerShape(shot(28f)))
                    .pointerInput(Unit) { detectTapGestures {} },
            ) {
                val songs = if (picked.size == 1) "song" else "songs"
                Label(
                    "Options for ${picked.size} selected $songs",
                    Modifier.padding(start = shot(63f), top = shot(70f), bottom = shot(35f)),
                    size = shotText(52f),
                    bold = true,
                )
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    if (onRemove != null) {
                        MenuItem(Icons.Remove, "Remove from this queue") {
                            act({
                                val gone = it.toSet()
                                onRemove(gone)
                                selection.pick(selection.ids - gone)
                            })
                        }
                        MenuDivider()
                    }
                    MenuItem(Icons.Play, "Play") { act({ Playback.play(it, 0, "Selected songs") }, true) }
                    MenuItem(Icons.Shuffle, "Shuffle and play") { act({ Playback.shuffleAll(it, "Selected songs") }, true) }
                    MenuItem(Icons.AdvancedShuffle, "Advanced shuffle") {
                        // The picks stay until a kind is chosen: leaving the box loses nothing.
                        ToAdvancedShuffle.ask(LongArray(picked.size) { picked[it].id }, "Selected songs") {
                            if (closeAfter) selection.clear()
                        }
                        onClose()
                    }
                    MenuDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(shot(120f))
                            .clickable { shuffled = !shuffled }
                            .padding(horizontal = shot(64f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Dimmer than the rows around it, as the reference: it heads the ones below.
                        CheckMark(shuffled, off = Color(0xFF898989))
                        Label(
                            "Shuffle and then:",
                            Modifier.padding(start = shot(58f)),
                            size = shotText(36f),
                            color = Grey,
                            bold = true,
                        )
                    }
                    MenuItem(Icons.Next, "Play after current song") {
                        act(Playback::playNext, songs = handed())
                    }
                    MenuItem(Icons.QueuePlay, "Add to currently playing queue") {
                        act(Playback::addToQueue, songs = handed())
                    }
                    MenuItem(Icons.Queue, "Add to a queue") {
                        act({ ToQueue.ask(handed().map { it.id }) })
                    }
                    MenuItem(Icons.PlaylistAdd, "Add to playlists") {
                        act({ ToPlaylists.ask(handed().map { it.path }) })
                    }
                    MenuDivider()
                    MenuItem(Icons.HeartFull, "Add to favorites") {
                        act({ Stats.setFavorite(picked.map { it.path }, true) })
                    }
                    MenuItem(Icons.Heart, "Remove from favorites") {
                        act({ Stats.setFavorite(picked.map { it.path }, false) })
                    }
                    MenuDivider(inset = 63f)
                    MenuItem(Icons.Edit, "Edit tags") {
                        // The picks stay: leaving the editor loses nothing.
                        ToEdit.ask(picked)
                        onClose()
                    }
                    MenuItem(Icons.FolderMove, "Move to a folder") {
                        // The picks stay until a folder is chosen: leaving the box loses nothing.
                        ToMove.ask(picked) { if (closeAfter) selection.clear() }
                        onClose()
                    }
                    MenuItem(Icons.FolderCopy, "Copy to a folder") {
                        ToMove.ask(picked, copy = true) { if (closeAfter) selection.clear() }
                        onClose()
                    }
                    MenuItem(Icons.History, "Clear playback history") {
                        val paths = picked.map { it.path }
                        val count = if (paths.size == 1) "1 song" else "${paths.size} songs"
                        ToConfirm.ask("Clear playback history of $count?") {
                            Stats.clearHistory(paths)
                            if (closeAfter) selection.clear()
                        }
                        onClose()
                    }
                    MenuItem(Icons.Delete, "Delete permanently") {
                        // The picks stay until the answer: "NO" must lose nothing.
                        askDelete(context, picked) { gone -> selection.pick(selection.ids - gone) }
                        onClose()
                    }
                }
                Box(Modifier.fillMaxWidth().height(shot(2f)).background(Edge))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(130f))
                        .clickable {
                            closeAfter = !closeAfter
                            prefs.edit().putBoolean(CLOSE_AFTER, closeAfter).apply()
                        }
                        .padding(horizontal = shot(18f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckMark(closeAfter)
                    Label(
                        "Close selection process after an option is selected",
                        Modifier.padding(start = shot(20f)),
                        size = shotText(34f),
                        lines = 2,
                    )
                }
            }
        }
    }
    }
}

@Composable
fun CheckMark(on: Boolean, off: Color = Grey) {
    val box = RoundedCornerShape(shot(6f))
    val look = if (on) Modifier.background(Green, box) else Modifier.border(shot(5f), off, box)
    Box(Modifier.size(shot(48f)).then(look), contentAlignment = Alignment.Center) {
        if (on) Image(Icons.Check, "Checked", Modifier.size(shot(44f)), colorFilter = black())
    }
}

private fun black() = ColorFilter.tint(Color.Black)
