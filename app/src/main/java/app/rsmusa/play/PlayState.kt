package app.rsmusa.play

import app.rsmusa.data.Song

data class PlayState(
    val song: Song? = null,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    val rules: EndRules = EndRules(),
    val offload: Boolean = true,
    val message: String? = null,
    /** The songs on each side, so that their covers can be loaded ahead. */
    val previous: Song? = null,
    val next: Song? = null,
    /** Counts the changes to the queue, so that its page knows when to read it again. */
    val queueVersion: Int = 0,
    /** The current song's place in the play order. */
    val place: Int = 0,
)
