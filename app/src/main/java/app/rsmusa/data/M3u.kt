package app.rsmusa.data

import android.net.Uri

/** [songs] as the text of an .m3u playlist: each with its length, names and full path. */
fun m3u(songs: List<Song>): String = buildString {
    append("#EXTM3U\n")
    for (song in songs) {
        val name = "${song.artist} - ${song.title}".replace('\n', ' ').replace('\r', ' ')
        append("#EXTINF:").append(song.durationMs / 1000).append(',').append(name).append('\n')
        append(song.path).append('\n')
    }
}

/** What an .m3u file gave: the paths of the songs found here, out of [entries] lines naming a file. */
class M3uFound(val paths: List<String>, val entries: Int)

/**
 * The songs of the .m3u text [text] among [songs]. A line may name a file by a full, relative,
 * file:// or Windows path, so the file name must match and then the song with the most folders in
 * common, from the file upwards, wins. Songs that share nothing but the name are not guessed between.
 */
fun m3uFind(text: String, songs: List<Song>): M3uFound {
    val byName = songs.groupBy { it.path.substringAfterLast('/').lowercase() }
    val paths = ArrayList<String>()
    var entries = 0
    for (raw in text.removePrefix("\uFEFF").lineSequence()) {
        var line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) continue
        entries++
        if (line.startsWith("file:", ignoreCase = true)) line = Uri.parse(line).path ?: continue
        val parts = line.replace('\\', '/').split('/').asReversed()
        val named = byName[parts.first().lowercase()] ?: continue
        val shared = named.map { sharedEnd(parts, it.path) }
        val best = shared.max()
        if (best < 2 && named.size > 1) continue
        paths.add(named[shared.indexOf(best)].path)
    }
    return M3uFound(paths.distinct(), entries)
}

/** How many names, counted from the file upwards, [reversed] and [path] have in common. */
private fun sharedEnd(reversed: List<String>, path: String): Int {
    val other = path.split('/').asReversed()
    var n = 0
    while (n < reversed.size && n < other.size && reversed[n].equals(other[n], ignoreCase = true)) n++
    return n
}
