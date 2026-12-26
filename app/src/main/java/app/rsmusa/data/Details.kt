package app.rsmusa.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * What a file says about itself beyond the library's columns. Read when it is looked at, not
 * saved. An empty text or a zero means the file does not say.
 */
data class Details(
    val year: String = "",
    val lyricist: String = "",
    val track: String = "",
    val disc: String = "",
    val comment: String = "",
    val bitrate: Int = 0,
    val sampleRate: Int = 0,
    val bits: Int = 0,
    val channels: Int = 0,
    val encoding: String = "",
    /** When Android first saw the file, in seconds. */
    val added: Long = 0,
    val lrc: LrcFile? = null,
    /** The words kept in the file's own tag, if any. */
    val embedded: String? = null,
) {
    companion object {
        private val fourDigits = Regex("""(?<!\d)[12]\d{3}(?!\d)""")

        suspend fun read(context: Context, song: Song): Details = withContext(Dispatchers.IO) {
            var out = tags(song.path)
            out = stream(song.path, out)
            out.copy(added = added(context, song), lrc = Lyrics.raw(song.path), embedded = Lyrics.embedded(song.path))
        }

        /** The year alone, for the player. */
        suspend fun year(song: Song): String = withContext(Dispatchers.IO) { tags(song.path).year }

        private fun tags(path: String): Details {
            val extension = path.substringAfterLast('.').lowercase()
            val ogg = if (extension in setOf("opus", "ogg", "oga")) OggArt.comments(path) else emptyMap()
            val id3 = if (extension == "mp3") Id3Art.text(path) else null
            val comment = if (extension == "mp3") id3?.comment else ogg["COMMENT"] ?: ogg["DESCRIPTION"]
            val r = MediaMetadataRetriever()
            return try {
                r.setDataSource(path)
                fun tag(key: Int) = r.extractMetadata(key)?.trim().orEmpty()
                val date = listOf(
                    tag(MediaMetadataRetriever.METADATA_KEY_YEAR),
                    ogg["DATE"].orEmpty(),
                    ogg["YEAR"].orEmpty(),
                    id3?.date.orEmpty(),
                    // Without a tag, MP4 files give the day they were made here.
                    if (extension == "m4a") "" else tag(MediaMetadataRetriever.METADATA_KEY_DATE),
                ).firstNotNullOfOrNull { fourDigits.find(it)?.value }
                Details(
                    year = date.orEmpty(),
                    lyricist = tag(MediaMetadataRetriever.METADATA_KEY_WRITER).ifEmpty { ogg["LYRICIST"].orEmpty() },
                    track = tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER),
                    disc = tag(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER),
                    comment = comment?.trim().orEmpty(),
                    bitrate = tag(MediaMetadataRetriever.METADATA_KEY_BITRATE).toIntOrNull() ?: 0,
                    bits = tag(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE).toIntOrNull() ?: 0,
                )
            } catch (e: RuntimeException) {
                ErrorLog.add("details not read: $path", e)
                Details(
                    year = fourDigits.find(id3?.date ?: ogg["DATE"].orEmpty())?.value.orEmpty(),
                    comment = comment?.trim().orEmpty(),
                )
            } finally {
                r.release()
            }
        }

        private fun stream(path: String, found: Details): Details {
            val extractor = MediaExtractor()
            return try {
                extractor.setDataSource(path)
                val format = (0 until extractor.trackCount)
                    .map { extractor.getTrackFormat(it) }
                    .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                    ?: return found
                fun number(key: String) = if (format.containsKey(key)) format.getInteger(key) else 0
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                val rate = number(MediaFormat.KEY_SAMPLE_RATE)
                val lossy = mime in setOf("audio/mpeg", "audio/opus", "audio/vorbis", "audio/mp4a-latm")
                found.copy(
                    sampleRate = rate,
                    channels = number(MediaFormat.KEY_CHANNEL_COUNT),
                    // Lossy files have no sample size of their own; they decode to 16 bits.
                    bits = if (found.bits == 0 && lossy) 16 else found.bits,
                    encoding = encoding(mime, rate),
                )
            } catch (e: IOException) {
                ErrorLog.add("format not read: $path", e)
                found
            } catch (e: RuntimeException) {
                ErrorLog.add("format not read: $path", e)
                found
            } finally {
                extractor.release()
            }
        }

        private fun encoding(mime: String, rate: Int): String = when (mime) {
            // The sample rate tells the MPEG version apart.
            "audio/mpeg" -> when {
                rate >= 32000 -> "MPEG-1 Layer 3"
                rate >= 16000 -> "MPEG-2 Layer 3"
                else -> "MPEG-2.5 Layer 3"
            }
            "audio/mp4a-latm" -> "AAC"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/flac" -> "FLAC"
            "audio/alac" -> "ALAC"
            "audio/raw" -> "PCM"
            else -> mime.removePrefix("audio/")
        }

        private fun added(context: Context, song: Song): Long = try {
            context.contentResolver.query(
                song.uri,
                arrayOf(MediaStore.Audio.Media.DATE_ADDED),
                null,
                null,
                null,
            )?.use { if (it.moveToFirst()) it.getLong(0) else 0L } ?: 0L
        } catch (e: RuntimeException) {
            ErrorLog.add("date added not read: ${song.path}", e)
            0L
        }
    }
}
