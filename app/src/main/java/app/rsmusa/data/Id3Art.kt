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
import java.io.RandomAccessFile
import java.util.concurrent.Semaphore

/**
 * Reads the cover, comment, date and words in the ID3v2 tag at the start of a file (mostly MP3). The
 * platform reader skips a whole tag larger than 3 MB, so songs with a large cover need this.
 */
object Id3Art {
    private const val MAX_TAG = 16 * 1024 * 1024
    private const val FRONT_COVER = 3
    private const val OLD_TAG = 128
    private const val OLD_YEAR = 93
    private const val HEAD = 64 * 1024

    /** A full read holds the whole tag in memory, so only a few run at once. */
    private val fullReads = Semaphore(4)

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

    /**
     * The year of the tag's date, or 0. Only frame headers and the date are read, the rest (the
     * cover above all) is skipped over. Falls back to [text] where the frames cannot be walked.
     */
    fun year(path: String): Int {
        val year = newYear(path)
        return if (year != 0) year else oldYear(path)
    }

    private fun newYear(path: String): Int = try {
        RandomAccessFile(path, "r").use { quickYear(it) }
    } catch (_: IOException) {
        0
    } catch (_: RuntimeException) {
        null
    } ?: fullYear(path)

    private fun fullYear(path: String): Int {
        fullReads.acquireUninterruptibly()
        try {
            return yearOf(text(path).date)
        } finally {
            fullReads.release()
        }
    }

    private fun yearOf(date: String?): Int = date?.take(4)?.toIntOrNull() ?: 0

    /** The year in the old kind of tag, the last 128 bytes of a file, or 0. */
    private fun oldYear(path: String): Int = try {
        RandomAccessFile(path, "r").use { file ->
            val tag = ByteArray(OLD_TAG)
            if (file.length() >= tag.size) {
                file.seek(file.length() - tag.size)
                file.readFully(tag)
            }
            if (String(tag, 0, 3, Charsets.US_ASCII) != "TAG") 0
            else yearOf(String(tag, OLD_YEAR, 4, Charsets.US_ASCII))
        }
    } catch (_: IOException) {
        0
    }

    /** Null when only a full read can tell. */
    private fun quickYear(file: RandomAccessFile): Int? {
        val header = ByteArray(Id3Decoder.ID3_HEADER_LENGTH)
        val length = file.length()
        if (length < header.size) return 0
        // The start of the file in one read; most dates are in it.
        val head = ByteArray(minOf(length, HEAD.toLong()).toInt())
        file.readFully(head)
        fun take(from: Long, into: ByteArray) {
            if (from + into.size <= head.size) {
                head.copyInto(into, 0, from.toInt(), from.toInt() + into.size)
            } else {
                file.seek(from)
                file.readFully(into)
            }
        }
        take(0L, header)
        if (String(header, 0, 3, Charsets.US_ASCII) != "ID3") return 0
        val version = header[3].toInt()
        // Unsynchronised tags and extended headers are left to the decoder.
        if (version !in 2..4 || header[5].toInt() and 0xC0 != 0) return null
        val end = header.size + number(header, 6, 4, 7)
        val idLength = if (version == 2) 3 else 4
        val frame = ByteArray(if (version == 2) 6 else 10)
        var at = header.size.toLong()
        var older = 0
        while (at + frame.size <= minOf(end.toLong(), length)) {
            take(at, frame)
            // Padding fills the rest of the tag.
            if (frame[0] == 0.toByte()) break
            val id = String(frame, 0, idLength, Charsets.US_ASCII)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) return null
            val size = number(frame, idLength, idLength, if (version == 4) 7 else 8)
            at += frame.size
            if (size < 0 || at + size > end) return null
            if (id == "TDRC" || id == "TYER" || id == "TYE") {
                // Compressed or encrypted, or too long to be a date.
                if ((version != 2 && frame[9] != 0.toByte()) || size !in 2..64) return null
                val body = ByteArray(size)
                take(at, body)
                val year = yearOf(dateText(body))
                if (id == "TDRC") return year
                older = year
            }
            at += size
        }
        // Some writers give ID3 2.4 sizes the wrong way, so finding nothing there proves nothing.
        return if (older == 0 && version == 4) null else older
    }

    /** A number of [count] bytes from [from], each holding [bits] bits. */
    private fun number(bytes: ByteArray, from: Int, count: Int, bits: Int): Int {
        var out = 0
        for (i in from until from + count) out = (out shl bits) or (bytes[i].toInt() and 0xFF)
        return out
    }

    /** A text frame's body: the encoding, then the text. */
    private fun dateText(body: ByteArray): String {
        val charset = when (body[0].toInt()) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(body, 1, body.size - 1, charset).trimEnd('\u0000')
    }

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
