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

/**
 * The queue of [Playback]: what is in it, and every change to what is in it.
 * Use from the main thread only.
 */
abstract class QueueEdits {
    protected lateinit var prefs: SharedPreferences
    protected lateinit var store: QueueStore
    lateinit var player: ExoPlayer
        protected set

    private val disk = CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    protected var queue: PlayQueue? = null
    protected var shuffle = false
    protected var failures = 0
    protected var queueVersion = 0
    /** The song after which playing stops, once. Not saved. */
    protected var stopAfter: Long? = null

    /** Fills the player afresh around the current song. */
    protected abstract fun load(positionMs: Long, start: Boolean)

    /** Replaces the neighbours of the playing song without interrupting it. */
    protected abstract fun rewindow()

    protected abstract fun publish()

    /** Makes [ids] the queue and starts the song at [index]. */
    fun play(ids: LongArray, index: Int) {
        if (index !in ids.indices) return
        val q = PlayQueue(ids, IntArray(ids.size) { it }, index)
        if (shuffle) q.shuffle(true)
        queue = q
        failures = 0
        load(0, true)
        saveQueue()
    }

    /** Turns shuffle on and plays [ids] from a random song. */
    fun shuffleAll(ids: LongArray) {
        if (ids.isEmpty()) return
        shuffle = true
        prefs.edit().putBoolean("shuffle", true).apply()
        play(ids, ids.indices.random())
    }

    /** Puts [ids] after the current song. */
    fun playNext(ids: LongArray) = add(ids, true)

    /** Puts [ids] at the end of the queue. */
    fun addToQueue(ids: LongArray) = add(ids, false)

    private fun add(ids: LongArray, next: Boolean) {
        if (ids.isEmpty()) return
        val old = queue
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

    /** Takes song [id], at [place] of the play order, out of the queue. The file stays. */
    fun remove(place: Int, id: Long) {
        val q = queue ?: return
        if (place !in 0 until q.size || q.id(place) != id) return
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
            return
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

    private fun clear() {
        player.stop()
        player.clearMediaItems()
        disk.launch { store.write(LongArray(0), IntArray(0)) }
        prefs.edit().remove("at").remove("position").apply()
        queueVersion++
        publish()
    }

    protected fun saveQueue() {
        val q = queue ?: return
        val ids = q.ids
        val order = q.order.copyOf()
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
