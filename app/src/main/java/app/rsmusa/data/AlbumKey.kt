package app.rsmusa.data

/**
 * Names the album of [song] by the merge strategy [merge]: songs with equal keys are one album.
 * The strategy is part of the key, so that a page opened by one stays whole when it is changed.
 * The album's name comes after the first line break.
 */
fun albumKey(song: Song, merge: Int = TagRules.albumMerge): String {
    fun part(bit: Int, value: String) = if (merge and bit == 0) "" else value.replace('\n', ' ')
    val artist = part(TagRules.SAME_ALBUM_ARTIST, song.listedAlbumArtist)
    val composer = part(TagRules.SAME_COMPOSER, song.composer)
    val year = part(TagRules.SAME_YEAR, song.year.toString())
    return "$merge\u0001$artist\u0001$composer\u0001$year\n${song.album}"
}

/** The name in an album's key. */
fun albumName(key: String): String = key.substringAfter('\n')

/** Which songs belong to the album of [key]. */
fun albumMember(key: String): (Song) -> Boolean {
    val merge = key.substringBefore('\u0001').toIntOrNull() ?: 0
    return { albumKey(it, merge) == key }
}

/** The album-artist the song is listed, sorted and merged under. The tag itself stays as it is. */
val Song.listedAlbumArtist: String
    get() = albumArtist.ifEmpty { if (TagRules.artistFills) artist else "" }
