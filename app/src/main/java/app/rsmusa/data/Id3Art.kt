@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.data

import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.ApicFrame
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.CommentFrame
import androidx.media3.extractor.metadata.id3.Id3Decoder
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import java.io.DataInputStream
import java.io.File
import java.io.IOException

/**
 * Reads the cover, comment, date and words in the ID3v2 tag at the start of a file (mostly MP3). The
 * platform reader skips a whole tag larger than 3 MB, so songs with a large cover need this.
 */
object Id3Art {
    private const val MAX_TAG = 16 * 1024 * 1024
    private const val FRONT_COVER = 3

    /** The encoded picture, or null if the file has no such tag or the tag has no picture. */
    fun picture(path: String): ByteArray? = try {
        DataInputStream(File(path).inputStream().buffered()).use { input ->
            tag(input)?.let { fromTag(it) }
        }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    /** The tag's comment and recording date; null where it has none. */
    class Text(val comment: String?, val date: String?)

    /** Both are null if the file has no such tag. */
    fun text(path: String): Text = try {
        DataInputStream(File(path).inputStream().buffered()).use { input ->
            tag(input)?.let { textFrom(it) }
        }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    } ?: Text(null, null)

    /** The words kept in the tag, or null if the file has no such tag or the tag has none. */
    fun lyrics(path: String): String? = try {
        DataInputStream(File(path).inputStream().buffered()).use { input ->
            tag(input)?.let { lyricsFrom(it) }
        }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    private fun lyricsFrom(tag: ByteArray): String? {
        // Unsynchronised words: `USLT`, or `ULT` in ID3v2.2. The decoder hands them over unread.
        val decoder = Id3Decoder { _, id0, id1, id2, id3 ->
            (id0 == 'U'.code && id1 == 'S'.code && id2 == 'L'.code && id3 == 'T'.code) ||
                (id0 == 'U'.code && id1 == 'L'.code && id2 == 'T'.code)
        }
        val metadata = decoder.decode(tag, tag.size) ?: return null
        return (0 until metadata.length())
            .mapNotNull { metadata.get(it) as? BinaryFrame }
            .firstNotNullOfOrNull { words(it.data) }
    }

    /** A words frame: the encoding, three letters of language, a description, then the text. */
    private fun words(frame: ByteArray): String? {
        if (frame.size <= 4) return null
        val charset = when (frame[0].toInt()) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> return null
        }
        // The description ends with a zero as wide as one unit of the encoding.
        val width = if (frame[0].toInt() == 1 || frame[0].toInt() == 2) 2 else 1
        var at = 4
        while (at + width <= frame.size && (at until at + width).any { frame[it] != 0.toByte() }) at += width
        at += width
        if (at >= frame.size) return null
        return String(frame, at, frame.size - at, charset).trimEnd('\u0000').ifBlank { null }
    }

    private fun textFrom(tag: ByteArray): Text? {
        // Comment frames (`COMM`, `COM` in ID3v2.2) and date frames (`TDRC`, `TYER`, `TYE`). The
        // platform reader does not know `TDRC`, the date frame of ID3v2.4.
        val decoder = Id3Decoder { version, id0, id1, id2, id3 ->
            val comment = id0 == 'C'.code && id1 == 'O'.code && id2 == 'M'.code &&
                (version == 2 || id3 == 'M'.code)
            val recorded = id0 == 'T'.code && id1 == 'D'.code && id2 == 'R'.code && id3 == 'C'.code
            val year = id0 == 'T'.code && id1 == 'Y'.code && id2 == 'E'.code &&
                (version == 2 || id3 == 'R'.code)
            comment || recorded || year
        }
        val metadata = decoder.decode(tag, tag.size) ?: return null
        val frames = (0 until metadata.length()).map { metadata.get(it) }
        val comments = frames.filterIsInstance<CommentFrame>()
        val dates = frames.filterIsInstance<TextInformationFrame>()
        // Described ones are often players' own numbers (iTunNORM and the like).
        val comment = (comments.firstOrNull { it.description.isEmpty() } ?: comments.firstOrNull())?.text
        val date = (dates.firstOrNull { it.id == "TDRC" } ?: dates.firstOrNull())?.values?.firstOrNull()
        return Text(comment, date)
    }

    private fun tag(input: DataInputStream): ByteArray? {
        val header = ByteArray(Id3Decoder.ID3_HEADER_LENGTH)
        input.readFully(header)
        if (String(header, 0, 3, Charsets.US_ASCII) != "ID3") return null
        // The size is four bytes of seven bits each, and does not count the header.
        var body = 0
        for (i in 6..9) body = (body shl 7) or (header[i].toInt() and 0x7F)
        if (body > MAX_TAG) return null
        val tag = header.copyOf(header.size + body)
        input.readFully(tag, header.size, body)
        return tag
    }

    private fun fromTag(tag: ByteArray): ByteArray? {
        // Only picture frames: `APIC`, or `PIC` in ID3v2.2.
        val decoder = Id3Decoder { _, id0, id1, id2, id3 ->
            (id0 == 'A'.code && id1 == 'P'.code && id2 == 'I'.code && id3 == 'C'.code) ||
                (id0 == 'P'.code && id1 == 'I'.code && id2 == 'C'.code)
        }
        val metadata = decoder.decode(tag, tag.size) ?: return null
        val pictures = (0 until metadata.length()).mapNotNull { metadata.get(it) as? ApicFrame }
        // A tag can hold an empty picture next to a good one.
        val full = pictures.filter { it.pictureData.isNotEmpty() }.ifEmpty { pictures }
        val best = full.firstOrNull { it.pictureType == FRONT_COVER } ?: full.firstOrNull()
        return best?.pictureData
    }
}
