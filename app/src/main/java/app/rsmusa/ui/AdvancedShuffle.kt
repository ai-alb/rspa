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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.Playback

/** What a song is grouped by in an advanced shuffle. */
enum class ShuffleBy(val label: String, val key: (Song) -> Any) {
    ALBUMS("Shuffle albums", { it.albumId }),
    ARTISTS("Shuffle artists", { it.artist }),
    ALBUM_ARTISTS("Shuffle album-artists", { it.albumArtist }),
    COMPOSERS("Shuffle composers", { it.composer }),
    GENRES("Shuffle genres", { it.genre }),
    FOLDERS("Shuffle folders", { it.path.substringBeforeLast('/') }),
}

/**
 * [items] with their groups in random order and the songs of a group together. An album plays in
 * disc and track order; the other groups keep the order of [items].
 */
fun <T> groupShuffled(items: List<T>, by: ShuffleBy, song: (T) -> Song): List<T> =
    items.groupBy { by.key(song(it)) }.values.shuffled().flatMap { group ->
        if (by == ShuffleBy.ALBUMS) group.sortedBy { song(it).track } else group
    }

/** The box asking what to shuffle by, open while [asked] is set. */
object ToAdvancedShuffle {
    class Asked(val onPick: (ShuffleBy, () -> Unit) -> Unit)

    var asked by mutableStateOf<Asked?>(null)
        private set

    /** Plays [ids] as the queue [name], shuffled by groups; [done] runs once one is picked. */
    fun ask(ids: LongArray, name: String, done: () -> Unit = {}) {
        if (ids.isEmpty()) return
        asked = Asked { by, toPlayer ->
            val byId = Library.songs.value?.byId.orEmpty()
            val songs = groupShuffled(ids.toList().mapNotNull { byId[it] }, by) { it }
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
                            asked.onPick(by, onPlayer)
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
