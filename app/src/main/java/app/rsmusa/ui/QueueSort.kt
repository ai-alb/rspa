package app.rsmusa.ui

import app.rsmusa.data.Song

/** The choices of the queue's sort box, in choice order: two of its own, then the song sorts. */
val QUEUE_SORTS: List<String> = listOf("Randomize", "Reverse") + SONG_SORTS

/**
 * The places of the queue [ids] (in play order) in the order [choice] asks for. Songs that are
 * gone from the phone keep their order at the end.
 */
fun queueOrder(ids: LongArray, byId: Map<Long, Song>, choice: Int): IntArray {
    val found = ids.indices.filter { byId[ids[it]] != null }
    val gone = ids.indices.filter { byId[ids[it]] == null }
    val ordered = when (choice) {
        0 -> found.shuffled()
        1 -> found.asReversed()
        else -> {
            // A song may be in the queue more than once: hand its places out one at a time.
            val places = HashMap<Long, ArrayDeque<Int>>()
            for (place in found) places.getOrPut(ids[place]) { ArrayDeque() }.addLast(place)
            val titled = byText(found.map { byId.getValue(ids[it]) }) { it.title }
            sortSongs(titled, SONG_CHOICES[choice - 2]).map { places.getValue(it.id).removeFirst() }
        }
    }
    return (ordered + gone).toIntArray()
}
