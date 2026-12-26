package app.rsmusa.ui

import app.rsmusa.data.Song
import app.rsmusa.data.SortTag

/** The queue's sort box, in choice order: two of its own, the song sorts, advanced shuffle. */
val QUEUE_SORTS: List<String> = listOf("Randomize", "Reverse") + SONG_SORTS + "Advanced shuffle"

/**
 * The places of the queue [ids] (in play order) in the order [choice] asks for. Songs that are
 * gone from the phone keep their order at the end. Randomize leaves the places up to [keep] alone.
 */
fun queueOrder(ids: LongArray, byId: Map<Long, Song>, choice: Int, keep: Int = -1): IntArray {
    val found = ids.indices.filter { byId[ids[it]] != null }
    val gone = ids.indices.filter { byId[ids[it]] == null }
    val ordered = when (choice) {
        0 -> found.filter { it <= keep } + found.filter { it > keep }.shuffled()
        1 -> found.asReversed()
        else -> {
            // A song may be in the queue more than once: hand its places out one at a time.
            val places = HashMap<Long, ArrayDeque<Int>>()
            for (place in found) places.getOrPut(ids[place]) { ArrayDeque() }.addLast(place)
            val titled = byText(found.map { byId.getValue(ids[it]) }, SortTag.TITLE) { it.title }
            sortSongs(titled, SONG_CHOICES[choice - 2]).map { places.getValue(it.id).removeFirst() }
        }
    }
    return (ordered + gone).toIntArray()
}

/** As [queueOrder], shuffled by groups. */
fun queueShuffled(ids: LongArray, byId: Map<Long, Song>, by: ShuffleBy): IntArray {
    val (found, gone) = ids.indices.partition { byId[ids[it]] != null }
    return (groupShuffled(found, by) { byId.getValue(ids[it]) } + gone).toIntArray()
}
