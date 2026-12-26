package app.rsmusa.data

/** The song picked for a file out of what a site found; [sure] is false when a person should look first. */
data class TagPick(val song: TagFound, val sure: Boolean)

/** Matches found songs to a file, and tells what would change. No network, no disk. */
object TagMatch {
    private const val SHORTEST_PART = 4

    /**
     * Sure: same title and artist, and the same album or no album tag. Another album may be a single
     * or a compilation, whose year and track belong elsewhere.
     */
    fun best(found: List<TagFound>, artist: String, title: String, album: String): TagPick? {
        val t = plain(title)
        val a = plain(artist)
        val b = plain(album)
        val strong = found.filter { t.isNotEmpty() && plain(it.title) == t && sameArtist(a, plain(it.artist)) }
        strong.firstOrNull { b.isNotEmpty() && plain(it.album) == b }?.let { return TagPick(it, true) }
        strong.firstOrNull()?.let { return TagPick(it, b.isEmpty()) }
        return found.firstOrNull()?.let { TagPick(it, false) }
    }

    /** The tags, by TagLib name, that [found] would change in a file that has [now]. */
    fun changes(now: Map<String, String>, found: TagFound): Map<String, String> = buildMap {
        fun old(name: String) = now[name].orEmpty().trim()
        fun differs(name: String, value: String) {
            if (value.isNotBlank() && value.trim() != old(name)) put(name, value.trim())
        }
        differs("TITLE", found.title)
        differs("ARTIST", found.artist)
        differs("ALBUM", found.album)
        // A full date of the same year says more than the year alone.
        if (old("DATE").take(4) != found.year) differs("DATE", found.year)
        // "3/12" and "03" are track 3 too.
        val track = found.track.toIntOrNull()
        if (track != null && old("TRACKNUMBER").substringBefore('/').trim().toIntOrNull() != track) {
            differs("TRACKNUMBER", found.track)
        }
    }

    private fun plain(words: String) = words.filter { it.isLetterOrDigit() }.lowercase()

    /**
     * One name inside the other ("Artist" and "Artist feat. X") counts only when the shorter is long
     * enough not to sit in an unrelated name by chance. Counted in bytes: two CJK letters pass.
     */
    private fun sameArtist(one: String, two: String): Boolean {
        if (one.isEmpty() || two.isEmpty()) return false
        if (one == two) return true
        val (short, long) = if (one.length <= two.length) one to two else two to one
        return short.toByteArray().size >= SHORTEST_PART && short in long
    }
}
