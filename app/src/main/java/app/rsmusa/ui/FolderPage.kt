package app.rsmusa.ui

import android.os.Environment
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.SortRules
import app.rsmusa.data.SortTag
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Leg timing from a screen recording of the screenshot app. Three fades: out, in, out, in, out, then full at once.
internal const val BLINK_LEGS = 5
internal const val BLINK_MS = 300
internal const val BLINK_DELAY_MS = 100L
internal const val BLINK_DIM = 0.33f

// For animations that must run even when the phone has animations turned off.
internal object FullMotion : MotionDurationScale {
    override val scaleFactor = 1f
}

/**
 * The songs lying directly in [folder]. The song [target] is scrolled to and blinks.
 * An opened album, artist or genre uses it too: [folder] is then only its key, [heading] its name and
 * [member] says which songs belong. A playlist gives [paths] instead: its songs, in its own order,
 * which stays until another sort than the first is picked.
 */
@Composable
fun FolderPage(
    state: PlayState,
    folder: String,
    target: Long,
    onBack: () -> Unit,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
    heading: String? = null,
    member: ((Song) -> Boolean)? = null,
    /** Which picking is this page's: an album, artist and genre can share a key. */
    picking: String = "folder:$folder",
    paths: List<String>? = null,
    /** What the page's songs can be split by, shown as a row of cards. None on folders. */
    kinds: List<CardKind> = emptyList(),
    /** Set on a playlist's page. */
    own: PlaylistActions? = null,
    /** Counts the jumps made to [target]. */
    jump: Int = 0,
) {
    val library by Library.songs.collectAsStateWithLifecycle()
    // Already sorted by title, like the whole library.
    val all = remember(library, folder, paths) {
        if (paths != null) {
            return@remember library?.all?.let { songs ->
                val byPath = songs.associateBy { it.path }
                paths.mapNotNull { byPath[it] }
            }
        }
        val belongs = member ?: { song: Song ->
            song.path.lastIndexOf('/') == folder.length && song.path.startsWith(folder)
        }
        // A folder shows what it holds; a group only songs from the chosen folders, as its tab counts them.
        (if (member == null) library?.all else library?.list)?.filter(belongs)
    }
    // Artists first where there is a choice; an artist's own page has only its albums.
    val first = if (CardKind.ARTISTS in kinds) CardKind.ARTISTS else kinds.firstOrNull()
    var kind by rememberSaveable(picking) { mutableStateOf(first) }
    var picked by rememberSaveable(picking) { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf(false) }
    // The kept choice may be from before the tab's split switch was changed.
    val shownKind = kind?.takeIf { it in kinds } ?: first
    // Only an artist's and composer's albums follow the sort picked in the Artists settings.
    val cardSort = if (picking.startsWith("artist:")) TabSettings.artistAlbumSort else 0
    val cards = rememberCards(all, shownKind, cardSort)
    // The songs of the cards that are in.
    val inCards = remember(all, shownKind, picked) {
        if (shownKind == null || picked == null) all else all?.filter { shownKind.keyOf(it) == picked }
    }
    var sorting by remember { mutableStateOf(false) }
    val (choice, setChoice) = rememberSortChoice(
        if (paths != null) "sort_playlist" else if (member == null) folderSortKey(folder) else "sort_group",
        // A playlist stays in its own order.
        if (paths != null) 0 else DEFAULT_SORT,
    )
    val sorted = rememberSorted(if (paths != null) "playlist" else if (member == null) "folder" else "group", inCards, choice)
    val list = sorted.list
    val ids = remember(list) { idsOf(list) }
    // A new order starts at its top.
    val listState = rememberSaveable(sorted.choice, saver = LazyListState.Saver) { LazyListState() }
    val menus = remember(folder) { Menus() }
    menus.queueName = heading ?: title(folder)
    // The reference offers no tag editing for a whole genre.
    menus.tags = !picking.startsWith("genre:")
    menus.files = true
    val found = ids.indexOf(target)
    // The jump already pointed out. It is compared, not reset by keys: a page that comes back
    // restores this whatever the keys are then.
    val asked = "$folder\n$target\n$jump"
    var pointed by rememberSaveable { mutableStateOf("") }
    val head = remember(folder) { HeadScroll() }
    val pointer = rememberPointer(listState, { head.fold() }) { id -> list?.indexOfFirst { it.id == id } ?: -1 }
    val blink = remember(asked) { Animatable(1f) }
    LaunchedEffect(asked, found >= 0) {
        if (pointed == asked || found < 0) return@LaunchedEffect
        listState.scrollToItem((found - 2).coerceAtLeast(0))
        delay(BLINK_DELAY_MS)
        // Measured by now.
        head.fold()
        withContext(FullMotion) {
            repeat(BLINK_LEGS) { leg ->
                blink.animateTo(if (leg % 2 == 0) BLINK_DIM else 1f, tween(BLINK_MS, easing = LinearEasing))
            }
        }
        blink.snapTo(1f)
        pointed = asked
    }

    val selection = selectionOf(picking)
    var settings by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        val total = remember(inCards) { inCards?.sumOf { it.durationMs } ?: 0L }
        val name = heading ?: title(folder)
        head.keep = with(LocalDensity.current) { shot(138f).roundToPx() }
        Box {
            Column(Modifier.scrollsAway(head)) {
                Row(
                    Modifier.fillMaxWidth().height(shot(136f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShotButton(Icons.Back, "Back", 80f, onBack)
                    Label(name, Modifier.weight(1f), size = shotText(47f), bold = true)
                    ShotButton(Icons.Gear, "Settings", 54f) { settings = true }
                }
                if (shownKind != null) {
                    CardsHead(
                        shownKind,
                        cards,
                        picked,
                        onPick = { picked = it },
                        onKinds = if (kinds.size > 1) ({ choosing = true }) else null,
                    )
                }
                // In the hierarchical view a folder's page says where it is, as the folder pages do.
                val inTree = member == null && paths == null && TabSettings.folderTree
                if (inTree) {
                    Label(
                        shownPath(folder),
                        Modifier.padding(horizontal = shot(39f), vertical = shot(15f)),
                        color = Grey,
                        size = shotText(36f),
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
                Summary(inCards?.size ?: 0, total)
                Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
                Row(
                    Modifier.fillMaxWidth().height(shot(141f)).padding(bottom = shot(10f)),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (inTree) {
                        val count = inCards?.size ?: 0
                        Label(
                            if (count == 1) "1 song in this folder" else "$count songs in this folder",
                            Modifier.weight(1f).padding(start = shot(39f)),
                            color = Grey,
                            size = shotText(37f),
                        )
                    } else {
                        if (own != null) EditButton(own.edit)
                        ShotButton(Icons.Shuffle, "Shuffle", 68f) { Playback.shuffleAll(ids, heading ?: title(folder)) }
                    }
                    // One song has no order to change.
                    val sortable = own == null || (inCards?.size ?: 0) > 1
                    Box(Modifier.alpha(if (sortable) 1f else 0.4f)) {
                        ShotButton(Icons.Sort, "Sort", 69f) { if (sortable) sorting = true }
                    }
                    ShotButton(Icons.MoreBox, "More", 73f) { if (own != null) own.more() else menus.list = true }
                }
            }
            // Covers what is left of the head once it has scrolled away.
            if (head.small) {
                Column(Modifier.fillMaxWidth().height(shot(138f)).background(Color.Black)) {
                    Row(
                        Modifier.fillMaxWidth().height(shot(136f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShotButton(Icons.Back, "Back", 80f, onBack)
                        Label(name, Modifier.weight(1f), size = shotText(37f), bold = true)
                        ShotButton(Icons.Shuffle, "Shuffle", 68f) { Playback.shuffleAll(ids, heading ?: title(folder)) }
                        ShotButton(Icons.Sort, "Sort", 69f) { sorting = true }
                        ShotButton(Icons.MoreBox, "More", 73f) { if (own != null) own.more() else menus.list = true }
                    }
                    Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
                }
            }
        }
        val reveal = rememberReveal()
        Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal).nestedScroll(head)) {
            if (list == null || list.isEmpty()) {
                Label(
                    if (list == null) "Loading\u2026" else "No songs found",
                    Modifier.align(Alignment.Center),
                    color = Grey,
                )
            } else {
                // Letters only make sense while the songs are in title or file name order.
                val scrolls = rememberScrolls(listState)
                val byFile = sorted.choice / 2 == 1
                // A playlist in its own order has no letters to jump to.
                val byName = sorted.choice / 2 <= 1 && !(paths != null && sorted.choice < 2)
                val strip = byName && scrolls
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = selectionSpace(selection)),
                ) {
                    items(list.size, key = { list[it].id }) { index ->
                        val song = list[index]
                        // The whole row fades; read in the layer block, so no recomposition per frame.
                        // A search pick takes the row over from the jump that opened the page.
                        val fade = if (song.id == target && pointer.key != song.id) {
                            Modifier.graphicsLayer { alpha = blink.value }
                        } else {
                            pointer.fade(song.id)
                        }
                        SongRow(
                            song,
                            fade,
                            selected = song.id in selection.ids,
                            picking = selection.active,
                            // The strip is at the edge and the handle moves over it.
                            end = if (strip) 40f + STRIP_PIXELS - 44f else 40f,
                            gap = if (strip) 0f else 44f,
                            onMenu = { menus.row = song },
                            onLongClick = { selection.start(song.id) },
                        ) {
                            if (selection.active) {
                                selection.toggle(song.id)
                            } else {
                                Playback.play(ids, index, heading ?: title(folder))
                                onPlayer()
                            }
                        }
                    }
                }
                val entry = remember(list, byFile) { { i: Int ->
                    if (byFile) {
                        SortRules.sortName(SortTag.FILE_NAME, list[i].fileName)
                    } else {
                        SortRules.sortName(SortTag.TITLE, list[i].title)
                    }
                } }
                if (strip) {
                    LetterStrip(listState, list.size, reveal, sorted.choice % 2 == 1, entry, selectionSpace(selection))
                }
                // After the strip, so that the handle is on top of it.
                Scrollbar(
                    listState,
                    list.size,
                    reveal,
                    Modifier.align(Alignment.CenterEnd),
                    entry.takeIf { byName },
                    boxEnd = STRIP_PIXELS + 12f,
                )
            }
        }
        if (state.message != null) {
            Label(state.message, Modifier.padding(start = shot(41f), end = shot(41f)), color = Color(0xFFFF8080), lines = 2)
        }
        Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
        if (own == null || TabSettings.playlistSearch) {
            SearchLine("Search in this list\u2026", 104f, list, ::matches, { FoundSong(it) }, { pointer.point(it.id) }, Modifier.fillMaxWidth())
        }
        bar()
    }
    if (choosing) {
        CardKinds(
            kinds,
            onPick = {
                kind = it
                picked = null
                choosing = false
            },
            onClose = { choosing = false },
        )
    }
    SelectionLayer(selection, list.orEmpty(), onPlayer)
    MenuLayer(menus, selection, ids, onPlayer, onFolder, onDrop = own?.drop)
    if (sorting) SongSortBox(choice, setChoice) { sorting = false }
    }
    if (settings) {
        // The user's own playlists have the Playlists settings, as in the reference app.
        if (own != null) {
            PlaylistSettings { settings = false }
        } else {
            SettingsDialog(state, onPick = { picking = true }) { settings = false }
        }
    }
    if (picking) FolderPicker { picking = false }
}

/** The folder's own name; the top of a storage has a plain name instead. */
private fun title(folder: String): String = when {
    folder == Environment.getExternalStorageDirectory().path -> "Internal storage"
    folder.startsWith("/storage/") && folder.count { it == '/' } == 2 -> "SD card"
    else -> folder.substringAfterLast('/')
}
