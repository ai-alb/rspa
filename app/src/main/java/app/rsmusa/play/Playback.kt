@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The one player. The player only ever holds the previous, current and next song;
 * the whole queue stays in [PlayQueue]. Use from the main thread only.
 */
object Playback {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var store: QueueStore
    lateinit var player: ExoPlayer
        private set

    /** The player as the notification and headset buttons see it, so they obey [next] and [previous]. */
    val sessionPlayer: Player by lazy { skipsThroughPlayback(player) }

    private val main = MainScope()
    private val disk = CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    private var queue: PlayQueue? = null
    private var shuffle = false
    private var rules = EndRules()
    private var offload = true
    private var message: String? = null
    private var failures = 0
    private var queueVersion = 0
    /** The song after which playing stops, once. Not saved. */
    private var stopAfter: Long? = null

    private val _state = MutableStateFlow(PlayState())
    val state: StateFlow<PlayState> = _state

    fun init(app: Context) {
        context = app
        prefs = app.getSharedPreferences("play", Context.MODE_PRIVATE)
        store = QueueStore(app)
        shuffle = prefs.getBoolean("shuffle", false)
        rules = EndRules.load(prefs)
        offload = prefs.getBoolean("offload", true)

        player = ExoPlayer.Builder(app).build()
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        player.setHandleAudioBecomingNoisy(true)
        player.setWakeMode(C.WAKE_MODE_LOCAL)
        applyOffload()
        applyRules()
        player.addListener(listener)
        player.addListener(PlayCounter(player))
        publish()
        restore()
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            ) {
                main.launch { SleepTimer.songPlayed() }
            }
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                reason != Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            ) return
            val q = queue ?: return
            val place = mediaItem?.mediaId?.toIntOrNull() ?: return
            if (place !in 0 until q.size || place == q.at) return
            q.at = place
            savePlace()
            // Posted, not called here: editing the playlist inside a player callback gives the
            // media session an old timeline with the new position, and it throws.
            main.launch { rewindow() }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // With stop-at-end on, songEnded() deals with the last song.
            if (playbackState == Player.STATE_ENDED && !player.pauseAtEndOfMediaItems) {
                main.launch {
                    SleepTimer.songPlayed()
                    queueEnded(player.playWhenReady)
                }
            }
            if (playbackState == Player.STATE_READY) {
                failures = 0
                message = null
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                main.launch { songEnded() }
            }
            if (!playWhenReady) savePlace()
        }

        override fun onPlayerError(error: PlaybackException) {
            message = "Cannot play ${current()?.title ?: "this file"}: ${error.errorCodeName}"
            failures++
            val cause = error as? ExoPlaybackException
            val format = cause?.rendererFormat
            ErrorLog.add(
                "play: ${error.errorCodeName}, offload=$offload, file=${current()?.path}, " +
                    "decoder=${cause?.rendererName}, format=${format?.sampleMimeType} " +
                    "${format?.sampleRate} Hz ${format?.channelCount} ch",
                error,
            )
            if (failures <= MAX_FAILURES && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }

        override fun onEvents(player: Player, events: Player.Events) = publish()
    }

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

    /** Stops once song [id] has played to its end; asked again, takes that back. True if now set. */
    fun toggleStopAfter(id: Long): Boolean {
        stopAfter = if (stopAfter == id) null else id
        applyRules()
        return stopAfter != null
    }

    fun toggle() {
        if (queue == null) return
        val stopped = player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED
        if (player.playWhenReady && !stopped) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
            player.play()
            startService()
        }
    }

    fun next() {
        if (rules.songEnd == SongEnd.ONE) {
            // Repeating one song: Next starts it again instead of leaving it.
            player.seekTo(0)
        } else if (player.hasNextMediaItem() || !rules.again) {
            player.seekToNextMediaItem()
        } else if (reshuffles()) {
            // A queue that is reshuffled at its end has no next item loaded there.
            startOver()
        } else {
            // A repeated queue of one song.
            player.seekTo(0)
        }
    }

    /** Restarts the song, or goes back one if it has only just begun. */
    fun previous() {
        if (rules.songEnd == SongEnd.ONE) {
            player.seekTo(0)
        } else if (rules.again && !player.hasPreviousMediaItem() &&
            player.currentPosition <= player.maxSeekToPreviousPosition
        ) {
            // A repeated queue goes round from its first song to its last.
            wrapBack()
        } else {
            player.seekToPrevious()
        }
    }

    /**
     * To the neighbouring song, however far this one has played. False at an end of a queue that
     * does not go round. Repeating one song restarts it, as the buttons do.
     */
    fun step(forward: Boolean): Boolean {
        when {
            rules.songEnd == SongEnd.ONE -> player.seekTo(0)
            forward && (player.hasNextMediaItem() || rules.again) -> next()
            !forward && player.hasPreviousMediaItem() -> player.seekToPreviousMediaItem()
            !forward && rules.again -> wrapBack()
            else -> return false
        }
        return true
    }

    private fun wrapBack() {
        val q = queue ?: return
        val last = q.neighbour(-1, true, ::exists)
        if (last == null) {
            player.seekTo(0)
            return
        }
        q.at = last
        load(0, false)
        saveQueue()
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms)
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        prefs.edit().putBoolean("shuffle", shuffle).apply()
        queue?.let {
            it.shuffle(shuffle)
            rewindow()
            saveQueue()
        }
        publish()
    }

    fun setRules(new: EndRules) {
        rules = new
        new.save(prefs)
        applyRules()
        rewindow()
        publish()
    }

    /** The player has paused itself at the end of a song. */
    private fun songEnded() {
        val marked = stopAfter != null && current()?.id == stopAfter
        if (marked) stopAfter = null
        // The sleep timer's last song: stop here, and the timer is done with.
        val slept = SleepTimer.lastSong()
        if (slept) SleepTimer.reset() else SleepTimer.songPlayed()
        if (rules.songEnd == SongEnd.STOP || rules.songEnd == SongEnd.ONE) {
            player.seekTo(0)
        } else if (rules.songEnd == SongEnd.PAUSE_NEXT || marked || slept) {
            if (player.hasNextMediaItem()) player.seekToNextMediaItem() else queueEnded(false)
        }
        applyRules()
        savePlace()
    }

    private fun startOver() {
        val q = queue ?: return
        q.reshuffle(true)
        if (!exists(q.id(q.at))) q.at = q.neighbour(1, false, ::exists) ?: return
        load(0, false)
        saveQueue()
    }

    private fun queueEnded(start: Boolean) {
        val q = queue ?: return
        if (rules.songEnd == SongEnd.ONE) return
        val toStart = rules.again || rules.toFirst
        if (shuffle && rules.reshuffle) {
            q.reshuffle(toStart)
        } else if (toStart) {
            q.at = 0
        }
        // Skips songs that are gone from the phone.
        if (!exists(q.id(q.at))) q.at = q.neighbour(1, false, ::exists) ?: return
        player.playWhenReady = start && rules.again
        if (toStart || shuffle && rules.reshuffle) {
            load(0, false)
            saveQueue()
        }
    }

    private fun reshuffles() = shuffle && rules.reshuffle

    /** Whether the song after the last one is the first one, loaded ahead so it is gapless. */
    private fun wraps() = rules.again && !reshuffles()

    internal fun applyRules() {
        player.pauseAtEndOfMediaItems =
            rules.songEnd == SongEnd.STOP || rules.songEnd == SongEnd.PAUSE_NEXT ||
            (stopAfter != null && current()?.id == stopAfter) ||
            SleepTimer.lastSong()
    }

    fun setOffload(on: Boolean) {
        offload = on
        prefs.edit().putBoolean("offload", on).apply()
        applyOffload()
        publish()
    }

    private fun applyOffload() {
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(offloadPreferences(offload))
            .build()
    }

    private fun startService() {
        context.startService(Intent(context, PlaybackService::class.java))
    }

    private fun song(id: Long): Song? = Library.songs.value?.byId?.get(id)

    private fun exists(id: Long) = song(id) != null

    private fun current(): Song? = queue?.let { song(it.id(it.at)) }

    private fun item(q: PlayQueue, place: Int): MediaItem? =
        song(q.id(place))?.let { mediaItem(it, place) }

    private fun previousItem(q: PlayQueue): MediaItem? =
        q.neighbour(-1, wraps(), ::exists)?.let { item(q, it) }

    private fun nextItem(q: PlayQueue): MediaItem? =
        q.neighbour(1, wraps(), ::exists)?.let { item(q, it) }

    private fun playerRepeat(q: PlayQueue) {
        // A queue of one song has no neighbour to wrap to.
        val one = rules.songEnd == SongEnd.ONE ||
            (rules.songEnd == SongEnd.NEXT && q.size == 1 && wraps())
        player.repeatMode = if (one) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    /** Fills the player afresh around the current song. */
    private fun load(positionMs: Long, start: Boolean) {
        val q = queue ?: return
        val current = item(q, q.at) ?: return
        val previous = previousItem(q)
        val items = listOfNotNull(previous, current, nextItem(q))
        playerRepeat(q)
        applyRules()
        player.setMediaItems(items, if (previous == null) 0 else 1, positionMs)
        if (start) {
            player.prepare()
            player.play()
            startService()
        }
        publish()
    }

    /** Replaces the neighbours of the playing song without interrupting it. */
    private fun rewindow() {
        val q = queue ?: return
        if (player.mediaItemCount == 0) return
        val index = player.currentMediaItemIndex
        if (player.mediaItemCount > index + 1) player.removeMediaItems(index + 1, player.mediaItemCount)
        if (index > 0) player.removeMediaItems(0, index)
        playerRepeat(q)
        applyRules()
        previousItem(q)?.let { player.addMediaItem(0, it) }
        nextItem(q)?.let { player.addMediaItem(it) }
    }

    private fun beside(q: PlayQueue, step: Int): Song? =
        q.neighbour(step, wraps(), ::exists)?.let { song(q.id(it)) }

    private fun publish() {
        _state.value = PlayState(
            song = current(),
            playing = player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED,
            shuffle = shuffle,
            rules = rules,
            offload = offload,
            message = message,
            previous = queue?.let { beside(it, -1) },
            next = queue?.let { beside(it, 1) },
            queueVersion = queueVersion,
            place = queue?.at ?: 0,
        )
    }

    private fun saveQueue() {
        val q = queue ?: return
        val ids = q.ids
        val order = q.order.copyOf()
        disk.launch { store.write(ids, order) }
        savePlace()
        queueVersion++
        publish()
    }

    private fun savePlace() {
        val q = queue ?: return
        prefs.edit()
            .putInt("at", q.at)
            .putLong("position", player.currentPosition)
            .apply()
    }

    private fun restore() {
        val at = prefs.getInt("at", 0)
        val position = prefs.getLong("position", 0)
        main.launch {
            val saved = withContext(Dispatchers.IO) { store.read() } ?: return@launch
            Library.songs.filterNotNull().first()
            // A song picked while loading wins over the saved queue.
            if (queue != null || at !in saved.second.indices) return@launch
            queue = PlayQueue(saved.first, saved.second, at)
            queueVersion++
            load(position, false)
        }
    }

    private const val MAX_FAILURES = 5
}
