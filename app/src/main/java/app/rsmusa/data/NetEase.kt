package app.rsmusa.data

import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONException
import org.json.JSONObject

/** Song words from NetEase's open web addresses, which need no account and no key. */
object NetEase {
    private const val SITE = "https://music.163.com/"
    private const val SONGS = 6
    private const val TIME_MS = 15_000L
    private const val FINE = 200
    private val searches = listOf("api/cloudsearch/pc", "api/search/get/web")
    private val lyrics = listOf("api/song/lyric?lv=-1&kv=-1&tv=-1&id=", "api/song/lyric?lv=1&kv=1&tv=-1&id=")
    private val headers = mapOf("Referer" to SITE, "Cookie" to "appver=2.0.2; os=pc")
    private val timed = Regex("""\[\d+:\d+(?:\.\d+|:\d{2})?\]""")

    /** A song the search named, its words not fetched yet. */
    private data class Entry(val id: Long, val title: String, val artist: String, val album: String, val seconds: Int)

    private data class Entries(val list: List<Entry>, val problem: String? = null)

    /** NetEase said no: [code] is the request's, or the one inside its answer. */
    private class Refused(val code: Int) : IOException("error $code")

    /** A search posted to [path]. Throws when the site refuses or cannot be reached. */
    fun post(path: String, form: String): JSONObject {
        val sent = headers + ("Content-Type" to "application/x-www-form-urlencoded")
        val reply = Web.ask(SITE + path, sent, form)
        if (reply.code != Web.OK) throw Refused(reply.code)
        val answer = JSONObject(reply.body)
        val code = answer.optInt("code", FINE)
        if (code != FINE) throw Refused(code)
        return answer
    }

    suspend fun search(words: String): LyricsAnswer = coroutineScope {
        val end = System.currentTimeMillis() + TIME_MS
        val entries = find(words, end)
        val found = entries.list.map { entry -> async(Dispatchers.IO) { fetch(entry, end) } }.awaitAll().filterNotNull()
        val problem = entries.problem
            ?: "NetEase did not send the words".takeIf { found.isEmpty() && entries.list.isNotEmpty() }
        LyricsAnswer(found, problem)
    }

    /** The first of the two search addresses that names a song wins. */
    private fun find(words: String, end: Long): Entries {
        val form = "s=" + URLEncoder.encode(words, "UTF-8") + "&type=1&limit=$SONGS&offset=0&total=true&csrf_token="
        var problem: String? = null
        for (path in searches) {
            if (System.currentTimeMillis() >= end) break
            try {
                val answer = post(path, form)
                val list = read(answer)
                if (list.isNotEmpty()) return Entries(list)
                problem = null
            } catch (e: Refused) {
                problem = "NetEase answered with error ${e.code}"
            } catch (e: IOException) {
                problem = "Cannot reach NetEase"
            } catch (e: JSONException) {
                problem = "NetEase sent an answer that was not understood"
            }
        }
        return Entries(emptyList(), problem)
    }

    // The two addresses name the same things differently.
    private fun read(answer: JSONObject): List<Entry> {
        val songs = answer.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).mapNotNull { at ->
            val song = songs.optJSONObject(at) ?: return@mapNotNull null
            val id = song.optLong("id")
            if (id <= 0) return@mapNotNull null
            val artists = song.optJSONArray("artists") ?: song.optJSONArray("ar")
            val album = song.optJSONObject("album") ?: song.optJSONObject("al")
            Entry(
                id = id,
                title = song.words("name"),
                artist = (0 until (artists?.length() ?: 0))
                    .mapNotNull { artists?.optJSONObject(it)?.words("name") }
                    .filter { it.isNotEmpty() }
                    .joinToString(", "),
                album = album?.words("name").orEmpty(),
                seconds = (song.optLong("duration", song.optLong("dt")) / 1000).toInt(),
            )
        }
    }

    /** Null when the site has no words for the song or does not give them. */
    private fun fetch(entry: Entry, end: Long): FoundLyrics? {
        for (path in lyrics) {
            if (System.currentTimeMillis() >= end) return null
            val text = try {
                val reply = Web.ask(SITE + path + entry.id, headers)
                if (reply.code != Web.OK) "" else clean(JSONObject(reply.body).optJSONObject("lrc")?.words("lyric").orEmpty())
            } catch (e: IOException) {
                ""
            } catch (e: JSONException) {
                ""
            }
            if (text.isNotEmpty()) {
                return FoundLyrics(
                    title = entry.title,
                    artist = entry.artist,
                    album = entry.album,
                    seconds = entry.seconds,
                    text = text,
                    synced = timed.containsMatchIn(text),
                    source = "NetEase",
                )
            }
        }
        return null
    }

    // Some texts start with lines of credits written as JSON; they are not words of the song.
    private fun clean(text: String): String =
        text.lineSequence().filterNot { it.startsWith("{") }.joinToString("\n").trim()

    private fun JSONObject.words(name: String): String = if (isNull(name)) "" else optString(name)
}
