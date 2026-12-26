package app.rsmusa.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.listedAlbumArtist
import app.rsmusa.data.NameOrder
import app.rsmusa.data.Song
import app.rsmusa.data.SortTag
import app.rsmusa.data.Stat
import app.rsmusa.data.Stats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A sort choice is one number: the field's place times two, plus one when descending. It is saved, so
// a field keeps its place in the enum; new ones go at the end.

enum class SongSort(val title: String) {
    TITLE("Title"),
    FILE_NAME("File name"),
    FILE_PATH("File address"),
    FOLDER_NAME("Folder name"),
    FOLDER_PATH("Folder address"),
    ALBUM("Album"),
    ARTIST("Artist"),
    DURATION("Duration"),
    MODIFIED("Date modified"),
    ALBUM_ARTIST("Album-Artist"),
    COMPOSER("Composer"),
    GENRE("Genre"),
    TRACK("Track Number"),
    YEAR("Year"),
    ADDED("Date added to library"),
    LAST_PLAYED("Date last played"),
    /** Its two directions are most played first, then least played first. */
    PLAYED("Played"),
}

/** The fields in the order the sort box shows them. */
private val SHOWN = listOf(
    SongSort.TITLE, SongSort.FILE_NAME, SongSort.FILE_PATH, SongSort.FOLDER_NAME, SongSort.FOLDER_PATH,
    SongSort.ALBUM, SongSort.ARTIST, SongSort.ALBUM_ARTIST, SongSort.COMPOSER, SongSort.GENRE,
    SongSort.TRACK, SongSort.DURATION, SongSort.YEAR, SongSort.MODIFIED, SongSort.ADDED,
    SongSort.LAST_PLAYED, SongSort.PLAYED,
)

/** The rows of the song sort box. */
val SONG_SORTS: List<String> = SHOWN.flatMap {
    if (it == SongSort.PLAYED) listOf("Most played first", "Least played first") else directions(it.title)
}

/** The saved choice each row of [SONG_SORTS] stands for. */
val SONG_CHOICES: List<Int> = SHOWN.flatMap { listOf(it.ordinal * 2, it.ordinal * 2 + 1) }

/** The box of song sorts, with [choice] marked. */
@Composable
fun SongSortBox(choice: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    SortBox("Sort songs by\u2026", SONG_SORTS, SONG_CHOICES.indexOf(choice), { onPick(SONG_CHOICES[it]) }, onClose)
}

/** True when the order of [choice] changes as songs are played. */
private fun usesStats(choice: Int): Boolean =
    choice / 2 == SongSort.LAST_PLAYED.ordinal || choice / 2 == SongSort.PLAYED.ordinal

/** What a list of songs is sorted by until another sort is picked: file name, ascending. */
val DEFAULT_SORT = SongSort.FILE_NAME.ordinal * 2

private const val FOLDER_SORT = "sort_folder:"

/** Every folder keeps a sort of its own. */
fun folderSortKey(folder: String) = FOLDER_SORT + folder

/** [songs], in title order, as their folders' pages show them: folder by folder, each by its sort. */
fun inFolderSorts(context: Context, songs: List<Song>): List<Song> {
    val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
    return songs.groupBy { it.path.substringBeforeLast('/') }.toSortedMap().flatMap { (folder, own) ->
        sortSongs(own, prefs.getInt(folderSortKey(folder), DEFAULT_SORT))
    }
}

/** Takes the kept sorts of the folder [from], and of those inside it, along to [to]. */
fun moveFolderSorts(context: Context, from: String, to: String) {
    val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
    val old = folderSortKey(from)
    val moved = prefs.all.filterKeys { it == old || it.startsWith("$old/") }
    if (moved.isEmpty()) return
    val edit = prefs.edit()
    for ((key, value) in moved) {
        if (value is Int) edit.remove(key).putInt(folderSortKey(to) + key.removePrefix(old), value)
    }
    edit.apply()
}

fun directions(title: String) = listOf("$title - ascending", "$title - descending")

/** A saved sort choice and the function that changes it. */
@Composable
fun rememberSortChoice(key: String, start: Int = 0): Pair<Int, (Int) -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var choice by remember(key) { mutableIntStateOf(prefs.getInt(key, start)) }
    return choice to { new: Int ->
        choice = new
        prefs.edit().putInt(key, new).apply()
    }
}

/** [list] in the order of [choice]; [list] is null while there is nothing to show yet. */
class Sorted(val choice: Int, val list: List<Song>?)

private class Made(val from: List<Song>, val stats: Map<String, Stat>?, val to: Sorted)

/** The last order made for each page, so that coming back to it does not sort again. */
private val made = object : LinkedHashMap<String, Made>(16, 0.75f, true) {
    // Only the pages used last: each entry holds two lists of songs.
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Made>) = size > KEPT_SORTS
}

private const val KEPT_SORTS = 8

/** [songs], already in title order, sorted as [choice] says, off the main thread. */
@Composable
fun rememberSorted(page: String, songs: List<Song>?, choice: Int): Sorted {
    // Watched only by the sorts that need it, so that a play does not re-sort the others.
    val stats = if (usesStats(choice)) Stats.all.collectAsStateWithLifecycle().value else null
    val last = made[page]?.takeIf { it.from === songs && it.stats === stats && it.to.choice == choice }
    val first = last?.to ?: Sorted(choice, if (choice == 0) songs else null)
    val sorted by produceState(first, songs, choice, stats) {
        if (songs == null) {
            value = Sorted(choice, null)
            return@produceState
        }
        val kept = made[page]?.takeIf { it.from === songs && it.stats === stats && it.to.choice == choice }
        val result = kept?.to ?: Sorted(choice, withContext(Dispatchers.Default) { sortSongs(songs, choice, stats.orEmpty()) })
        made[page] = Made(songs, stats, result)
        value = result
    }
    return sorted
}

fun sortSongs(list: List<Song>, choice: Int, stats: Map<String, Stat> = Stats.all.value): List<Song> {
    val field = SongSort.entries.getOrElse(choice / 2) { SongSort.TITLE }
    val up = when (field) {
        SongSort.TITLE -> list
        SongSort.FILE_NAME -> byText(list, SortTag.FILE_NAME) { it.path.substringAfterLast('/') }
        SongSort.FILE_PATH -> byText(list, SortTag.FILE_NAME) { it.path }
        SongSort.FOLDER_NAME -> byText(list, SortTag.FOLDER) { it.path.substringBeforeLast('/').substringAfterLast('/') }
        SongSort.FOLDER_PATH -> byText(list, SortTag.FOLDER) { it.path.substringBeforeLast('/') }
        SongSort.ALBUM -> byText(list, SortTag.ALBUM) { it.album }
        SongSort.ARTIST -> byText(list, SortTag.ARTIST) { it.artist }
        SongSort.DURATION -> list.sortedBy { it.durationMs }
        SongSort.MODIFIED -> list.sortedBy { it.modified }
        SongSort.ALBUM_ARTIST -> byText(list, SortTag.ALBUM_ARTIST) { it.listedAlbumArtist }
        SongSort.COMPOSER -> byText(list, SortTag.COMPOSER) { it.composer }
        SongSort.GENRE -> byText(list, null) { it.genre }
        SongSort.TRACK -> list.sortedBy { it.track }
        SongSort.YEAR -> list.sortedBy { it.year }
        SongSort.ADDED -> list.sortedBy { it.added }
        SongSort.LAST_PLAYED -> list.sortedBy { stats[it.path]?.lastPlayed ?: 0L }
        // Not reversed below: songs played equally often stay in title order both ways.
        SongSort.PLAYED -> return if (choice % 2 == 0) {
            list.sortedByDescending { stats[it.path]?.plays ?: 0 }
        } else {
            list.sortedBy { stats[it.path]?.plays ?: 0 }
        }
    }
    return if (choice % 2 == 0) up else up.asReversed()
}

/** Sorted by the words [text] gives, as the phone's language orders them. Equal ones stay in title order. */
fun byText(list: List<Song>, tag: SortTag?, text: (Song) -> String): List<Song> {
    val order = NameOrder(tag)
    return list.map { order.key(text(it)) to it }.sortedBy { it.first }.map { it.second }
}
