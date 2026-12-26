package app.rsmusa.data

import java.io.File
import java.io.IOException

/** One line of a song's words; [atMs] is null when the file has no times. */
data class LyricLine(
    val atMs: Long?,
    val text: String,
    /** The translation and the word list shown under the line, if the song has them. */
    val english: String? = null,
    val words: String? = null,
)

/**
 * A song's words, none if it has none. [fromFile]: they are from a `.lrc` file, else from its tag.
 * [both]: the song has a `.lrc` file and words in its tag, so there is a choice.
 */
data class SongWords(val lines: List<LyricLine>, val fromFile: Boolean, val both: Boolean = false)

/** A `.lrc` file as it is written. */
data class LrcFile(val name: String, val text: String)

/**
 * A song's words: what its own tag holds or the `.lrc` file lying next to it under the same name.
 * Reads the disk: not for the main thread.
 */
object Lyrics {
    private const val MAX_BYTES = 1L * 1024 * 1024
    private val time = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\]""")
    private val offset = Regex("""^\[offset:\s*([+-]?\d{1,9})\s*\]""", RegexOption.IGNORE_CASE)
    private val about = Regex("""^\[[a-zA-Z#]+:.*\]$""")

    /** [preferFile] picks the `.lrc` file when the song has that and words in its tag. */
    fun load(songPath: String, preferFile: Boolean): SongWords {
        val file = raw(songPath)
        val own = embedded(songPath)
        // A blank file does not stand in the way of the words in the tag.
        val written = file != null && file.text.isNotBlank()
        val fromFile = file != null && (own == null || preferFile && written)
        val text = if (fromFile) file.text else own
        return SongWords(text?.let { parse(it) }.orEmpty(), fromFile, written && own != null)
    }

    fun embedded(path: String): String? = when (path.substringAfterLast('.').lowercase()) {
        "mp3" -> Id3Art.lyrics(path)
        "opus", "ogg", "oga" -> words(OggArt.comments(path))
        // FLAC, M4A, WAV and the rest: TagLib reads them all.
        else -> words(TagWriter.read(path).orEmpty())
    }?.takeIf { it.isNotBlank() }

    private fun words(tags: Map<String, String>): String? = tags["LYRICS"] ?: tags["UNSYNCEDLYRICS"]

    /** The file's own text, or null when there is none that can be read. */
    fun raw(songPath: String): LrcFile? {
        val base = songPath.substringBeforeLast('.')
        val file = listOf("$base.lrc", "$base.LRC").map(::File).firstOrNull { it.isFile } ?: return null
        return try {
            if (file.length() > MAX_BYTES) null else LrcFile(file.name, decode(file.readBytes()))
        } catch (e: IOException) {
            null
        }
    }

    private fun decode(bytes: ByteArray): String {
        val utf16 = bytes.size >= 2 &&
            ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) ||
                (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))
        val charset = if (utf16) Charsets.UTF_16 else Charsets.UTF_8
        return String(bytes, charset).removePrefix("\uFEFF")
    }

    fun parse(text: String): List<LyricLine> {
        val timed = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()
        var shift = 0L
        for (raw in text.lineSequence()) {
            var rest = raw.trim()
            val moved = offset.find(rest)
            if (moved != null) {
                shift = moved.groupValues[1].toLong()
                continue
            }
            // A line sung more than once carries all its times in front.
            val times = mutableListOf<Long>()
            var found = time.find(rest)
            while (found != null) {
                val (minutes, seconds, part) = found.destructured
                times += minutes.toLong() * 60_000 + seconds.toLong() * 1000 + part.padEnd(3, '0').toLong()
                rest = rest.substring(found.value.length).trimStart()
                found = time.find(rest)
            }
            if (times.isNotEmpty()) {
                for (at in times) timed += LyricLine(at, rest)
            } else if (!about.matches(rest)) {
                plain += LyricLine(null, rest)
            }
        }
        if (timed.isEmpty()) return plain.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() }
        // A positive offset shows the words sooner.
        return timed.map { it.copy(atMs = (it.atMs ?: 0L) - shift) }.sortedBy { it.atMs }
    }
}
