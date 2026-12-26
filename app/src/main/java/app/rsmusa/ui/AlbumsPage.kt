package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Art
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

/** The songs of one album. [stamp] changes when one of [songs] does. */
private class Album(
    val id: Long,
    val name: String,
    val songs: List<Song>,
    val stamp: Long,
    val durationMs: Long,
    /** The date of its newest song. */
    val modified: Long,
)

private enum class AlbumSort(val title: String) {
    NAME("Name"),
    COUNT("Number of songs"),
    DURATION("Duration"),
    MODIFIED("Date updated"),
    ARTIST("Artist"),
    // The saved choice counts places in this list: new ones go at the end.
    YEAR("Year"),
    ALBUM_ARTIST("Album-Artist"),
    COMPOSER("Composer"),
}

/** The fields in the order the sort box shows them. */
private val SHOWN = listOf(
    AlbumSort.NAME, AlbumSort.COUNT, AlbumSort.DURATION, AlbumSort.YEAR, AlbumSort.MODIFIED,
    AlbumSort.ARTIST, AlbumSort.ALBUM_ARTIST, AlbumSort.COMPOSER,
)

private val ALBUM_SORTS: List<String> = SHOWN.flatMap { directions(it.title) }

/** The saved choice each row of [ALBUM_SORTS] stands for. */
private val ALBUM_CHOICES: List<Int> = SHOWN.flatMap { listOf(it.ordinal * 2, it.ordinal * 2 + 1) }

/** The last list made, so that coming back to the tab does not start from an empty page. */
private var made: Pair<Songs, List<Album>>? = null

private fun albumsOf(songs: Songs): List<Album> =
    songs.list.groupBy { it.albumId to it.album }.map { (key, own) ->
        val (id, name) = key
        val stamp = own.fold(0L) { sum, song -> (sum * 31 + song.id) * 31 + song.modified }
        Album(id, name, own, stamp, own.sumOf { it.durationMs }, own.maxOf { it.modified })
    }.sortedWith(compareBy<Album, String>(NameOrder(SortTag.ALBUM)) { it.name }.thenBy { it.id })

/** The name in an opened album's key. */
fun albumName(key: String): String = key.substringAfter('\n')

/** Which songs belong to the album of [key]. */
fun albumMember(key: String): (Song) -> Boolean {
    val id = key.substringBefore('\n').toLongOrNull()
    val name = albumName(key)
    return { it.albumId == id && it.album == name }
}

/** [list], already in name order, sorted as [choice] says. Equal ones stay in name order. */
private fun sortAlbums(list: List<Album>, choice: Int): List<Album> {
    val up = when (AlbumSort.entries.getOrElse(choice / 2) { AlbumSort.NAME }) {
        AlbumSort.NAME -> list
        AlbumSort.COUNT -> list.sortedBy { it.songs.size }
        AlbumSort.DURATION -> list.sortedBy { it.durationMs }
        AlbumSort.MODIFIED -> list.sortedBy { it.modified }
        AlbumSort.ARTIST -> list.sortedWith(
            compareBy<Album, String>(NameOrder(SortTag.ARTIST)) { it.songs.first().artist },
        )
        // An album's year is that of its newest song.
        AlbumSort.YEAR -> list.sortedBy { album -> album.songs.maxOf { it.year } }
        AlbumSort.ALBUM_ARTIST -> list.sortedWith(
            compareBy<Album, String>(NameOrder(SortTag.ALBUM_ARTIST)) { it.songs.first().albumArtist },
        )
        AlbumSort.COMPOSER -> list.sortedWith(
            compareBy<Album, String>(NameOrder(SortTag.COMPOSER)) { it.songs.first().composer },
        )
    }
    return if (choice % 2 == 0) up else up.asReversed()
}

/**
 * What a card adds under the name, as [info] of the settings says; [sort] is the saved sort choice.
 * Null where the cards show the name alone. An album without the value keeps an empty line, so that
 * the cards of a row stay level.
 */
private fun albumExtra(album: Album, info: Int, sort: Int): String? {
    val shown = when (info) {
        0 -> AlbumSort.entries.getOrNull(sort / 2)
        2 -> AlbumSort.COUNT
        3 -> AlbumSort.DURATION
        4 -> AlbumSort.MODIFIED
        5 -> AlbumSort.YEAR
        6 -> AlbumSort.ARTIST
        7 -> AlbumSort.ALBUM_ARTIST
        8 -> AlbumSort.COMPOSER
        else -> null
    }
    return when (shown) {
        AlbumSort.COUNT -> if (album.songs.size == 1) "1 song" else "${album.songs.size} songs"
        AlbumSort.DURATION -> time(album.durationMs)
        AlbumSort.MODIFIED -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(album.modified * 1000))
        AlbumSort.YEAR -> album.songs.maxOf { it.year }.takeIf { it > 0 }?.toString().orEmpty()
        AlbumSort.ARTIST -> album.songs.first().artist
        AlbumSort.ALBUM_ARTIST -> album.songs.first().albumArtist
        AlbumSort.COMPOSER -> album.songs.first().composer
        // By name there is nothing to add.
        AlbumSort.NAME, null -> null
    }
}

/** Every album, as a grid of covers or as a list. */
@Composable
fun AlbumsPage(state: PlayState, onOpen: (String) -> Unit, bar: @Composable () -> Unit) {
    val songs by Library.songs.collectAsStateWithLifecycle()
    val albums by produceState(made?.second, songs) {
        val library = songs ?: return@produceState
        val last = made
        val list = if (last != null && last.first === library) {
            last.second
        } else {
            withContext(Dispatchers.Default) { albumsOf(library) }
        }
        made = library to list
        value = list
    }
    var sorting by remember { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val searching = TabSettings.albumSearch
    val view = TabSettings.albumView
    val grid = view == TabSettings.VIEW_GRID
    // A list has one album to a row.
    val columns = if (grid) TabSettings.albumColumns else 1
    val (choice, setChoice) = rememberSortChoice("sort_albums")
    // Only when the list or the choice changes.
    val sorted = remember(albums, choice) { albums?.let { sortAlbums(it, choice) } }
    // A list of rows, so that the scroll handle of the other lists serves here too.
    val rows = remember(sorted, columns) { sorted?.chunked(columns) }
    val listState = rememberLazyListState()
    val pointer = rememberPointer(listState) { key ->
        // Cards lie several to a row.
        val at = sorted?.indexOfFirst { "${it.id}/${it.name}" == key } ?: -1
        if (at < 0) -1 else at / columns
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().height(shot(119f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searching) {
                    SearchLine(
                        "Search an album\u2026",
                        119f,
                        sorted,
                        { album, words -> album.name.contains(words, ignoreCase = true) },
                        { FoundAlbum(it) },
                        { pointer.point("${it.id}/${it.name}") },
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
                val list = rows
                if (list == null || list.isEmpty()) {
                    Label(
                        if (list == null) "Loading\u2026" else "No albums found",
                        Modifier.align(Alignment.Center),
                        color = Grey,
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(top = shot(if (grid) 24f else 13f)),
                    ) {
                        items(list.size, key = { list[it].first().let { album -> "${album.id}/${album.name}" } }) { index ->
                            val extra = { album: Album -> albumExtra(album, TabSettings.albumInfo, choice) }
                            val open = { album: Album -> onOpen("${album.id}\n${album.name}") }
                            if (grid) {
                                AlbumRow(list[index], columns, pointer, extra, open)
                            } else {
                                val album = list[index].first()
                                AlbumLine(
                                    album,
                                    view == TabSettings.VIEW_LIST_WITH_ART,
                                    extra(album),
                                    pointer.fade("${album.id}/${album.name}"),
                                ) { open(album) }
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
            SortBox("Sort albums by\u2026", ALBUM_SORTS, ALBUM_CHOICES.indexOf(choice), {
                setChoice(ALBUM_CHOICES[it])
                listState.requestScrollToItem(0)
            }) { sorting = false }
        }
        if (settings) AlbumSettings { settings = false }
    }
}

@Composable
private fun FoundAlbum(album: Album) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { shot(127f).roundToPx() }
    val art by produceState<Pair<Bitmap?, Boolean>>(null to false, album.id, album.stamp, px) {
        value = Art.albumCover(context, album.songs, album.stamp, px) to true
    }
    val (cover, looked) = art
    FoundRow(album.name, "${album.songs.size} songs") {
        Box(Modifier.fillMaxSize().background(Panel)) {
            if (cover != null) {
                Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (looked) {
                NoArt()
            }
        }
    }
}

@Composable
private fun AlbumRow(
    albums: List<Album>,
    columns: Int,
    pointer: Pointer,
    extra: (Album) -> String?,
    onClick: (Album) -> Unit,
) {
    // The wider gap at the right is room for the scroll handle.
    Row(
        Modifier.fillMaxWidth().padding(start = shot(17f), end = shot(56f), bottom = shot(34f)),
        horizontalArrangement = Arrangement.spacedBy(shot(30f)),
    ) {
        for (album in albums) {
            // Worked out once: it can run over every song of the album.
            val line = remember(album, TabSettings.albumInfo, extra) { extra(album) }
            val look = Modifier.weight(1f).then(pointer.fade("${album.id}/${album.name}"))
            AlbumCard(album, columns, line, look) { onClick(album) }
        }
        repeat(columns - albums.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** An album as a row of the list, with its cover at the left if [withArt]. */
@Composable
private fun AlbumLine(album: Album, withArt: Boolean, extra: String?, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .height(shot(if (withArt) 150f else 121f))
            .clickable(onClick = onClick)
            .padding(start = shot(21f), end = shot(56f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (withArt) {
            val context = LocalContext.current
            val px = with(LocalDensity.current) { shot(121f).roundToPx() }
            val art by produceState<Pair<Bitmap?, Boolean>>(null to false, album.id, album.stamp, px) {
                value = Art.albumCover(context, album.songs, album.stamp, px) to true
            }
            val (cover, looked) = art
            Box(
                Modifier.padding(end = shot(30f)).size(shot(121f)).clip(RoundedCornerShape(shot(14f))).background(Panel),
                contentAlignment = Alignment.Center,
            ) {
                if (cover != null) {
                    Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else if (looked) {
                    NoArt()
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Label(album.name, size = shotText(42f), lineHeight = shotText(52f))
            if (!extra.isNullOrEmpty()) Label(extra, color = Grey, size = shotText(32f), lineHeight = shotText(40f))
        }
    }
}

@Composable
private fun AlbumCard(album: Album, columns: Int, extra: String?, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    // Of 1080 across: 17 and 56 at the sides, 30 between cards.
    val width = (1080f - 17f - 56f - 30f * (columns - 1)) / columns
    val px = with(LocalDensity.current) { shot(width).roundToPx() }
    // The second value says that the search is over, so the note does not flash before a cover.
    val art by produceState<Pair<Bitmap?, Boolean>>(null to false, album.id, album.stamp, px) {
        value = Art.albumCover(context, album.songs, album.stamp, px) to true
    }
    val (cover, looked) = art
    val shape = RoundedCornerShape(shot(30f))
    Column(modifier.clip(shape).border(shot(3f), RowLine, shape).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Panel)) {
            if (cover != null) {
                Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (looked) {
                NoArt()
            }
        }
        Column(
            Modifier.fillMaxWidth().height(shot(if (extra == null) 75f else 125f)).padding(horizontal = shot(17f)),
            verticalArrangement = Arrangement.Center,
        ) {
            Label(album.name, size = shotText(38f))
            if (extra != null) Label(extra, size = shotText(32f), color = Grey)
        }
    }
}
