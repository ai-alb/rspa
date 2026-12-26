package app.rsmusa.play

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The queue being read from disk after a switch, and the songs added to it meanwhile, so that
 * neither an add nor a new list takes it for an empty one. Use from the main thread only.
 */
class Unread(private val disk: CoroutineScope) {
    private var id: Long? = null
    private val added = ArrayList<Pair<LongArray, Boolean>>()

    fun begin(queue: Long) {
        id = queue
    }

    fun isAt(queue: Long): Boolean = id == queue

    /** [ids] are to go after the current song ([next]) or last, once the queue is read. */
    fun add(ids: LongArray, next: Boolean) {
        added.add(ids to next)
    }

    /** The queue is read, or no longer wanted: returns what was added to it. */
    fun take(): List<Pair<LongArray, Boolean>> {
        val taken = added.toList()
        id = null
        added.clear()
        return taken
    }

    /** Before another queue takes over: what was added to an unread one goes to its file. */
    fun leave() {
        val queue = id ?: return
        val taken = take()
        if (taken.isEmpty()) return
        val store = Queues.store(queue)
        val at = Queues.place(queue).first
        disk.launch {
            val saved = store.read()
            var q = saved?.let { PlayQueue(it.first, it.second, at.coerceIn(0, it.first.size - 1)) }
            for ((ids, next) in taken) {
                q = q?.with(ids, next) ?: PlayQueue(ids, IntArray(ids.size) { it }, 0)
            }
            q?.let { store.write(it.ids, it.order) }
        }
    }
}
