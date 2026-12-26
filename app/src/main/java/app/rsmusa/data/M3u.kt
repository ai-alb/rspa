package app.rsmusa.data

/** [songs] as the text of an .m3u playlist: each with its length, names and full path. */
fun m3u(songs: List<Song>): String = buildString {
    append("#EXTM3U\n")
    for (song in songs) {
        val name = "${song.artist} - ${song.title}".replace('\n', ' ').replace('\r', ' ')
        append("#EXTINF:").append(song.durationMs / 1000).append(',').append(name).append('\n')
        append(song.path).append('\n')
    }
}
