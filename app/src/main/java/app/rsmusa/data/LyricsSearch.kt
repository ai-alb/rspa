package app.rsmusa.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs

/** One set of words found online. [synced]: the lines carry their times. */
data class FoundLyrics(
    val title: String,
    val artist: String,
    val album: String,
    val seconds: Int,
    val text: String,
    val synced: Boolean,
)

/** [found] is empty if there was nothing; [problem] says why the search did not work. */
data class LyricsAnswer(val found: List<FoundLyrics> = emptyList(), val problem: String? = null)

/** Song words from lrclib.net. Uses the network: not for the main thread. */
object LyricsSearch {
    private const val TIMEOUT_MS = 10_000
    private const val MAX_BYTES = 2_000_000
    private const val TOO_MANY = 429

    /** The answers for [words], those nearest to the song's own [seconds] first. */
    fun search(words: String, seconds: Int, version: String): LyricsAnswer {
        val address = "https://lrclib.net/api/search?q=" + URLEncoder.encode(words, "UTF-8")
        return try {
            val link = URI.create(address).toURL().openConnection() as HttpURLConnection
            try {
                link.connectTimeout = TIMEOUT_MS
                link.readTimeout = TIMEOUT_MS
                link.setRequestProperty("User-Agent", "rsmusa/$version (https://github.com/ai-alb/rspa)")
                when (val code = link.responseCode) {
                    HttpURLConnection.HTTP_OK -> LyricsAnswer(read(body(link), seconds))
                    TOO_MANY -> LyricsAnswer(problem = busy(link.getHeaderField("Retry-After")))
                    else -> LyricsAnswer(problem = "The lyrics site answered with error $code")
                }
            } finally {
                link.disconnect()
            }
        } catch (e: IOException) {
            ErrorLog.add("lyrics search failed", e)
            LyricsAnswer(problem = "Cannot reach the lyrics site")
        } catch (e: JSONException) {
            ErrorLog.add("lyrics search: answer not understood", e)
            LyricsAnswer(problem = "The lyrics site sent an answer that was not understood")
        }
    }

    private fun busy(wait: String?): String =
        if (wait?.toIntOrNull() != null) "Too many searches, try again in $wait s" else "Too many searches, try again later"

    private fun body(link: HttpURLConnection): String = link.inputStream.use { input ->
        val all = ByteArrayOutputStream()
        val part = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(part)
            if (n < 0) break
            if (all.size() + n > MAX_BYTES) throw IOException("answer too big")
            all.write(part, 0, n)
        }
        all.toString("UTF-8")
    }

    private fun read(answer: String, seconds: Int): List<FoundLyrics> {
        val list = JSONArray(answer)
        val found = (0 until list.length()).mapNotNull { one(list.getJSONObject(it)) }
        return found.sortedBy { abs(it.seconds - seconds) }
    }

    /** Null for an entry without words, such as an instrumental. */
    private fun one(entry: JSONObject): FoundLyrics? {
        val timed = entry.words("syncedLyrics")
        val text = timed.ifBlank { entry.words("plainLyrics") }
        if (text.isBlank()) return null
        return FoundLyrics(
            title = entry.words("trackName"),
            artist = entry.words("artistName"),
            album = entry.words("albumName"),
            seconds = entry.optDouble("duration", 0.0).toInt(),
            text = text,
            synced = timed.isNotBlank(),
        )
    }

    // optString gives the word "null" for a JSON null.
    private fun JSONObject.words(name: String): String = if (isNull(name)) "" else optString(name)
}
