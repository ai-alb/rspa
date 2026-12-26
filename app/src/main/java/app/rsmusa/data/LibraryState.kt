package app.rsmusa.data

/** How long the last start and scan took, shown to the user. */
data class Timings(
    val loadMs: Long = 0,
    val listMs: Long = 0,
    val error: String? = null,
)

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
