package app.rsmusa.data

/**
 * [songs] as a .csv table with their [plays] by file path, one row each. It starts with a byte order
 * mark: without one some spreadsheets garble Japanese and Chinese names.
 */
fun csv(songs: List<Song>, plays: Map<String, Int>): String = buildString {
    append('\uFEFF')
    row(listOf("Rank", "Title", "Artist", "Album", "Play count", "Duration (seconds)", "File"))
    songs.forEachIndexed { index, song ->
        row(
            listOf(
                (index + 1).toString(), song.title, song.artist, song.album,
                (plays[song.path] ?: 0).toString(), (song.durationMs / 1000).toString(), song.path,
            ),
        )
    }
}

private fun StringBuilder.row(cells: List<String>) {
    cells.joinTo(this, ",") {
        // A spreadsheet runs a cell starting like this as a formula; the ' makes it plain text.
        val text = if (it.isNotEmpty() && it[0] in "=+-@") "'$it" else it
        "\"" + text.replace("\"", "\"\"") + "\""
    }
    append("\r\n")
}
