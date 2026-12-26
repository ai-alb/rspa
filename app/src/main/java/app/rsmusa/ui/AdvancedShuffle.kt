package app.rsmusa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Album order, and track order inside one album. */
private val BY_ALBUM = listOf(SongSort.TRACK, SongSort.ALBUM)

/**
 * What a song is grouped by in an advanced shuffle. [sorts] are the sorts of the songs inside a
 * group, the last one counting most; none means a random order.
 */
enum class ShuffleBy(val label: String, val sorts: List<SongSort>, val key: (Song) -> Any) {
    ALBUMS("Shuffle albums", listOf(SongSort.TRACK), { it.albumId }),
    ARTISTS("Shuffle artists", BY_ALBUM, { it.artist }),
    ALBUM_ARTISTS("Shuffle album-artists", BY_ALBUM, { it.albumArtist }),
    COMPOSERS("Shuffle composers", BY_ALBUM, { it.composer }),
    GENRES("Shuffle genres", emptyList(), { it.genre }),
    FOLDERS("Shuffle folders", listOf(SongSort.TITLE), { it.path.substringBeforeLast('/') }),
}

/** [items] with their groups in random order and the songs of a group together. */
fun <T> groupShuffled(items: List<T>, by: ShuffleBy, song: (T) -> Song): List<T> {
    val ordered = if (by.sorts.isEmpty()) {
        items.shuffled()
    } else {
        // The whole list is sorted once; grouping keeps that order inside each group.
        var songs = byText(items.map(song).distinctBy { it.id }) { it.title }
        for (sort in by.sorts) if (sort != SongSort.TITLE) songs = sortSongs(songs, sort.ordinal * 2)
        val rank = HashMap<Long, Int>(songs.size * 2)
        songs.forEachIndexed { i, one -> rank[one.id] = i }
        items.sortedBy { rank.getValue(song(it).id) }
    }
    return ordered.groupBy { by.key(song(it)) }.values.shuffled().flatten()
}

/** The box asking what to shuffle by, open while [asked] is set. */
object ToAdvancedShuffle {
    class Asked(val onPick: suspend (ShuffleBy, () -> Unit) -> Unit)

    var asked by mutableStateOf<Asked?>(null)
        private set

    /** Plays [ids] as the queue [name], shuffled by groups; [done] runs once one is picked. */
    fun ask(ids: LongArray, name: String, done: () -> Unit = {}) {
        if (ids.isEmpty()) return
        asked = Asked { by, toPlayer ->
            val byId = Library.songs.value?.byId.orEmpty()
            val songs = withContext(Dispatchers.Default) {
                groupShuffled(ids.toList().mapNotNull { byId[it] }, by) { it }
            }
            if (songs.isNotEmpty()) {
                Playback.playInOrder(LongArray(songs.size) { songs[it].id }, name)
                done()
                toPlayer()
            }
        }
    }

    /** For a caller that does its own reordering. */
    fun ask(pick: (ShuffleBy) -> Unit) {
        asked = Asked { by, _ -> pick(by) }
    }

    fun done() {
        asked = null
    }
}

@Composable
fun AdvancedShuffleBox(onPlayer: () -> Unit) {
    // Kept while the box is shut, so that the sorting outlives it.
    val scope = rememberCoroutineScope()
    val asked = ToAdvancedShuffle.asked ?: return
    Popup(ToAdvancedShuffle::done) {
        Row(
            Modifier.height(shot(170f)).padding(start = shot(66f), top = shot(30f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(Icons.AdvancedShuffle, null, Modifier.size(shot(60f)))
            Label("Advanced shuffle", Modifier.padding(start = shot(42f)), size = shotText(52f), medium = true)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = shot(62f))) {
            for (by in ShuffleBy.entries) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(127f))
                        .clickable {
                            ToAdvancedShuffle.done()
                            scope.launch { asked.onPick(by, onPlayer) }
                        }
                        .padding(start = shot(63f)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Label(by.label, size = shotText(42f), color = Grey)
                }
            }
        }
    }
}
