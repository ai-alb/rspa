@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.play

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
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

enum class Repeat { OFF, ALL, ONE }

data class PlayState(
    val song: Song? = null,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.OFF,
    val offload: Boolean = true,
    val message: String? = null,
)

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

    private val main = MainScope()
    private val disk = CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    private var queue: PlayQueue? = null
    private var shuffle = false
    private var repeatChoice = Repeat.OFF
    private var offload = true
    private var message: String? = null
    private var failures = 0

    private val _state = MutableStateFlow(PlayState())
    val state: StateFlow<PlayState> = _state

    fun init(app: Context) {
        context = app
        prefs = app.getSharedPreferences("play", Context.MODE_PRIVATE)
        store = QueueStore(app)
        shuffle = prefs.getBoolean("shuffle", false)
        repeatChoice = Repeat.entries.getOrElse(prefs.getInt("repeat", 0)) { Repeat.OFF }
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
        player.addListener(listener)
        publish()
        restore()
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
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
            if (playbackState == Player.STATE_READY) {
                failures = 0
                message = null
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) savePlace()
        }

        override fun onPlayerError(error: PlaybackException) {
            message = "Cannot play ${current()?.title ?: "this file"}: ${error.errorCodeName}"
            failures++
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
        player.seekToNextMediaItem()
    }

    /** Restarts the song, or goes back one if it has only just begun. */
    fun previous() {
        player.seekToPrevious()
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

    fun cycleRepeat() {
        repeatChoice = Repeat.entries[(repeatChoice.ordinal + 1) % Repeat.entries.size]
        prefs.edit().putInt("repeat", repeatChoice.ordinal).apply()
        rewindow()
        publish()
    }

    fun setOffload(on: Boolean) {
        offload = on
        prefs.edit().putBoolean("offload", on).apply()
        applyOffload()
        publish()
    }

    private fun applyOffload() {
        val preferences = AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(
                if (offload) {
                    AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                } else {
                    AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                },
            )
            .setIsGaplessSupportRequired(true)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(preferences)
            .build()
    }

    private fun startService() {
        context.startService(Intent(context, PlaybackService::class.java))
    }

    private fun song(id: Long): Song? = Library.songs.value?.byId?.get(id)

    private fun exists(id: Long) = song(id) != null

    private fun current(): Song? = queue?.let { song(it.id(it.at)) }

    private fun item(q: PlayQueue, place: Int): MediaItem? {
        val song = song(q.id(place)) ?: return null
        return MediaItem.Builder()
            .setMediaId(place.toString())
            .setUri(song.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .build(),
            )
            .build()
    }

    private fun previousItem(q: PlayQueue): MediaItem? =
        q.neighbour(-1, repeatChoice == Repeat.ALL, ::exists)?.let { item(q, it) }

    private fun nextItem(q: PlayQueue): MediaItem? =
        q.neighbour(1, repeatChoice == Repeat.ALL, ::exists)?.let { item(q, it) }

    private fun playerRepeat(q: PlayQueue) {
        val one = repeatChoice == Repeat.ONE || (repeatChoice == Repeat.ALL && q.size == 1)
        player.repeatMode = if (one) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    /** Fills the player afresh around the current song. */
    private fun load(positionMs: Long, start: Boolean) {
        val q = queue ?: return
        val current = item(q, q.at) ?: return
        val previous = previousItem(q)
        val items = listOfNotNull(previous, current, nextItem(q))
        playerRepeat(q)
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
        previousItem(q)?.let { player.addMediaItem(0, it) }
        nextItem(q)?.let { player.addMediaItem(it) }
    }

    private fun publish() {
        _state.value = PlayState(
            song = current(),
            playing = player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED,
            shuffle = shuffle,
            repeat = repeatChoice,
            offload = offload,
            message = message,
        )
    }

    private fun saveQueue() {
        val q = queue ?: return
        val ids = q.ids
        val order = q.order.copyOf()
        disk.launch { store.write(ids, order) }
        savePlace()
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
            load(position, false)
        }
    }

    private const val MAX_FAILURES = 5
}
