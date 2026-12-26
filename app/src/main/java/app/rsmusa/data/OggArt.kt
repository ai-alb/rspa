package app.rsmusa.data

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads the cover stored in the comments of an Ogg Opus or Ogg Vorbis file
 * (`METADATA_BLOCK_PICTURE`, or the older `COVERART`), for files where the platform
 * reader finds none.
 */
object OggArt {
    private const val MAX_PACKET = 16 * 1024 * 1024
    private const val KEY = "METADATA_BLOCK_PICTURE="
    private const val OLD_KEY = "COVERART="
    private const val FRONT_COVER = 3
    private const val MAX_TEXT = 4096

    /** A song's words run longer than other texts. */
    private const val MAX_WORDS = 256 * 1024

    /** The encoded picture, or null if the file is not Ogg or has none. */
    fun picture(path: String): ByteArray? = try {
        DataInputStream(File(path).inputStream().buffered()).use { input ->
            commentPacket(input)?.let { fromComments(it) }
        }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    /** The text comments by upper-case name, pictures left out. Empty if the file is not Ogg. */
    fun comments(path: String): Map<String, String> = try {
        DataInputStream(File(path).inputStream().buffered()).use { input ->
            commentPacket(input)?.let { textComments(it) }
        }.orEmpty()
    } catch (_: IOException) {
        emptyMap()
    } catch (_: RuntimeException) {
        emptyMap()
    }

    private fun textComments(packet: ByteArray): Map<String, String>? {
        val data = comments(packet) ?: return null
        val out = HashMap<String, String>()
        repeat(data.int) {
            val length = data.int
            val at = data.position()
            skip(data, length)
            val start = String(packet, at, minOf(length, 15), Charsets.ISO_8859_1).uppercase()
            val words = start.startsWith("LYRICS=") || start.startsWith("UNSYNCEDLYRICS=")
            // A picture is far longer than any text worth showing.
            if (length <= MAX_TEXT || (words && length <= MAX_WORDS)) {
                val entry = String(packet, at, length, Charsets.UTF_8)
                val split = entry.indexOf('=')
                if (split > 0) out.putIfAbsent(entry.substring(0, split).uppercase(), entry.substring(split + 1))
            }
        }
        return out
    }

    /** The packet read up to its number of comments, or null if it is not a comment packet. */
    private fun comments(packet: ByteArray): ByteBuffer? {
        val data = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        val start = String(packet, 0, minOf(packet.size, 8), Charsets.ISO_8859_1)
        when {
            start == "OpusTags" -> data.position(8)
            start.startsWith("\u0003vorbis") -> data.position(7)
            else -> return null
        }
        skip(data, data.int) // vendor name
        return data
    }

    /** The second packet of the first stream, which holds the comments. */
    private fun commentPacket(input: DataInputStream): ByteArray? {
        val header = ByteArray(27)
        val packet = ByteArrayOutputStream()
        var serial: Int? = null
        var index = 0
        while (true) {
            input.readFully(header)
            if (String(header, 0, 4, Charsets.US_ASCII) != "OggS") return null
            val pageSerial = ByteBuffer.wrap(header, 14, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val lacing = ByteArray(header[26].toInt() and 0xFF)
            input.readFully(lacing)
            if (serial == null) serial = pageSerial
            for (value in lacing) {
                val length = value.toInt() and 0xFF
                val segment = ByteArray(length)
                input.readFully(segment)
                if (pageSerial != serial) continue
                if (index == 1) {
                    if (packet.size() + length > MAX_PACKET) return null
                    packet.write(segment)
                }
                // A segment shorter than 255 bytes ends its packet.
                if (length < 255) {
                    if (index == 1) return packet.toByteArray()
                    index++
                }
            }
        }
    }

    private fun fromComments(packet: ByteArray): ByteArray? {
        val data = comments(packet) ?: return null
        var first: ByteArray? = null
        var old: ByteArray? = null
        repeat(data.int) {
            val length = data.int
            val at = data.position()
            skip(data, length)
            // The older field holds the picture file itself, with no block around it.
            if (length > OLD_KEY.length &&
                String(packet, at, OLD_KEY.length, Charsets.US_ASCII).equals(OLD_KEY, ignoreCase = true)
            ) {
                old = Base64.decode(packet, at + OLD_KEY.length, length - OLD_KEY.length, Base64.DEFAULT)
            }
            if (length > KEY.length &&
                String(packet, at, KEY.length, Charsets.US_ASCII).equals(KEY, ignoreCase = true)
            ) {
                val block = ByteBuffer.wrap(
                    Base64.decode(packet, at + KEY.length, length - KEY.length, Base64.DEFAULT),
                )
                val type = block.int
                skip(block, block.int) // MIME type
                skip(block, block.int) // description
                skip(block, 16) // width, height, depth, colours
                val size = block.int
                if (size <= 0 || size > block.remaining()) return@repeat
                val picture = ByteArray(size)
                block.get(picture)
                if (type == FRONT_COVER) return picture
                if (first == null) first = picture
            }
        }
        return first ?: old
    }

    /** Moves past [count] bytes; a count outside the data throws. */
    private fun skip(data: ByteBuffer, count: Int) {
        require(count >= 0 && count <= data.remaining())
        data.position(data.position() + count)
    }
}
