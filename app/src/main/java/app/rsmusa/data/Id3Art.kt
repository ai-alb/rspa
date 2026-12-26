@file:androidx.annotation.OptIn(UnstableApi::class)

package app.rsmusa.data

import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.ApicFrame
import androidx.media3.extractor.metadata.id3.CommentFrame
import androidx.media3.extractor.metadata.id3.Id3Decoder
import java.io.DataInputStream
import java.io.File
import java.io.IOException

/**
 * Reads the cover in the ID3v2 tag at the start of a file (mostly MP3). The platform reader
 * skips a whole tag larger than 3 MB, so songs with a large cover need this.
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

    /** The text of the first comment without a description, else of the first comment; or null. */
    fun comment(path: String): String? = try {
        DataInputStream(File(path).inputStream().buffered()).use { input ->
            tag(input)?.let { commentFrom(it) }
        }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    private fun commentFrom(tag: ByteArray): String? {
        // Only comment frames: `COMM`, or `COM` in ID3v2.2.
        val decoder = Id3Decoder { version, id0, id1, id2, id3 ->
            id0 == 'C'.code && id1 == 'O'.code && id2 == 'M'.code && (version == 2 || id3 == 'M'.code)
        }
        val metadata = decoder.decode(tag, tag.size) ?: return null
        val comments = (0 until metadata.length()).mapNotNull { metadata.get(it) as? CommentFrame }
        // Described ones are often players' own numbers (iTunNORM and the like).
        return (comments.firstOrNull { it.description.isEmpty() } ?: comments.firstOrNull())?.text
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
