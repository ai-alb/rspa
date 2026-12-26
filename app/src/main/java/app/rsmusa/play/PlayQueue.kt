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

    /**
     * A copy with [added] played straight after the current song ([next]) or last. They also go to
     * the same place in [ids], so that turning shuffle off keeps them there.
     */
    fun with(added: LongArray, next: Boolean): PlayQueue {
        val n = added.size
        val from = if (next) order[at] + 1 else size
        val place = if (next) at + 1 else size
        val newIds = LongArray(size + n) {
            when {
                it < from -> ids[it]
                it < from + n -> added[it - from]
                else -> ids[it - n]
            }
        }
        val newOrder = IntArray(size + n) {
            if (it >= place && it < place + n) {
                from + it - place
            } else {
                val old = order[if (it < place) it else it - n]
                if (old < from) old else old + n
            }
        }
        return PlayQueue(newIds, newOrder, at)
    }

    /**
     * A copy with the song at place [from] moved to place [to]. With shuffle on only the play
     * order changes; otherwise the list itself does, so that the new order stays.
     */
    fun moved(from: Int, to: Int, shuffled: Boolean): PlayQueue {
        val places = order.toMutableList()
        places.add(to, places.removeAt(from))
        return arranged(places.toIntArray(), shuffled)
    }

    /**
     * A copy that plays in the order of [places], which holds every value of [order] once.
     * With shuffle on only the play order changes; otherwise the list itself does.
     */
    fun arranged(places: IntArray, shuffled: Boolean): PlayQueue {
        val newAt = places.indexOf(order[at])
        return if (shuffled) {
            PlayQueue(ids, places, newAt)
        } else {
            PlayQueue(LongArray(size) { ids[places[it]] }, IntArray(size) { it }, newAt)
        }
    }

    /**
     * A copy without the song at [place] of the play order, or null if it was the only one. The
     * current song stays current; if it is the one taken out, the song after it takes its turn,
     * or the first one if it was last.
     */
    fun without(place: Int): PlayQueue? {
        if (size == 1) return null
        val gone = order[place]
        val newIds = LongArray(size - 1) { ids[if (it < gone) it else it + 1] }
        val newOrder = IntArray(size - 1) {
            val old = order[if (it < place) it else it + 1]
            if (old < gone) old else old - 1
        }
        val newAt = when {
            place < at -> at - 1
            at < size - 1 -> at
            else -> 0
        }
        return PlayQueue(newIds, newOrder, newAt)
    }

    /**
     * A copy with [id] back at [index] of [ids] and at [place] of the play order, the undoing of
     * [without]. The current song stays current.
     */
    fun restored(id: Long, index: Int, place: Int): PlayQueue {
        val i = index.coerceIn(0, size)
        val p = place.coerceIn(0, size)
        val newIds = LongArray(size + 1) {
            when {
                it < i -> ids[it]
                it == i -> id
                else -> ids[it - 1]
            }
        }
        val newOrder = IntArray(size + 1) {
            if (it == p) {
                i
            } else {
                val old = order[if (it < p) it else it - 1]
                if (old < i) old else old + 1
            }
        }
        return PlayQueue(newIds, newOrder, if (p <= at) at + 1 else at)
    }

    /**
     * A copy without every song in [gone], or null if none are left. The current song stays
     * current; if it goes, the next one kept takes its turn, or the first one if none follows.
     */
    fun withoutAll(gone: Set<Long>): PlayQueue? {
        // Where each kept song of [ids] ends up.
        val moved = IntArray(size)
        var kept = 0
        for (i in 0 until size) moved[i] = if (ids[i] in gone) -1 else kept++
        if (kept == 0) return null
        val newIds = LongArray(kept)
        for (i in 0 until size) if (moved[i] >= 0) newIds[moved[i]] = ids[i]
        val newOrder = IntArray(kept)
        var place = 0
        var newAt = 0
        for (i in 0 until size) {
            if (i == at) newAt = place
            val to = moved[order[i]]
            if (to >= 0) newOrder[place++] = to
        }
        return PlayQueue(newIds, newOrder, if (newAt < kept) newAt else 0)
    }

    /** A new random order. Goes to its start, or stays on the current song. */
    fun reshuffle(toStart: Boolean) {
        if (size == 0) return
        val current = order[at]
        order = (0 until size).shuffled().toIntArray()
        at = if (toStart) 0 else order.indexOf(current)
    }

    /** Mixes only what plays after the current song. */
    fun shuffleBelow() {
        if (size == 0) return
        val rest = order.copyOfRange(at + 1, size).also { it.shuffle() }
        rest.copyInto(order, at + 1)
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
