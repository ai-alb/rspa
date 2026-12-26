package app.rsmusa.data

import java.util.concurrent.ConcurrentHashMap

/**
 * How far a running scan is: [found] of [total] files are done. [path] is the folder last read,
 * empty before the first.
 */
data class ScanProgress(val found: Int = 0, val total: Int = 0, val path: String = "")

/**
 * What a move did: [ids] maps the old id of a moved song to its new one where Android gave it
 * another, [gone] are the ids of moved songs Android no longer lists, [failed] stayed put.
 */
class Moved(val ids: Map<Long, Long>, val gone: Set<Long>, val failed: Int)

/** Where moved files are now, by the path they had, for a screen that still holds an old one. */
object Renamed {
    private val to = ConcurrentHashMap<String, String>()

    fun add(paths: Map<String, String>) {
        for (entry in to.entries) paths[entry.value]?.let { entry.setValue(it) }
        to.putAll(paths)
    }

    fun now(path: String): String = to[path] ?: path
}

/**
 * The library, sorted by title. [list] is what is shown: the songs in [folders] and below, or all of
 * them when [folders] is null, but none shorter than [minMs]. [all] and [byId] keep every song, so a
 * playing queue stays whole.
 */
class Songs(val all: List<Song>, val folders: Set<String>?, private val excluded: Set<String>, minMs: Long) {
    val list: List<Song> = all.filter {
        (folders == null || inFolders(it.path, folders)) && !inFolders(it.path, excluded) &&
            // A length of zero is one not known, not a short song.
            (it.durationMs <= 0 || it.durationMs >= minMs)
    }
    val byId: Map<Long, Song> = all.associateBy { it.id }
    val totalMs: Long = list.sumOf { it.durationMs }

    // Why songs are not in [list], each counted once: outside [folders], else in an excluded
    // folder, else too short.
    val outside: Int by lazy {
        if (folders == null) 0 else all.count { !inFolders(it.path, folders) }
    }
    val inExcluded: Int by lazy {
        all.count { (folders == null || inFolders(it.path, folders)) && inFolders(it.path, excluded) }
    }
    val tooShort: Int get() = all.size - list.size - outside - inExcluded
}

/** Whether the file at [path] is in one of [folders] or in a folder below one. */
fun inFolders(path: String, folders: Set<String>): Boolean {
    var end = path.lastIndexOf('/')
    while (end > 0) {
        if (path.substring(0, end) in folders) return true
        end = path.lastIndexOf('/', end - 1)
    }
    return false
}
