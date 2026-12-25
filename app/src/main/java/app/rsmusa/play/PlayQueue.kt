package app.rsmusa.play

/**
 * The whole play queue. [order] holds indices into [ids] in the order they play;
 * [at] is the place in [order] of the current song.
 */
class PlayQueue(val ids: LongArray, var order: IntArray, var at: Int) {
    val size: Int get() = ids.size

    fun id(place: Int): Long = ids[order[place]]

    /**
     * The nearest place before ([step] = -1) or after ([step] = 1) the current one whose
     * song still exists, or null if there is none.
     */
    fun neighbour(step: Int, wrap: Boolean, exists: (Long) -> Boolean): Int? {
        var place = at
        repeat(size - 1) {
            place += step
            if (place < 0 || place >= size) {
                if (!wrap) return null
                place = (place + size) % size
            }
            if (exists(id(place))) return place
        }
        return null
    }

    /** A new random order. Goes to its start, or stays on the current song. */
    fun reshuffle(toStart: Boolean) {
        if (size == 0) return
        val current = order[at]
        order = (0 until size).shuffled().toIntArray()
        at = if (toStart) 0 else order.indexOf(current)
    }

    /** Mixes the order, keeping the current song first, or restores the list order. */
    fun shuffle(on: Boolean) {
        if (size == 0) return
        val current = order[at]
        if (on) {
            val rest = (0 until size).filter { it != current }.shuffled()
            order = IntArray(size) { if (it == 0) current else rest[it - 1] }
            at = 0
        } else {
            order = IntArray(size) { it }
            at = current
        }
    }
}
