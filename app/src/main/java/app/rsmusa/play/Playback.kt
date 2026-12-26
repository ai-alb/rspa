@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.content.Context
import android.content.Intent
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
object Playback : QueueEdits() {
    private lateinit var context: Context
    /** The player as the notification and headset buttons see it, so they obey [next] and [previous]. */
    val sessionPlayer: Player by lazy { OutsideModes(skipsThroughPlayback(player)) }
    private val main = MainScope()
    private var rules = EndRules()
    private var offload = true
    private var message: String? = null
    /** The load of the saved queue. */
    private lateinit var restored: Job

    private val _state = MutableStateFlow(PlayState())
    val state: StateFlow<PlayState> = _state

    fun init(app: Context) {
        context = app
        prefs = app.getSharedPreferences("play", Context.MODE_PRIVATE)
        Queues.init(app)
        shuffle = prefs.getBoolean("shuffle", false)
        rules = EndRules.load(prefs)
        offload = prefs.getBoolean("offload", true)

        player = ExoPlayer.Builder(app).build()
        player.setHandleAudioBecomingNoisy(Behaviour.pauseOnDisconnect)
        player.setWakeMode(C.WAKE_MODE_LOCAL)
        applyOffload()
        applyRules()
        player.addListener(listener)
        watchPlayer(app, player)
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
            if (retryDecoding(player, error)) return
            // Also a toast: the next song clears the line on screen at once.
            message = "Cannot play ${current()?.title ?: "this file"}: ${errorName(error)}".also { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
            if (++failures <= MAX_FAILURES && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }

        override fun onEvents(player: Player, events: Player.Events) = publish()
    }

    /** Returns when the saved queue has been loaded, or found missing. */
    suspend fun awaitRestore() = restored.join()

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
        } else if (!player.hasNextMediaItem() && queueBeside(1) != null) {
            jumpQueue(1, player.playWhenReady, ended = false)
        } else if (player.hasNextMediaItem() || !again()) {
            player.seekToNextMediaItem()
        } else if (reshuffles()) {
            // A queue that is reshuffled at its end has no next item loaded there.
            startOver()
        } else {
            // A repeated queue of one song.
            player.seekTo(0)
        }
    }

    /**
     * Goes back a song. Unless the settings say to always do so, a song that has played for a
     * while starts again instead.
     */
    fun previous() {
        if (rules.songEnd == SongEnd.ONE) {
            player.seekTo(0)
        } else if (!Behaviour.previousAlways && player.currentPosition > REPLAY_AFTER_MS) {
            player.seekTo(0)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else if (again()) {
            // A repeated queue goes round from its first song to its last.
            wrapBack()
        } else if (queueBeside(-1) != null) {
            jumpQueue(-1, player.playWhenReady, ended = false)
        } else {
            player.seekTo(0)
        }
    }

    /**
     * To the neighbouring song, however far this one has played. False at an end of a queue that
     * does not go round. Repeating one song restarts it, as the buttons do.
     */
    fun step(forward: Boolean): Boolean {
        when {
            rules.songEnd == SongEnd.ONE -> player.seekTo(0)
            forward && (player.hasNextMediaItem() || again() || queueBeside(1) != null) -> next()
            !forward && player.hasPreviousMediaItem() -> player.seekToPreviousMediaItem()
            !forward && again() -> wrapBack()
            !forward && queueBeside(-1) != null -> jumpQueue(-1, player.playWhenReady, ended = false)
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

    /**
     * Makes song [id] the current one, paused. Its place in the queue is used if it has one,
     * else it is added after the current song. Already current, it keeps its position.
     */
    fun show(id: Long) {
        main.launch {
            // At a cold start the saved queue comes first, or this song would replace it.
            restored.join()
            player.pause()
            if (current()?.id == id) return@launch
            if (queue?.let { placeOf(it, id) } == null) playNext(longArrayOf(id))
            val q = queue ?: return@launch
            val place = placeOf(q, id) ?: return@launch
            q.at = place
            failures = 0
            load(0, false)
            savePlace()
        }
    }

    private fun placeOf(q: PlayQueue, id: Long): Int? = (0 until q.size).firstOrNull { q.id(it) == id }

    fun toggleShuffle() {
        shuffle = !shuffle
        prefs.edit().putBoolean("shuffle", shuffle).apply()
        queue?.let {
            if (shuffle && Behaviour.shuffleBelow) it.shuffleBelow() else it.shuffle(shuffle)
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
        if (queueBeside(1) != null) {
            jumpQueue(1, start, ended = true)
            return
        }
        val toStart = again() || rules.toFirst
        if (shuffle && rules.reshuffle) {
            q.reshuffle(toStart)
        } else if (toStart) {
            q.at = 0
        }
        // Skips songs that are gone from the phone.
        if (!exists(q.id(q.at))) q.at = q.neighbour(1, false, ::exists) ?: return
        player.playWhenReady = start && again()
        if (toStart || shuffle && rules.reshuffle) {
            load(0, false)
            saveQueue()
        }
    }

    /**
     * The queue that "Jump to next queue" leads to, [step] = 1 after the current one and -1
     * before it. Null if that rule is off or there is no other queue that way.
     */
    private fun queueBeside(step: Int): Long? {
        if (rules.queueEnd != QueueEnd.NEXT_QUEUE || rules.songEnd == SongEnd.ONE) return null
        val list = Queues.all.value
        var place = list.indexOfFirst { it.id == Queues.current } + step
        if (place !in list.indices) {
            if (!rules.wrapQueues) return null
            place = (place + list.size) % list.size
        }
        return list[place].id.takeIf { it != Queues.current }
    }

    /**
     * Goes over to the queue beside this one, without emptying the player while that one is read:
     * the service stays in the foreground. [ended] = played to its end, so left ready to restart.
     */
    private fun jumpQueue(step: Int, start: Boolean, ended: Boolean) {
        val to = queueBeside(step) ?: return
        val from = Queues.current
        val pick = picks
        val store = Queues.store(to)
        disk.launch {
            val saved = store.read()
            withContext(Dispatchers.Main) {
                // Another queue was picked, or this one emptied, while that one was read.
                val old = queue
                if (Queues.current != from || picks != pick || old == null) return@withContext
                val (at, position) = Queues.place(to)
                val q = saved?.let {
                    val first = if (step > 0) 0 else it.first.size - 1
                    val place = if (rules.resumeNext) at.coerceIn(0, it.first.size - 1) else first
                    PlayQueue(it.first, it.second, place)
                }
                if (q != null && !exists(q.id(q.at))) q.at = q.neighbour(step, true, ::exists) ?: q.at
                if (q == null || !exists(q.id(q.at))) {
                    // Nothing there to play: stay.
                    if (ended) player.pause()
                    return@withContext
                }
                if (ended) {
                    if (reshuffles()) {
                        old.reshuffle(rules.toFirst)
                        saveQueue()
                    } else if (rules.toFirst) {
                        old.at = 0
                    }
                    Queues.keepPlace(from, old.at, 0)
                } else {
                    Queues.keepPlace(from, old.at, player.currentPosition)
                }
                stopAfter = null
                failures = 0
                Queues.choose(to)
                queue = q
                if (!start) player.pause()
                load(if (rules.resumeNext) position else 0, start)
                saveQueue()
            }
        }
    }

    /** Whether this queue goes round on itself. With other queues to jump to, it does not. */
    private fun again() =
        rules.again && !(rules.queueEnd == QueueEnd.NEXT_QUEUE && Queues.all.value.size > 1)

    private fun reshuffles() = shuffle && rules.reshuffle

    /** Whether the song after the last one is the first one, loaded ahead so it is gapless. */
    private fun wraps() = again() && !reshuffles()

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

    fun setPauseOnDisconnect(on: Boolean) {
        Behaviour.usePauseOnDisconnect(on)
        player.setHandleAudioBecomingNoisy(on)
    }

    fun setFocusLevel(level: Int) {
        if (level == Behaviour.focusLevel) return
        Behaviour.useFocusLevel(level)
        FocusGuard.apply()
    }

    fun setResumeAfterCall(on: Boolean) {
        Behaviour.useResumeAfterCall(on)
        FocusGuard.apply()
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
    override fun load(positionMs: Long, start: Boolean) {
        val q = queue ?: return
        // A saved song that another app deleted or moved: the next one there takes its turn.
        val gone = !exists(q.id(q.at))
        if (gone) q.at = q.neighbour(1, true, ::exists) ?: return publish()
        val current = item(q, q.at) ?: return
        val previous = previousItem(q)
        val items = listOfNotNull(previous, current, nextItem(q))
        playerRepeat(q)
        applyRules()
        player.setMediaItems(items, if (previous == null) 0 else 1, if (gone) 0 else positionMs)
        if (start) {
            player.prepare()
            player.play()
            startService()
        }
        publish()
    }

    /** Replaces the neighbours of the playing song without interrupting it. */
    override fun rewindow() {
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

    override fun publish() {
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

    private fun restore() {
        val at = prefs.getInt("at", 0)
        val position = prefs.getLong("position", 0)
        restored = main.launch {
            val id = Queues.current
            val store = Queues.store(id)
            val saved = withContext(Dispatchers.IO) { store.read() } ?: return@launch
            Library.songs.filterNotNull().first()
            // A song or queue picked while loading wins. A place past the end is brought back.
            if (queue != null || Queues.current != id) return@launch
            queue = PlayQueue(saved.first, saved.second, at.coerceIn(0, saved.second.size - 1))
            queueVersion++
            load(position, false)
        }
    }

    private const val MAX_FAILURES = 5
    private const val REPLAY_AFTER_MS = 10_000L
}
