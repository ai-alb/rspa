package app.rsmusa.data

/** A web address: with `www.`, or ending as the sites that stamp their name into tags do. */
private val SITE = Regex(
    """(?<![\w.@-])(?:www\.[a-z0-9-]+(?:\.[a-z0-9-]+)+|[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|net|org|info|biz|mobi|xyz|in|pk|cc))(?:/\S*)?(?![\w-])""",
    RegexOption.IGNORE_CASE,
)
private val RATE = Regex("""(?<!\w)\d{2,3}\s?kbps(?!\w)""", RegexOption.IGNORE_CASE)
private val BRACKETED = Regex("""[(\[\{][^()\[\]\{\}]*[)\]\}]""")
private val BETWEEN = Regex("""\s*(?:\||::)\s*|\s+[-\u2013\u2014]\s+""")
private val SPACES = Regex("""\s{2,}""")

private fun junkIn(text: String) = SITE.containsMatchIn(text) || RATE.containsMatchIn(text)

/** [text] without web addresses and bit rates; as it is when nothing else would be left. */
fun cleanTag(text: String): String {
    // Most tags hold neither, and a library has thousands.
    if ('.' !in text && !text.contains("kbps", ignoreCase = true)) return text
    if (!junkIn(text)) return text
    val bare = BRACKETED.replace(text) { if (junkIn(it.value)) "" else it.value }
    val out = StringBuilder()
    var from = 0
    var mark = ""
    fun take(part: String) {
        var kept = part
        if (junkIn(part)) {
            kept = RATE.replace(SITE.replace(part, ""), "").trim()
            if (kept.none { it.isLetterOrDigit() }) return
        }
        if (out.isNotEmpty()) out.append(mark)
        out.append(kept)
    }
    for (between in BETWEEN.findAll(bare)) {
        take(bare.substring(from, between.range.first))
        mark = between.value
        from = between.range.last + 1
    }
    take(bare.substring(from))
    return SPACES.replace(out, " ").trim().ifEmpty { text }
}

/** This song with the text of its file in title, artist and album. */
fun Song.asTagged(): Song {
    val real = fileTitle ?: return this
    return copy(
        title = real,
        artist = fileArtist ?: artist,
        album = fileAlbum ?: album,
        fileTitle = null,
        fileArtist = null,
        fileAlbum = null,
    )
}

/** This song with the extra things hidden from title, artist and album, or not ([hide]). */
fun Song.tidied(hide: Boolean): Song {
    val real = asTagged()
    if (!hide) return real
    val title = cleanTag(real.title)
    val artist = cleanTag(real.artist)
    val album = cleanTag(real.album)
    if (title == real.title && artist == real.artist && album == real.album) return real
    return real.copy(
        title = title,
        artist = artist,
        album = album,
        fileTitle = real.title,
        fileArtist = real.artist,
        fileAlbum = real.album,
    )
}

/** The song as the Now playing tab and the notification name it. */
fun Song.asPlaying(): Song = tidied(TagRules.hideNow || TagRules.hideAll)
