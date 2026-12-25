package app.rsmusa.ui

import android.content.Context
import android.icu.text.Collator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A sort choice is one number: the field's place times two, plus one when descending.

private enum class SongSort(val title: String) {
    TITLE("Title"),
    FILE_NAME("File name"),
    FILE_PATH("File address"),
    FOLDER_NAME("Folder name"),
    FOLDER_PATH("Folder address"),
    ALBUM("Album"),
    ARTIST("Artist"),
    DURATION("Duration"),
    MODIFIED("Date modified"),
}

/** The choices of the song sort box, in choice order. */
val SONG_SORTS: List<String> = SongSort.entries.flatMap { directions(it.title) }

fun directions(title: String) = listOf("$title - ascending", "$title - descending")

/** A saved sort choice and the function that changes it. */
@Composable
fun rememberSortChoice(key: String): Pair<Int, (Int) -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var choice by remember { mutableIntStateOf(prefs.getInt(key, 0)) }
    return choice to { new: Int ->
        choice = new
        prefs.edit().putInt(key, new).apply()
    }
}

/** [list] in the order of [choice]; [list] is null while there is nothing to show yet. */
class Sorted(val choice: Int, val list: List<Song>?)

private class Made(val from: List<Song>, val to: Sorted)

/** The last order made for each page, so that coming back to it does not sort again. */
private val made = HashMap<String, Made>()

/** [songs], already in title order, sorted as [choice] says, off the main thread. */
@Composable
fun rememberSorted(page: String, songs: List<Song>?, choice: Int): Sorted {
    val last = made[page]?.takeIf { it.from === songs && it.to.choice == choice }
    val first = last?.to ?: Sorted(choice, if (choice == 0) songs else null)
    val sorted by produceState(first, songs, choice) {
        if (songs == null) {
            value = Sorted(choice, null)
            return@produceState
        }
        val kept = made[page]?.takeIf { it.from === songs && it.to.choice == choice }
        val result = kept?.to ?: Sorted(choice, withContext(Dispatchers.Default) { sortSongs(songs, choice) })
        made[page] = Made(songs, result)
        value = result
    }
    return sorted
}

private fun sortSongs(list: List<Song>, choice: Int): List<Song> {
    val field = SongSort.entries.getOrElse(choice / 2) { SongSort.TITLE }
    val up = when (field) {
        SongSort.TITLE -> list
        SongSort.FILE_NAME -> byText(list) { it.path.substringAfterLast('/') }
        SongSort.FILE_PATH -> byText(list) { it.path }
        SongSort.FOLDER_NAME -> byText(list) { it.path.substringBeforeLast('/').substringAfterLast('/') }
        SongSort.FOLDER_PATH -> byText(list) { it.path.substringBeforeLast('/') }
        SongSort.ALBUM -> byText(list) { it.album }
        SongSort.ARTIST -> byText(list) { it.artist }
        SongSort.DURATION -> list.sortedBy { it.durationMs }
        SongSort.MODIFIED -> list.sortedBy { it.modified }
    }
    return if (choice % 2 == 0) up else up.asReversed()
}

/** Sorted by the words [text] gives, as the phone's language orders them. Equal ones stay in title order. */
private fun byText(list: List<Song>, text: (Song) -> String): List<Song> {
    val collator = Collator.getInstance()
    return list.map { collator.getCollationKey(text(it)) to it }.sortedBy { it.first }.map { it.second }
}
