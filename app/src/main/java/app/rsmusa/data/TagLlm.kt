package app.rsmusa.data

/**
 * Tags put right by an LLM: one numbered line per song goes out with a prompt, the same lines come
 * back. Same prompt and line format as the Windows player.
 */
object TagLlm {
    /** The tags of a line, in line order after the number. */
    private val KEYS = listOf("ARTIST", "ALBUM", "TITLE", "TRACKNUMBER", "DATE", "GENRE")

    /** The older answer form stops at the title. */
    private const val SHORT = 3

    private const val PROMPT = "These song tags came out wrong (garbled, romanized or mistranslated) or are missing. " +
        "Correct each one to the official English artist, album and title, and fill in the track number on that " +
        "album, the release year and the genre. Keep every line, its number and the format: Number | Artist | " +
        "Album | Title | Track | Year | Genre. Track is a plain number, Year is four digits. Leave a field empty " +
        "if you do not know it. If you are not sure of a line, keep the original text and add \" ?\" (a space and " +
        "a question mark) at the end of the line. Reply with the corrected lines only, no comments, no code block.\n\n"

    /** What one line of the answer says: the fields by tag name, and whether the LLM was sure. */
    class Line(val number: Int, val fields: Map<String, String>, val sure: Boolean)

    /** The text for the clipboard. [tags] holds each song's tags in order, null for a file that cannot be read. */
    fun request(tags: List<Map<String, String>?>): String = buildString {
        append(PROMPT)
        tags.forEachIndexed { i, own ->
            if (own != null) {
                append(i + 1)
                for (key in KEYS) append(" | ").append(clean(own[key].orEmpty()))
                append('\n')
            }
        }
    }

    /** The clipboard still holds what was copied, not an answer. */
    fun isRequest(text: String) = text.trimStart().startsWith(PROMPT.take(40))

    fun parse(text: String): List<Line> = text.lineSequence().mapNotNull { raw ->
        var line = raw.trim()
        if (line.startsWith("```") || '|' !in line) return@mapNotNull null
        val sure = !line.endsWith(" ?")
        if (!sure) line = line.dropLast(2).trimEnd()
        val parts = line.split('|')
        if (parts.size != SHORT + 1 && parts.size != KEYS.size + 1) return@mapNotNull null
        val number = parts[0].trim().trimStart('#').trimEnd('.', ')').trim().toIntOrNull() ?: return@mapNotNull null
        val fields = parts.drop(1).mapIndexed { i, value -> KEYS[i] to normal(KEYS[i], value) }.toMap()
        Line(number, fields, sure)
    }.toList()

    /** What to write: fields with a text that differs from the file's. An empty field changes nothing. */
    fun changes(own: Map<String, String>, line: Line): Map<String, String> = line.fields.filter { (key, value) ->
        val now = own[key].orEmpty().trim()
        when {
            value.isEmpty() -> false
            key == "TRACKNUMBER" -> value != track(now)
            // A full date of the same year says more than the year.
            key == "DATE" -> !now.startsWith(value)
            // The LLM was sent the cleaned value: a line it kept is no change.
            else -> value != clean(now)
        }
    }

    private fun clean(text: String) = text.replace('|', '/').replace('\r', ' ').replace('\n', ' ').trim()

    private fun normal(key: String, raw: String): String {
        val value = raw.trim()
        return when {
            value == "?" -> ""
            key == "TRACKNUMBER" -> track(value)
            key == "DATE" -> if (YEAR.matches(value)) value else ""
            else -> value
        }
    }

    private val YEAR = Regex("""\d{4}[\d-]*""")

    /** The part before a `/`, a number above 0, or nothing. */
    private fun track(text: String): String =
        text.substringBefore('/').trim().toIntOrNull()?.takeIf { it > 0 }?.toString().orEmpty()
}
