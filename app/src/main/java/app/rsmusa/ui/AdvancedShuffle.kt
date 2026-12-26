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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.rsmusa.data.listedAlbumArtist
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.SortTag
import app.rsmusa.data.albumKey
import app.rsmusa.play.Behaviour
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The saved choice that stands for a random order inside a group. */
private const val RANDOM = -1

/**
 * What a song is grouped by in an advanced shuffle. [inside] names one group; [start] is the sort
 * of the songs inside a group until another is chosen, null for a random order.
 */
enum class ShuffleBy(val label: String, val inside: String, private val start: SongSort?, val key: (Song) -> Any) {
    ALBUMS("Shuffle albums", "album", SongSort.TRACK, { albumKey(it) }),
    ARTISTS("Shuffle artists", "artist", SongSort.ALBUM, { it.artist }),
    ALBUM_ARTISTS("Shuffle album-artists", "album-artist", SongSort.ALBUM, { it.listedAlbumArtist }),
    COMPOSERS("Shuffle composers", "composer", SongSort.ALBUM, { it.composer }),
    GENRES("Shuffle genres", "genre", null, { it.genre }),
    FOLDERS("Shuffle folders", "folder", SongSort.TITLE, { it.path.substringBeforeLast('/') }),
    ;

    /** As [SongSort] choices are saved, or [RANDOM]. */
    val choice: Int get() = Behaviour.shuffleSort(name, start?.let { it.ordinal * 2 } ?: RANDOM)
}

/** [items] with their groups in random order and the songs of a group together. */
fun <T> groupShuffled(items: List<T>, by: ShuffleBy, song: (T) -> Song): List<T> {
    val choice = by.choice
    val ordered = if (choice == RANDOM) {
        items.shuffled()
    } else {
        // The whole list is sorted once; grouping keeps that order inside each group.
        var songs = byText(items.map(song).distinctBy { it.id }, SortTag.TITLE) { it.title }
        // The songs of an album stay in track order.
        if (choice / 2 == SongSort.ALBUM.ordinal) songs = sortSongs(songs, SongSort.TRACK.ordinal * 2)
        if (choice != SongSort.TITLE.ordinal * 2) songs = sortSongs(songs, choice)
        val rank = HashMap<Long, Int>(songs.size * 2)
        songs.forEachIndexed { i, one -> rank[one.id] = i }
        items.sortedBy { rank.getValue(song(it).id) }
    }
    return ordered.groupBy { by.key(song(it)) }.values.shuffled().flatten()
}

private fun sortingTitle(by: ShuffleBy) = "Sorting type for \"${by.label}\""

/** The settings page: the order of the songs inside a group, for each kind of shuffle. */
@Composable
fun ShuffleSettings(onClose: () -> Unit) {
    var open by remember { mutableStateOf<ShuffleBy?>(null) }
    SettingsPage("Advanced shuffle", onClose) {
        for (by in ShuffleBy.entries) {
            SettingRow(
                sortingTitle(by),
                "Decides how the songs inside each ${by.inside} will be sorted, when using '${by.label}' feature",
            ) { open = by }
        }
    }
    val by = open ?: return
    val random = SONG_SORTS.size
    val chosen = by.choice.let { if (it == RANDOM) random else SONG_CHOICES.indexOf(it) }
    SortBox(sortingTitle(by), SONG_SORTS + "Randomize", chosen, {
        Behaviour.useShuffleSort(by.name, if (it == random) RANDOM else SONG_CHOICES[it])
    }) { open = null }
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
