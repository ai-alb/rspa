package app.rsmusa.data

import android.content.SharedPreferences
import java.io.File
import java.io.IOException

/**
 * Translation of timed lyrics by an LLM, kept beside the song as `<song>.tl.lrc` (English lines) and
 * `<song>.gl.lrc` (word = meaning), with the times of the lyric lines. Same prompt, answer format and
 * checks as the Windows player. Reads and writes the disk where said: not for the main thread.
 */
object LyricsTl {
    private const val MAX_BYTES = 1L * 1024 * 1024
    private const val MARK = "[rsmusa:"

    /** What a pasted answer led to, as a message for the user; [saved] when a file was written. */
    data class Result(val message: String, val saved: Boolean)

    // The song and lines last copied: an answer takes a while, and the song may have changed.
    // Kept on disk, as the app can be closed while the user is in the LLM's app.
    private const val COPIED_SONG = "lyrics_song"
    private const val COPIED_LINES = "lyrics_lines"

    /** The lines that get a translation: timed, not empty, not only the note mark. */
    fun usable(lines: List<LyricLine>): List<LyricLine> =
        lines.filter { it.atMs != null && it.text.isNotBlank() && it.text.trim() != "\u266a" }

    /** The text for the clipboard: the prompt and one numbered line per lyric line. */
    fun request(kept: SharedPreferences, songPath: String, title: String, artist: String, lines: List<LyricLine>): String {
        val used = usable(lines)
        kept.edit().putString(COPIED_SONG, songPath).putString(COPIED_LINES, mark(used)).apply()
        val song = listOf(title.trim(), artist.trim()).filter { it.isNotEmpty() }
            .joinToString(" by ").replace('\n', ' ').replace('\r', ' ')
        val text = StringBuilder(prompt(used.size, song))
        used.forEachIndexed { i, line -> text.append(i + 1).append(" | ").append(flat(line.text)).append('\n') }
        return text.toString()
    }

    /** Saves the answer [text] for the lines [lines] of the song. Writes the disk. */
    fun apply(kept: SharedPreferences, songPath: String, lines: List<LyricLine>, text: String): Result {
        val used = usable(lines)
        if (used.isEmpty()) return fail("This song has no timed lyrics")
        val mark = mark(used)
        val asked = kept.getString(COPIED_SONG, null)
        if (asked != null && (asked != songPath || kept.getString(COPIED_LINES, null) != mark)) {
            return fail("These lyrics are not the ones that were copied. Press LLM copy again for this song")
        }
        // The last text of a number wins: a copy of a whole chat holds the question first.
        val answers = HashMap<Int, Pair<String, String>>()
        for ((n, answer) in parse(text)) {
            val english = answer.substringBefore("||").trim().trimEnd('|').trim()
            val words = answer.substringAfter("||", "").trim().trimStart('|').trim()
            answers[n] = english to words
        }
        val english = StringBuilder()
        val words = StringBuilder()
        var found = 0
        var hit = 0
        var wordHit = 0
        var same = 0
        used.forEachIndexed { i, line ->
            val (en, gl) = answers[i + 1] ?: return@forEachIndexed
            found++
            val stamp = stamp(line.atMs ?: 0L)
            if (en.isNotEmpty()) {
                if (en == flat(line.text).trim()) same++
                english.append('[').append(stamp).append(']').append(en).append('\n')
                hit++
            }
            if ('=' in gl) {
                words.append('[').append(stamp).append(']').append(gl).append('\n')
                wordHit++
            }
        }
        if (found * 2 < used.size) {
            return fail("Only $found of ${used.size} lines found. Copy the whole answer, with the line numbers")
        }
        if (hit == 0 && wordHit == 0) return fail("The answer has no English lines and no word lists")
        if (hit >= 3 && same * 10 >= hit * 9) {
            return fail("The pasted text is the lyrics themselves, not a translation. Copy the answer first")
        }
        val head = "$MARK$mark]\n"
        if (hit > 0 && !write(side(songPath, "tl"), head + english)) return fail("Could not save the translation")
        if (wordHit > 0 && !write(side(songPath, "gl"), head + words)) return fail("Could not save the word lists")
        val message = when {
            wordHit == 0 -> "Translation saved: $hit lines"
            hit == 0 -> "Word lists saved: $wordHit lines. The answer has no English lines"
            else -> "Translation saved: $hit lines, word lists: $wordHit lines"
        }
        return Result(message, true)
    }

    /** [lines] with what the files beside the song say under them. Reads the disk. */
    fun attach(songPath: String, lines: List<LyricLine>): List<LyricLine> {
        val used = usable(lines)
        if (used.isEmpty()) return lines
        val mark = mark(used)
        val english = read(side(songPath, "tl"), mark)
        val words = read(side(songPath, "gl"), mark)
        if (english.isEmpty() && words.isEmpty()) return lines
        return lines.map {
            val at = it.atMs
            if (at == null || it.text.isBlank()) {
                it
            } else {
                it.copy(english = english[hundredths(at)], words = words[hundredths(at)])
            }
        }
    }

    private fun side(songPath: String, kind: String) = File("${songPath.substringBeforeLast('.')}.$kind.lrc")

    /** Text by time. Empty when the file was made for other lyrics; a file with no mark is taken. */
    private fun read(file: File, mark: String): Map<Long, String> {
        val text = try {
            if (!file.isFile || file.length() > MAX_BYTES) return emptyMap()
            file.readText().removePrefix("\uFEFF")
        } catch (e: IOException) {
            return emptyMap()
        }
        if (text.startsWith(MARK) && !text.startsWith("$MARK$mark]")) return emptyMap()
        return Lyrics.parse(text).mapNotNull { line -> line.atMs?.let { hundredths(it) to line.text } }.toMap()
    }

    /** Written beside first, then moved over, so a failure leaves the old file whole. */
    private fun write(file: File, text: String): Boolean {
        val beside = File(file.path + ".rsmusa-tmp")
        return try {
            beside.writeText(text)
            if (!beside.renameTo(file)) throw IOException("rename refused")
            true
        } catch (e: IOException) {
            beside.delete()
            false
        }
    }

    private fun fail(message: String) = Result(message, false)

    /** Tells one set of lyric lines from another. */
    private fun mark(used: List<LyricLine>): String =
        Integer.toHexString(used.joinToString("\n") { it.text.trim() }.hashCode())

    private fun flat(text: String) = text.replace('\r', ' ').replace('\n', ' ').replace('|', ' ')

    private fun hundredths(ms: Long): Long = (ms.coerceAtLeast(0L) + 5) / 10

    /** `mm:ss.xx` of an LRC time tag. */
    private fun stamp(ms: Long): String {
        val cs = hundredths(ms)
        fun two(n: Long) = n.toString().padStart(2, '0')
        return "${two(cs / 6000)}:${two(cs % 6000 / 100)}.${two(cs % 100)}"
    }

    /**
     * Answer lines as number and text: `1 | text`, also `1. text`, `1) text`, table rows. Text copied
     * from a rendered page can hold many answer lines on one line: it is cut at every `n |` mark.
     */
    private fun parse(text: String): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            var from = 0
            for (cut in marks.findAll(line).map { it.range.first }.filter { it > 0 } + line.length) {
                one(line.substring(from, cut))?.let { out += it }
                from = cut
            }
        }
        return out
    }

    // `||` divides the English line from the word list: it does not start a new answer line.
    private val marks = Regex("""(?<![^ \t])[0-9]{1,4}(?=[ \t*]*\|(?!\|))""")
    private val numbered = Regex("""^([0-9]{1,4})(?![0-9])[ \t|.:)\-*]*(.*)$""")

    private fun one(part: String): Pair<Int, String>? {
        val line = part.trim().trimStart('*', '`', '>', '#', '|', '-', '+', ' ', '\t')
        val match = numbered.find(line) ?: return null
        val (number, rest) = match.destructured
        return number.toInt() to rest.trim().trimEnd('*', '`', '|', ' ', '\t').trim()
    }

    private fun prompt(n: Int, song: String): String = buildString {
        append("You translate song lyrics into English and explain every word, for a listener who follows along line by line and learns the language.\n")
        if (song.isNotEmpty()) append("Song: $song\n")
        append("Below are $n lyric lines, each as `number | original line`. The language may be Korean, Japanese, Chinese or another one, and may change from line to line.\n\n")
        append("Rules:\n")
        append("- Answer with exactly $n lines, numbered 1 to $n, same numbers, same order. Never merge, split, skip or reorder lines.\n")
        append("- Format of every answer line: number | English line || word = meaning ; word = meaning ; word = meaning\n")
        append("- Translate meaning and feeling, not word by word. Natural English a native speaker would accept as lyrics. Keep tone, slang, imagery. Do not censor or soften.\n")
        append("- Read all lines first and use the whole song as context: who speaks, to whom, tense, pronouns. A sentence that runs over several lines: each line gets its own part that still reads well alone.\n")
        append("- A phrase that repeats (chorus) gets the same English every time.\n")
        append("- Idioms: give the meaning, not the literal words. Names of people and places stay as they are.\n")
        append("- After `||` list the words of the original line, in the order of the line, one `word = meaning` pair for each, separated by ` ; `. Write each word as it stands in the line (original script, no romanization). Particles and endings stay with their word. The meaning is what that word means in this line, in one to three English words, for example `눈물이 = tears` or `食べた = ate`. The same word gets the same meaning every time.\n")
        append("- Leave the whole text empty (for example `7 |`, no `||`) for a line that is only sounds (la la, oh, yeah) or only a name, and for a line that is already fully English. A mixed line gets one full English line and pairs for its non-English words.\n")
        append("- No notes, no explanation, no intro, no outro, no romanization. Never use the characters | or ; inside the English text, a word or a meaning (use a comma instead).\n")
        append("- Put the whole answer in one code block, so it can be copied as is.\n\n")
    }
}
