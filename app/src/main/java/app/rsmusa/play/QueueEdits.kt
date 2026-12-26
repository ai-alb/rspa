@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.content.SharedPreferences
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The queue of [Playback]: what is in it, and every change to what is in it.
 * Use from the main thread only.
 */
abstract class QueueEdits {
    protected lateinit var prefs: SharedPreferences
    lateinit var player: ExoPlayer
        protected set

    protected val disk = CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    private val unread = Unread(disk)
    protected var queue: PlayQueue? = null
    protected var shuffle = false
    protected var failures = 0
    protected var queueVersion = 0
    /** The song after which playing stops, once. Not saved. */
    protected var stopAfter: Long? = null
    /** Counts picks of a queue, so that a merge still being read gives way to a newer one. */
    protected var picks = 0
        private set

    /** Fills the player afresh around the current song. */
    protected abstract fun load(positionMs: Long, start: Boolean)

    /** Replaces the neighbours of the playing song without interrupting it. */
    protected abstract fun rewindow()

    protected abstract fun publish()

    /**
     * Makes [ids] the queue called [name] and starts the song at [index]. The queue that was
     * current is kept under its own name. If the settings say so, a queue that already has the
     * name is added to instead of replaced.
     */
    fun play(ids: LongArray, index: Int, name: String = "Queue") {
        if (index !in ids.indices) return
        val pick = ++picks
        val target = if (Behaviour.mergeQueues) Queues.find(name) else null
        if (target == null) {
            replace(ids, index, name)
            return
        }
        val loaded = queue
        if (target == Queues.current && loaded != null) {
            merge(loaded.ids, ids, index, name)
            return
        }
        val store = Queues.store(target)
        disk.launch {
            val saved = store.read()
            withContext(Dispatchers.Main) {
                if (pick == picks) merge(saved?.first, ids, index, name)
            }
        }
    }

    /** As [replace], with the songs of [old] kept ahead of the ones it does not have yet. */
    private fun merge(old: LongArray?, ids: LongArray, index: Int, name: String) {
        if (old == null) {
            replace(ids, index, name)
            return
        }
        val have = old.toHashSet()
        val all = old + ids.filter { it !in have }
        replace(all, all.indexOf(ids[index]), name)
    }

    private fun replace(ids: LongArray, index: Int, name: String) {
        into(name)
        val q = PlayQueue(ids, IntArray(ids.size) { it }, index)
        if (shuffle) q.shuffle(true)
        queue = q
        failures = 0
        load(0, true)
        saveQueue()
    }

    /** Turns shuffle off and plays [ids] from the first, in the order given. */
    fun playInOrder(ids: LongArray, name: String) {
        if (ids.isEmpty()) return
        shuffle = false
        prefs.edit().putBoolean("shuffle", false).apply()
        // Never merged: that would break the order given.
        picks++
        replace(ids, 0, name)
    }

    /** Turns shuffle on and plays [ids] from a random song. */
    fun shuffleAll(ids: LongArray, name: String = "Queue") {
        if (ids.isEmpty()) return
        shuffle = true
        prefs.edit().putBoolean("shuffle", true).apply()
        play(ids, ids.indices.random(), name)
    }

    /** Makes the queue called [name] the current one, ahead of new songs for it. */
    private fun into(name: String) {
        val target = Queues.find(name)
        if (target == Queues.current) {
            // Replaced while still being read: what was added to the old list goes with it.
            unread.take()
            return
        }
        stopAfter = null
        // A queue still being read is not an empty one: it keeps its name and its songs.
        val reading = unread.isAt(Queues.current)
        unread.leave()
        if (queue == null && target == null && !reading) {
            // Nothing in the current one: it takes the name.
            Queues.rename(Queues.current, name)
            return
        }
        keepPlace()
        Queues.choose(target ?: Queues.add(name))
    }

    private fun keepPlace() {
        if (queue != null) Queues.keepPlace(Queues.current, queue?.at ?: 0, player.currentPosition)
    }

    /** Goes over to the queue [id], paused where it was left. */
    fun switchTo(id: Long) {
        if (id == Queues.current) return
        unread.leave()
        picks++
        keepPlace()
        player.pause()
        player.stop()
        player.clearMediaItems()
        stopAfter = null
        queue = null
        Queues.choose(id)
        unread.begin(id)
        val (at, position) = Queues.place(id)
        val store = Queues.store(id)
        // The same single thread as the writes, so that a write on its way is read.
        disk.launch {
            val saved = store.read()
            withContext(Dispatchers.Main) {
                // Another queue or song may have been picked while this one was read.
                if (Queues.current != id || queue != null) return@withContext
                val added = unread.take()
                if (saved == null) {
                    publishEmpty()
                } else {
                    queue = PlayQueue(saved.first, saved.second, at.coerceIn(0, saved.first.size - 1))
                    failures = 0
                    load(position, false)
                    saveQueue()
                }
                for ((ids, next) in added) add(ids, next)
            }
        }
    }

    /** Takes the queue [id] away. The files of its songs stay. */
    fun removeQueue(id: Long) {
        if (id == Queues.current) {
            val other = Queues.all.value.firstOrNull { it.id != id }
            if (other == null) {
                queue = null
                unread.take()
                clear()
                Queues.rename(id, "Queue")
                return
            }
            switchTo(other.id)
        }
        drop(id)
    }

    fun removeOtherQueues() {
        for (other in Queues.all.value) if (other.id != Queues.current) drop(other.id)
    }

    private fun drop(id: Long) {
        val store = Queues.store(id)
        Queues.remove(id)
        disk.launch { store.delete() }
        rewindow()
    }

    /** Puts [ids] at the end of the queue [id], current or not. */
    fun addToNamed(id: Long, ids: LongArray) {
        if (ids.isEmpty()) return
        if (id == Queues.current) {
            addToQueue(ids)
            return
        }
        val store = Queues.store(id)
        disk.launch {
            val old = store.read()
            val oldIds = old?.first ?: LongArray(0)
            val oldOrder = old?.second ?: IntArray(0)
            val order = IntArray(oldOrder.size + ids.size) { if (it < oldOrder.size) oldOrder[it] else it }
            store.write(oldIds + ids, order)
        }
    }

    /** A new queue called [name] holding [ids]; the current one stays current. */
    fun newQueue(name: String, ids: LongArray) {
        val store = Queues.store(Queues.add(name))
        disk.launch { store.write(ids, IntArray(ids.size) { it }) }
        // With a second queue the song after the last one may no longer be the first.
        rewindow()
    }

    /** Puts [ids] after the current song. */
    fun playNext(ids: LongArray) = add(ids, true)

    /** Puts [ids] at the end of the queue. */
    fun addToQueue(ids: LongArray) = add(ids, false)

    private fun add(ids: LongArray, next: Boolean) {
        if (ids.isEmpty()) return
        val old = queue
        if (old == null && unread.isAt(Queues.current)) {
            unread.add(ids, next)
            return
        }
        if (old == null) {
            // Nothing queued yet: these become the queue, ready but not started.
            queue = PlayQueue(ids, IntArray(ids.size) { it }, 0)
            load(0, false)
        } else {
            queue = old.with(ids, next)
            rewindow()
        }
        saveQueue()
        publish()
    }

    /** The ids of the queue in play order. */
    fun queued(): LongArray {
        val q = queue ?: return LongArray(0)
        return LongArray(q.size) { q.id(it) }
    }

    /** Plays the song at [place] of the play order. */
    fun jump(place: Int) {
        val q = queue ?: return
        if (place !in 0 until q.size || !exists(q.id(place))) return
        q.at = place
        failures = 0
        load(0, true)
        savePlace()
    }

    /** Moves the song at place [from] of the play order to place [to]. */
    fun move(from: Int, to: Int) {
        val q = queue ?: return
        if (from == to || from !in 0 until q.size || to !in 0 until q.size) return
        queue = q.moved(from, to, shuffle)
        rewindow()
        saveQueue()
    }

    /**
     * Puts the queue in a new order: [places] are the old places, each once. Does nothing if the
     * queue is no longer [before], the one the order was made from.
     */
    fun arrange(before: LongArray, places: IntArray) {
        val q = queue ?: return
        if (places.size != q.size || !queued().contentEquals(before)) return
        queue = q.arranged(IntArray(q.size) { q.order[places[it]] }, shuffle)
        rewindow()
        saveQueue()
    }

    /**
     * Takes song [id], at [place] of the play order, out of the queue. The file stays. The result
     * is for [putBack]; null if nothing was taken out.
     */
    fun remove(place: Int, id: Long): Removed? {
        val q = queue ?: return null
        if (place !in 0 until q.size || q.id(place) != id) return null
        val index = q.order[place]
        val position = if (place == q.at) player.currentPosition else null
        val stopped = stopAfter == id
        val current = place == q.at
        val wasLast = place == q.size - 1
        val playing = player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        if (stopAfter == id) stopAfter = null
        val new = q.without(place)
        queue = new
        if (new == null) {
            clear()
            return Removed(Queues.current, id, place, index, stopped, position, playing, null, 0)
        }
        if (!current) {
            rewindow()
        } else {
            if (!exists(new.id(new.at))) new.at = new.neighbour(1, true, ::exists) ?: new.at
            player.pause()
            // Removing the last song does not go round to the first by itself.
            load(0, playing && !wasLast)
        }
        saveQueue()
        val next = new.id(new.at).takeIf { current }
        val left = new.ids.count { it == id }
        return Removed(Queues.current, id, place, index, stopped, position, playing, next, left)
    }

    /**
     * Puts a removed song back where it was. If it was the current one and nothing else has been
     * picked since, it is current again, from where it was.
     */
    fun putBack(removed: Removed) {
        if (removed.queue != Queues.current) return
        val old = queue
        // Back already, say added again. Other copies of the song may stay queued.
        if (old != null && old.ids.count { it == removed.id } > removed.left) return
        val new = old?.restored(removed.id, removed.index, removed.place)
            ?: PlayQueue(longArrayOf(removed.id), intArrayOf(0), 0)
        queue = new
        if (removed.stopAfter) stopAfter = removed.id
        val position = removed.position
        if (position != null && (old == null || old.id(old.at) == removed.next)) {
            if (old != null) new.at = removed.place.coerceIn(0, new.size - 1)
            player.pause()
            load(position, removed.playing)
        } else {
            rewindow()
        }
        saveQueue()
    }

    /** Takes every one of [gone] out of the queue in one go. The files stay. */
    fun removeAll(gone: Set<Long>) {
        val q = queue ?: return
        val current = q.id(q.at) in gone
        // Whether any kept song comes after the current one.
        val follows = (q.at + 1 until q.size).any { q.id(it) !in gone }
        val playing = player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        if (stopAfter in gone) stopAfter = null
        val new = q.withoutAll(gone)
        queue = new
        if (new == null) {
            clear()
            return
        }
        if (!current) {
            rewindow()
        } else {
            if (!exists(new.id(new.at))) new.at = new.neighbour(1, true, ::exists) ?: new.at
            player.pause()
            load(0, playing && follows)
        }
        saveQueue()
    }

    /** Gives moved songs their new ids ([changed]: old to new) in every queue. */
    fun renumber(changed: Map<Long, Long>) {
        fun renumbered(ids: LongArray) = LongArray(ids.size) { changed[ids[it]] ?: ids[it] }
        stopAfter = stopAfter?.let { changed[it] ?: it }
        queue?.let { q ->
            queue = PlayQueue(renumbered(q.ids), q.order, q.at)
            // Also shows the moved songs' new paths.
            saveQueue()
            rewindow()
        }
        if (changed.isEmpty()) return
        for (other in Queues.all.value) {
            if (other.id == Queues.current) continue
            val store = Queues.store(other.id)
            disk.launch {
                val saved = store.read() ?: return@launch
                if (saved.first.any { it in changed }) store.write(renumbered(saved.first), saved.second)
            }
        }
    }

    /** Before the file of song [id] is written: pauses it if it plays. True if it did. */
    fun hold(id: Long): Boolean {
        val playing = queue?.let { it.id(it.at) == id } == true && player.playWhenReady
        if (playing) player.pause()
        return playing
    }

    /** The file of song [id] has been written: what the player read of it is read again. */
    fun reread(id: Long, resume: Boolean) {
        val q = queue ?: return
        if (player.mediaItemCount == 0) return
        if (q.id(q.at) == id) {
            load(player.currentPosition, resume || player.playWhenReady)
        } else {
            rewindow()
        }
    }

    /**
     * Several files have been written ([written]; [held] was paused for it). Only a playing song
     * among them is loaded again, so that any other plays on without a break.
     */
    fun rereadWritten(written: Set<Long>, held: Long?) {
        val q = queue ?: return
        if (player.mediaItemCount == 0) return
        val now = q.id(q.at)
        if (now in written) reread(now, held == now) else rewindow()
    }

    /** Takes songs whose files are gone out of every queue. */
    fun forget(gone: Set<Long>) {
        if (gone.isEmpty()) return
        removeAll(gone)
        for (other in Queues.all.value) {
            val id = other.id
            if (id == Queues.current) continue
            val (at, position) = Queues.place(id)
            val store = Queues.store(id)
            disk.launch {
                val saved = store.read() ?: return@launch
                if (saved.first.none { it in gone }) return@launch
                val place = at.coerceIn(0, (saved.second.size - 1).coerceAtLeast(0))
                val old = PlayQueue(saved.first, saved.second, place)
                val kept = old.size > 0 && old.id(place) !in gone
                val new = if (old.size > 0) old.withoutAll(gone) else null
                store.write(new?.ids ?: LongArray(0), new?.order ?: IntArray(0))
                withContext(Dispatchers.Main) {
                    Queues.keepPlace(id, new?.at ?: 0, if (kept) position else 0L)
                }
            }
        }
    }

    private fun clear() {
        player.stop()
        player.clearMediaItems()
        publishEmpty()
    }

    private fun publishEmpty() {
        val store = Queues.store(Queues.current)
        disk.launch { store.write(LongArray(0), IntArray(0)) }
        prefs.edit().remove("at").remove("position").apply()
        queueVersion++
        publish()
    }

    protected fun saveQueue() {
        val q = queue ?: return
        val ids = q.ids
        val order = q.order.copyOf()
        val store = Queues.store(Queues.current)
        disk.launch { store.write(ids, order) }
        savePlace()
        queueVersion++
        publish()
    }

    protected fun savePlace() {
        val q = queue ?: return
        prefs.edit()
            .putInt("at", q.at)
            .putLong("position", player.currentPosition)
            .apply()
    }

    protected fun song(id: Long): Song? = Library.songs.value?.byId?.get(id)

    protected fun exists(id: Long) = song(id) != null
}
