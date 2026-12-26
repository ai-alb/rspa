package app.rsmusa.data

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

/** One set of words found online. [synced]: the lines carry their times. [source]: the site's name. */
data class FoundLyrics(
    val title: String,
    val artist: String,
    val album: String,
    val seconds: Int,
    val text: String,
    val synced: Boolean,
    val source: String,
)

/** [found] is empty if there was nothing; [problem] says which search did not work, and why. */
data class LyricsAnswer(val found: List<FoundLyrics> = emptyList(), val problem: String? = null)

/** Song words from lrclib.net and NetEase. */
object LyricsSearch {
    private const val MOST = 30

    /**
     * Asks both sites at once for [words]; the answers that fit [want] best come first.
     * One site failing leaves the other's answers.
     */
    suspend fun search(words: String, want: LyricsWant, version: String): LyricsAnswer = coroutineScope {
        val first = async(Dispatchers.IO) { lrclib(words, version) }
        val second = async(Dispatchers.IO) { NetEase.search(words) }
        val answers = listOf(first.await(), second.await())
        // The sort is stable: of two that fit alike, LRCLIB's stays first.
        val found = answers.flatMap { it.found }.sortedByDescending { want.score(it) }.take(MOST)
        val problem = answers.mapNotNull { it.problem }.joinToString(". ").ifEmpty { null }
        LyricsAnswer(found, problem)
    }

    private fun lrclib(words: String, version: String): LyricsAnswer {
        val address = "https://lrclib.net/api/search?q=" + URLEncoder.encode(words, "UTF-8")
        return try {
            val reply = Web.ask(address, mapOf("User-Agent" to "rsmusa/$version (https://github.com/ai-alb/rspa)"))
            when (reply.code) {
                Web.OK -> LyricsAnswer(read(reply.body))
                Web.TOO_MANY -> LyricsAnswer(problem = busy(reply.retryAfter))
                else -> LyricsAnswer(problem = "LRCLIB answered with error ${reply.code}")
            }
        } catch (e: IOException) {
            LyricsAnswer(problem = "Cannot reach LRCLIB")
        } catch (e: JSONException) {
            LyricsAnswer(problem = "LRCLIB sent an answer that was not understood")
        }
    }

    private fun busy(wait: String?): String =
        if (wait?.toIntOrNull() != null) {
            "Too many LRCLIB searches, try again in $wait s"
        } else {
            "Too many LRCLIB searches, try again later"
        }

    private fun read(answer: String): List<FoundLyrics> {
        val list = JSONArray(answer)
        return (0 until list.length()).mapNotNull { one(list.getJSONObject(it)) }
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
            source = "LRCLIB",
        )
    }

    // optString gives the word "null" for a JSON null.
    private fun JSONObject.words(name: String): String = if (isNull(name)) "" else optString(name)
}
