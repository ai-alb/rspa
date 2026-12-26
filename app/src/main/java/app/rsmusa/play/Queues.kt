package app.rsmusa.play

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class NamedQueue(val id: Long, val name: String)

/**
 * Which queues there are and which one is current. Their songs are in one file each, see [QueueStore].
 * Use from the main thread only.
 */
object Queues {
    private const val FIRST = 1L
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private val _all = MutableStateFlow(listOf(NamedQueue(FIRST, "Queue")))
    val all: StateFlow<List<NamedQueue>> = _all
    private val _current = MutableStateFlow(FIRST)
    val currentId: StateFlow<Long> = _current
    val current: Long get() = _current.value

    fun init(app: Context) {
        context = app
        prefs = app.getSharedPreferences("queues", Context.MODE_PRIVATE)
        val saved = prefs.getString("list", "").orEmpty().split('\n').mapNotNull { line ->
            val id = line.substringBefore('\t').toLongOrNull() ?: return@mapNotNull null
            NamedQueue(id, line.substringAfter('\t'))
        }
        if (saved.isNotEmpty()) _all.value = saved
        val chosen = prefs.getLong("current", FIRST)
        _current.value = if (_all.value.any { it.id == chosen }) chosen else _all.value.first().id
    }

    /** The queue from before there were several keeps its file. */
    fun store(id: Long) = QueueStore(context, if (id == FIRST) "queue" else "queue-$id")

    fun find(name: String): Long? = _all.value.firstOrNull { it.name == clean(name) }?.id

    fun add(name: String): Long {
        // Never an id used before: a removed queue's file may still be on its way out.
        val id = maxOf(prefs.getLong("last", FIRST), _all.value.maxOf { it.id }) + 1
        prefs.edit().putLong("last", id).apply()
        save(_all.value + NamedQueue(id, clean(name)))
        return id
    }

    fun rename(id: Long, name: String) =
        save(_all.value.map { if (it.id == id) NamedQueue(id, clean(name)) else it })

    /** Moves the queue [id] one place down the list, or up if [down] is false. False at the end. */
    fun move(id: Long, down: Boolean): Boolean {
        val list = _all.value.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = if (down) from + 1 else from - 1
        if (from < 0 || to !in list.indices) return false
        list.add(to, list.removeAt(from))
        save(list)
        return true
    }

    /** The current queue and the last one stay. */
    fun remove(id: Long) {
        if (id == current || _all.value.size < 2) return
        prefs.edit().remove("at_$id").remove("position_$id").apply()
        save(_all.value.filter { it.id != id })
    }

    fun choose(id: Long) {
        _current.value = id
        prefs.edit().putLong("current", id).apply()
    }

    fun keepPlace(id: Long, at: Int, positionMs: Long) {
        prefs.edit().putInt("at_$id", at).putLong("position_$id", positionMs).apply()
    }

    /** Where the queue [id] was left: the current song's place, and how far into it. */
    fun place(id: Long): Pair<Int, Long> = prefs.getInt("at_$id", 0) to prefs.getLong("position_$id", 0L)

    private fun clean(name: String) = name.replace('\n', ' ').replace('\t', ' ')

    private fun save(list: List<NamedQueue>) {
        _all.value = list
        prefs.edit().putString("list", list.joinToString("\n") { "${it.id}\t${it.name}" }).apply()
    }
}
