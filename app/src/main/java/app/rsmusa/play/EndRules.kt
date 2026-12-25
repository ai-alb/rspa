package app.rsmusa.play

import android.content.SharedPreferences

/** What happens when a song ends. */
enum class SongEnd { STOP, PAUSE_NEXT, NEXT, ONE }

/** What happens when the queue ends. */
enum class QueueEnd { STOP, NEXT_QUEUE, REPEAT }

/** The choices of the repeat panel. */
data class EndRules(
    val songEnd: SongEnd = SongEnd.NEXT,
    val queueEnd: QueueEnd = QueueEnd.STOP,
    val toFirst: Boolean = true,
    val reshuffle: Boolean = true,
    val resumeNext: Boolean = true,
    val wrapQueues: Boolean = false,
    val advanced: Boolean = false,
) {
    /** Whether the Simple list has a row for these rules. */
    val simple: Boolean
        get() = songEnd == SongEnd.ONE || (songEnd == SongEnd.NEXT && queueEnd != QueueEnd.NEXT_QUEUE)

    /** Whether the queue starts over. With only one queue, the "next queue" after it is itself. */
    val again: Boolean
        get() = queueEnd == QueueEnd.REPEAT || (queueEnd == QueueEnd.NEXT_QUEUE && wrapQueues)

    fun save(prefs: SharedPreferences) {
        prefs.edit()
            .putString("songEnd", songEnd.name)
            .putString("queueEnd", queueEnd.name)
            .putBoolean("toFirst", toFirst)
            .putBoolean("reshuffle", reshuffle)
            .putBoolean("resumeNext", resumeNext)
            .putBoolean("wrapQueues", wrapQueues)
            .putBoolean("repeatAdvanced", advanced)
            .apply()
    }

    companion object {
        fun load(prefs: SharedPreferences): EndRules {
            // Up to v0.5 the choice was one number: off, all, one.
            val old = prefs.getInt("repeat", 0)
            val song = prefs.getString("songEnd", null)
            val queue = prefs.getString("queueEnd", null)
            return EndRules(
                songEnd = SongEnd.entries.find { it.name == song }
                    ?: if (old == 2) SongEnd.ONE else SongEnd.NEXT,
                queueEnd = QueueEnd.entries.find { it.name == queue }
                    ?: if (old == 1) QueueEnd.REPEAT else QueueEnd.STOP,
                toFirst = prefs.getBoolean("toFirst", true),
                reshuffle = prefs.getBoolean("reshuffle", true),
                resumeNext = prefs.getBoolean("resumeNext", true),
                wrapQueues = prefs.getBoolean("wrapQueues", false),
                advanced = prefs.getBoolean("repeatAdvanced", false),
            )
        }
    }
}
