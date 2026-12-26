package app.rsmusa.data

import java.io.IOException
import java.util.Calendar
import java.util.TimeZone
import org.json.JSONException
import org.json.JSONObject

/** One song found online. An empty text means the site does not tell. */
data class TagFound(
    val title: String,
    val artist: String,
    val album: String,
    val year: String,
    val track: String,
)

/** What a site sent: songs, or why there are none to show. */
data class TagAnswer(val found: List<TagFound>, val problem: String? = null)

/** Looks for a song's tags online, at one site at a time. Uses the network: not for the main thread. */
object OnlineTags {
    private const val SONGS = 12
    private const val RELEASES = 3
    private const val NETEASE = "https://music.163.com/"

    fun search(site: ArtSite, artist: String, title: String): TagAnswer = try {
        val found = when (site) {
            ArtSite.MUSICBRAINZ -> musicBrainz(artist, title)
            ArtSite.ITUNES -> iTunes(artist, title)
            ArtSite.DEEZER -> deezer(artist, title)
            ArtSite.NETEASE -> netEase(artist, title)
        }
        TagAnswer(found.filter { it.title.isNotEmpty() }.distinct().take(SONGS))
    } catch (e: IOException) {
        TagAnswer(emptyList(), "${site.label}: ${e.message ?: "cannot reach it"}")
    } catch (e: JSONException) {
        TagAnswer(emptyList(), "${site.label}: answer not understood")
    }

    private fun musicBrainz(artist: String, title: String): List<TagFound> {
        fun quoted(words: String) = "\"" + words.replace('"', ' ').replace('\\', ' ') + "\""
        val query = listOfNotNull(
            title.takeIf { it.isNotEmpty() }?.let { "recording:" + quoted(it) },
            artist.takeIf { it.isNotEmpty() }?.let { "artist:" + quoted(it) },
        ).joinToString(" AND ")
        val answer = OnlineArt.json(
            "https://musicbrainz.org/ws/2/recording/?fmt=json&limit=15&query=" + OnlineArt.encode(query),
            mapOf("User-Agent" to OnlineArt.AGENT),
        )
        return OnlineArt.objects(answer, "recordings").flatMap { recording ->
            val name = OnlineArt.text(recording, "title")
            val by = OnlineArt.objects(recording, "artist-credit")
                .joinToString("") { OnlineArt.text(it, "name") + it.optString("joinphrase") }
            val releases = OnlineArt.objects(recording, "releases").take(RELEASES)
            if (releases.isEmpty()) {
                listOf(TagFound(name, by, "", "", ""))
            } else {
                releases.map { release ->
                    val track = OnlineArt.objects(release, "media").firstOrNull()
                        ?.let { OnlineArt.objects(it, "track").firstOrNull() }
                        ?.let { OnlineArt.text(it, "number") }
                        .orEmpty()
                    TagFound(
                        name,
                        by,
                        OnlineArt.text(release, "title"),
                        year(OnlineArt.text(release, "date")),
                        track.takeIf { it.toIntOrNull() != null }.orEmpty(),
                    )
                }
            }
        }
    }

    private fun iTunes(artist: String, title: String): List<TagFound> {
        val answer = OnlineArt.json(
            "https://itunes.apple.com/search?media=music&entity=song&limit=$SONGS&term=" +
                OnlineArt.encode("$artist $title".trim()),
            emptyMap(),
        )
        return OnlineArt.objects(answer, "results").map { row ->
            TagFound(
                OnlineArt.text(row, "trackName"),
                OnlineArt.text(row, "artistName"),
                OnlineArt.text(row, "collectionName"),
                year(OnlineArt.text(row, "releaseDate")),
                number(row, "trackNumber"),
            )
        }
    }

    private fun deezer(artist: String, title: String): List<TagFound> {
        val answer = OnlineArt.json(
            "https://api.deezer.com/search?limit=$SONGS&q=" + OnlineArt.encode("$artist $title".trim()),
            emptyMap(),
        )
        // Deezer reports an error inside a good answer.
        answer.optJSONObject("error")?.let { throw IOException(OnlineArt.text(it, "message").ifEmpty { "error answer" }) }
        return OnlineArt.objects(answer, "data").map { row ->
            TagFound(
                OnlineArt.text(row, "title"),
                row.optJSONObject("artist")?.let { OnlineArt.text(it, "name") }.orEmpty(),
                row.optJSONObject("album")?.let { OnlineArt.text(it, "title") }.orEmpty(),
                "",
                "",
            )
        }
    }

    private fun netEase(artist: String, title: String): List<TagFound> {
        val form = "type=1&limit=$SONGS&offset=0&total=true&csrf_token=&s=" + OnlineArt.encode("$artist $title".trim())
        val reply = Web.ask(
            NETEASE + "api/cloudsearch/pc",
            mapOf(
                "Referer" to NETEASE,
                "Cookie" to "appver=2.0.2; os=pc",
                "Content-Type" to "application/x-www-form-urlencoded",
            ),
            form,
        )
        if (reply.code != Web.OK) throw IOException("error ${reply.code}")
        val answer = JSONObject(reply.body)
        val code = answer.optInt("code", Web.OK)
        if (code != Web.OK) throw IOException("error $code")
        val result = answer.optJSONObject("result") ?: return emptyList()
        return OnlineArt.objects(result, "songs").map { song ->
            val by = OnlineArt.objects(song, "ar")
                .map { OnlineArt.text(it, "name") }
                .filter { it.isNotEmpty() }
                .joinToString("; ")
            val album = song.optJSONObject("al")
            val published = song.optLong("publishTime").takeIf { it > 0 } ?: album?.optLong("publishTime") ?: 0L
            TagFound(
                OnlineArt.text(song, "name"),
                by,
                album?.let { OnlineArt.text(it, "name") }.orEmpty(),
                chinaYear(published),
                number(song, "no"),
            )
        }
    }

    private fun year(date: String): String = date.take(4).takeIf { it.length == 4 && it.toIntOrNull() != null }.orEmpty()

    private fun number(from: JSONObject, name: String): String = from.optInt(name).takeIf { it > 0 }?.toString().orEmpty()

    /** NetEase puts its release dates in China time. Empty for no date. */
    private fun chinaYear(ms: Long): String {
        if (ms <= 0) return ""
        val day = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"))
        day.timeInMillis = ms
        return day.get(Calendar.YEAR).toString()
    }
}
