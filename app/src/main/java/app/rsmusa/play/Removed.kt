package app.rsmusa.play

/** What it takes to put a song taken out of the queue back. */
class Removed(
    val queue: Long,
    val id: Long,
    val place: Int,
    val index: Int,
    val stopAfter: Boolean,
    /** Set if it was the current song: where it was, and whether it played. */
    val position: Long?,
    val playing: Boolean,
    /** The song that became current in its place. */
    val next: Long?,
    /** How many other copies of the song stayed in the queue. */
    val left: Int,
)
