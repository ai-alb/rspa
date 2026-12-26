package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.listedAlbumArtist
import app.rsmusa.data.Library
import app.rsmusa.data.NameOrder
import app.rsmusa.data.Song
import app.rsmusa.data.Songs
import app.rsmusa.data.SortTag
import app.rsmusa.play.PlayState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A tag that songs are listed by. */
private enum class GroupField(
    val hint: String,
    val none: String,
    val sortKey: String,
    val sortHeading: String,
    val of: (Song) -> String,
) {
    ARTIST("Search an artist\u2026", "No artists found", "sort_artists", "Sort artists by\u2026", { it.artist }),
    ALBUM_ARTIST("Search an album-artist\u2026", "No album-artists found", "sort_album_artists", "Sort album-artists by\u2026", { it.listedAlbumArtist }),
    COMPOSER("Search a composer\u2026", "No composers found", "sort_composers", "Sort composers by\u2026", { it.composer }),
    GENRE("Search a genre\u2026", "No genres found", "sort_genres", "Sort genres by\u2026", { it.genre }),
}

/** The buttons of the Artists tab, with their widths in the screenshot. */
private val ARTIST_BUTTONS = listOf("Artists" to 181f, "Album-Artists" to 298f, "Composers" to 263f)

/** The songs that share one name. */
private class Group(
    val name: String,
    val count: Int,
    val durationMs: Long,
    /** The date of its newest song. */
    val modified: Long,
    /** The year of its newest song, or 0. */
    val year: Int,
)

private enum class GroupSort(val title: String) {
    NAME("Name"),
    COUNT("Number of songs"),
    DURATION("Duration"),
    MODIFIED("Date updated"),
}

private val GROUP_SORTS: List<String> = GroupSort.entries.flatMap { directions(it.title) }

/** The second line of a row, or null for none. [info] is the saved choice, [sort] the sort in use. */
private fun groupExtra(group: Group, info: Int, sort: Int): String? {
    // The one choice with no sort of its own.
    if (info == 5) return group.year.takeIf { it > 0 }?.toString()
    val shown = when (info) {
        0 -> GroupSort.entries.getOrNull(sort / 2)
        2 -> GroupSort.COUNT
        3 -> GroupSort.DURATION
        4 -> GroupSort.MODIFIED
        else -> null
    }
    return when (shown) {
        GroupSort.COUNT -> if (group.count == 1) "1 song" else "${group.count} songs"
        GroupSort.DURATION -> time(group.durationMs)
        GroupSort.MODIFIED -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(group.modified * 1000))
        // By name there is nothing to add.
        GroupSort.NAME, null -> null
    }
}

private class MadeGroups(val from: Songs, val field: GroupField, val list: List<Group>)

/** The last list made for each field, so that coming back does not start from an empty page. */
private val madeGroups = HashMap<GroupField, MadeGroups>()

private fun groupsOf(songs: Songs, field: GroupField): List<Group> =
    songs.list.groupBy { field.of(it).ifEmpty { "<unknown>" } }.map { (name, own) ->
        Group(name, own.size, own.sumOf { it.durationMs }, own.maxOf { it.modified }, own.maxOf { it.year })
    }.sortedWith(compareBy<Group, String>(NameOrder(SortTag.entries.firstOrNull { it.name == field.name })) { it.name })

/** The name in an opened artist's or genre's key. */
fun groupName(key: String): String = key.substringAfter('\n')

/** Which songs belong to the artist or genre of [key]. */
fun groupMember(key: String): (Song) -> Boolean {
    val kind = key.substringBefore('\n')
    val field = GroupField.entries.firstOrNull { it.name == kind } ?: GroupField.ARTIST
    val name = groupName(key)
    return { field.of(it).ifEmpty { "<unknown>" } == name }
}

/** [list], already in name order, sorted as [choice] says. Equal ones stay in name order. */
private fun sortGroups(list: List<Group>, choice: Int): List<Group> {
    val up = when (GroupSort.entries.getOrElse(choice / 2) { GroupSort.NAME }) {
        GroupSort.NAME -> list
        GroupSort.COUNT -> list.sortedBy { it.count }
        GroupSort.DURATION -> list.sortedBy { it.durationMs }
        GroupSort.MODIFIED -> list.sortedBy { it.modified }
    }
    return if (choice % 2 == 0) up else up.asReversed()
}

/** The Artists tab: artists, album-artists or composers, whichever button is chosen. */
@Composable
fun ArtistsPage(state: PlayState, onOpen: (String) -> Unit, bar: @Composable () -> Unit) {
    val field = when (TabSettings.artistKind) {
        1 -> GroupField.ALBUM_ARTIST
        2 -> GroupField.COMPOSER
        else -> GroupField.ARTIST
    }
    GroupsPage(state, field, onOpen, bar)
}

/** The Genres tab. */
@Composable
fun GenresPage(state: PlayState, onOpen: (String) -> Unit, bar: @Composable () -> Unit) {
    GroupsPage(state, GroupField.GENRE, onOpen, bar)
}

@Composable
private fun GroupsPage(
    state: PlayState,
    field: GroupField,
    onOpen: (String) -> Unit,
    bar: @Composable () -> Unit,
) {
    val genres = field == GroupField.GENRE
    val songs by Library.songs.collectAsStateWithLifecycle()
    val made by produceState(madeGroups[field], songs, field) {
        val library = songs ?: return@produceState
        val last = madeGroups[field]
        val result = if (last != null && last.from === library) {
            last
        } else {
            MadeGroups(library, field, withContext(Dispatchers.Default) { groupsOf(library, field) })
        }
        madeGroups[field] = result
        value = result
    }
    // Right after a button is pressed the list of the other field is still held.
    val groups = made?.takeIf { it.field == field }?.list ?: madeGroups[field]?.list
    var sorting by remember { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val searching = if (genres) TabSettings.genreSearch else TabSettings.artistSearch
    val (choice, setChoice) = rememberSortChoice(field.sortKey)
    val sorted = remember(groups, choice) { groups?.let { sortGroups(it, choice) } }
    val listState = rememberLazyListState()
    val pointer = rememberPointer(listState) { name -> sorted?.indexOfFirst { it.name == name } ?: -1 }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            if (!genres) {
                ArtistButtons {
                    TabSettings.useArtistKind(it)
                    listState.requestScrollToItem(0)
                }
            }
            Row(
                Modifier.fillMaxWidth().height(shot(119f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searching) {
                    SearchLine(
                        field.hint,
                        119f,
                        sorted,
                        { group, words -> group.name.contains(words, ignoreCase = true) },
                        { FoundRow(it.name, "${it.count} songs") },
                        { pointer.point(it.name) },
                        Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                ShotButton(Icons.Sort, "Sort", 52f) { sorting = true }
                ShotButton(Icons.Gear, "Settings", 54f) { settings = true }
            }
            Box(Modifier.fillMaxWidth().height(shot(2f)).background(RowLine))
            val reveal = rememberReveal()
            Box(Modifier.weight(1f).fillMaxWidth().revealAtEdge(reveal)) {
                val list = sorted
                if (list == null || list.isEmpty()) {
                    Label(
                        if (list == null) "Loading\u2026" else field.none,
                        Modifier.align(Alignment.Center),
                        color = Grey,
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(top = shot(13f)),
                    ) {
                        items(list.size, key = { list[it].name }) { index ->
                            val info = if (genres) TabSettings.genreInfo else TabSettings.artistInfo
                            val extra = groupExtra(list[index], info, choice)
                            Box(
                                pointer.fade(list[index].name)
                                    .fillMaxWidth()
                                    .height(shot(121f))
                                    .clickable { onOpen("${field.name}\n${list[index].name}") }
                                    .padding(start = shot(21f), end = shot(56f)),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Column {
                                    Label(list[index].name, size = shotText(42f), lineHeight = shotText(52f))
                                    if (extra != null) {
                                        Label(extra, color = Grey, size = shotText(32f), lineHeight = shotText(40f))
                                    }
                                }
                            }
                        }
                    }
                    Scrollbar(listState, list.size, reveal, Modifier.align(Alignment.CenterEnd))
                }
            }
            if (state.message != null) {
                Label(state.message, Modifier.padding(horizontal = shot(41f)), color = Color(0xFFFF8080), lines = 2)
            }
            bar()
        }
        if (sorting) {
            SortBox(field.sortHeading, GROUP_SORTS, choice, {
                setChoice(it)
                listState.requestScrollToItem(0)
            }) { sorting = false }
        }
        if (settings) {
            if (genres) GenreSettings { settings = false } else ArtistSettings { settings = false }
        }
    }
}

/** One button for each kind of name; the chosen one is green. */
@Composable
private fun ArtistButtons(onPick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = shot(22f), top = shot(24f), bottom = shot(29f)),
        horizontalArrangement = Arrangement.spacedBy(shot(23f)),
    ) {
        ARTIST_BUTTONS.forEachIndexed { i, (name, width) ->
            val chosen = i == TabSettings.artistKind
            Box(
                Modifier
                    .width(shot(width))
                    .height(shot(91f))
                    .clip(CircleShape)
                    .border(shot(3f), if (chosen) Green else Color(0xFF808080), CircleShape)
                    .clickable { onPick(i) },
                contentAlignment = Alignment.Center,
            ) {
                Label(name, size = shotText(38f), color = if (chosen) Green else Color(0xFF666666))
            }
        }
    }
}
