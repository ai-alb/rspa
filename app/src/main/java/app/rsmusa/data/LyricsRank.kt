package app.rsmusa.data

import java.text.Normalizer
import kotlin.math.abs

/** What the song being searched for is, to put the answers that fit it best first. */
class LyricsWant(title: String, artist: String, private val seconds: Int) {
    private val titles: List<String>
    private val singer: String

    init {
        var name = title.trim().replace(trackNumber, "")
        var by = artist.trim()
        if (by.isEmpty()) {
            val both = dashed.find(name)
            if (both != null) {
                by = both.groupValues[1].trim()
                name = both.groupValues[2].trim()
            }
        }
        by = by.split(guests).first().trim()
        val short = name.replace(bracketed, " ").replace(version, "").replace(spaces, " ").trim()
        titles = listOf(norm(short.ifEmpty { name }), norm(name))
        singer = norm(by)
    }

    /** Higher fits better. Nothing is left out for a low score. */
    fun score(found: FoundLyrics): Int = titleScore(norm(found.title)) + artistScore(norm(found.artist)) +
        lengthScore(found.seconds) + if (found.synced) 3 else 1

    private fun titleScore(title: String): Int = when {
        title.isEmpty() -> 0
        title in titles -> 4
        titles.first().isNotEmpty() && (titles.first() in title || title in titles.first()) -> 1
        else -> 0
    }

    private fun artistScore(artist: String): Int = when {
        singer.isEmpty() -> 0
        artist == singer -> 3
        artist.isNotEmpty() && (singer in artist || artist in singer) -> 2
        else -> 0
    }

    // Another length usually means another version, whose times do not fit.
    private fun lengthScore(length: Int): Int {
        if (seconds <= 0 || length <= 0) return 0
        val off = abs(length - seconds)
        return when {
            off <= 3 -> 6
            off <= 6 -> 3
            off <= 10 -> 0
            off <= 30 -> -4
            else -> -8
        }
    }

    private companion object {
        // "01 - " or "7. ", but not the start of "2-Step".
        val trackNumber = Regex("""^\s*(?:\d{2,3}\s*[-._)]\s*|\d{1,3}\s*[-._)]\s+)""")
        val dashed = Regex("""^(.+?)\s+-\s+(.+)$""")
        val guests = Regex("""\s*(?:;|\s+feat\.?\s|\s+ft\.?\s|\s+featuring\s)\s*""", RegexOption.IGNORE_CASE)
        val bracketed = Regex("""\s*[\(\[（［【].*?[\)\]）］】]\s*""")
        val version = Regex("""\s+-\s+(?:remaster|live|mono|stereo|single|radio|version|edit).*$""", RegexOption.IGNORE_CASE)
        val spaces = Regex("""\s+""")
        val accents = Regex("""[\u0300-\u036f]""")
        val inside = Regex("""\(.*?\)|\[.*?\]|【.*?】""")
        val others = Regex("""\b(?:feat|ft|featuring)\b.*$""")
        val signs = Regex("""[^\p{L}\p{M}\p{N}]+""")

        /** Lower case letters and digits of every script, without accents and bracketed additions. */
        fun norm(text: String): String {
            var plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFKD).replace(accents, "")
            // A title that is one bracket keeps its text.
            val cut = plain.replace(inside, " ")
            if (cut.any { it.isLetterOrDigit() }) plain = cut
            return plain.replace(others, " ").replace(signs, " ").trim()
        }
    }
}
