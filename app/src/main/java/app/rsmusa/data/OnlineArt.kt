package app.rsmusa.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import org.json.JSONException
import org.json.JSONObject

/** One cover found online. [full] are its large pictures, the best first. */
data class ArtFound(
    val source: String,
    val album: String,
    val artist: String,
    val year: String,
    val small: String,
    val full: List<String>,
)

/** What one site sent: covers, or why there are none to show. */
data class ArtAnswer(val found: List<ArtFound>, val problem: String? = null)

/** The sites asked for covers. None needs an account or a key. */
enum class ArtSite(val label: String) { MUSICBRAINZ("MusicBrainz"), ITUNES("iTunes"), DEEZER("Deezer"), NETEASE("NetEase") }

/** Looks for covers online. Uses the network: not for the main thread. */
object OnlineArt {
    private const val EACH = 8
    private const val TIMEOUT_MS = 10_000
    private const val MAX_PICTURE = 10 * 1024 * 1024
    private const val REDIRECTS = 5
    const val AGENT = "rsmusa ( https://github.com/ai-alb/rspa )"
    private const val NETEASE = "https://music.163.com/"

    /** A picture is only fetched from the sites asked and the hosts they keep pictures on. */
    private val hosts = listOf(
        "coverartarchive.org", "archive.org", "mzstatic.com", "apple.com",
        "dzcdn.net", "deezer.com", "126.net", "163.com",
    )

    fun search(site: ArtSite, artist: String, album: String): ArtAnswer = try {
        val found = when (site) {
            ArtSite.MUSICBRAINZ -> musicBrainz(artist, album)
            ArtSite.ITUNES -> iTunes(artist, album)
            ArtSite.DEEZER -> deezer(artist, album)
            ArtSite.NETEASE -> netEase(artist, album)
        }
        ArtAnswer(found.take(EACH))
    } catch (e: IOException) {
        ArtAnswer(emptyList(), "${site.label}: ${e.message ?: "cannot reach it"}")
    } catch (e: JSONException) {
        ArtAnswer(emptyList(), "${site.label}: answer not understood")
    }

    private fun musicBrainz(artist: String, album: String): List<ArtFound> {
        if (album.isEmpty()) return emptyList()
        fun quoted(words: String) = "\"" + words.replace('"', ' ').replace('\\', ' ') + "\""
        val query = "release:" + quoted(album) + if (artist.isEmpty()) "" else " AND artist:" + quoted(artist)
        val answer = MusicBrainz.json(
            "https://musicbrainz.org/ws/2/release/?fmt=json&limit=25&query=" + encode(query),
        )
        // Releases of one album carry the same cover: one for each release group.
        return objects(answer, "releases").mapNotNull { release ->
            val group = release.optJSONObject("release-group")?.let { text(it, "id") }.orEmpty()
            if (group.isEmpty()) return@mapNotNull null
            val base = "https://coverartarchive.org/release-group/$group"
            val names = objects(release, "artist-credit").joinToString("") { text(it, "name") + it.optString("joinphrase") }
            ArtFound(
                ArtSite.MUSICBRAINZ.label,
                text(release, "title"),
                names,
                text(release, "date").take(4),
                "$base/front-250",
                listOf("$base/front-1200", "$base/front"),
            )
        }.distinctBy { it.small }
    }

    private fun iTunes(artist: String, album: String): List<ArtFound> {
        val words = "$artist $album".trim()
        val answer = json("https://itunes.apple.com/search?entity=album&limit=$EACH&term=" + encode(words), emptyMap())
        return objects(answer, "results").mapNotNull { row ->
            val small = text(row, "artworkUrl100")
            if (small.isEmpty()) return@mapNotNull null
            fun size(side: Int) = small.replace("100x100bb", "${side}x${side}bb")
            ArtFound(
                ArtSite.ITUNES.label,
                text(row, "collectionName"),
                text(row, "artistName"),
                text(row, "releaseDate").take(4),
                size(200),
                listOf(size(1200), size(600), small),
            )
        }
    }

    private fun deezer(artist: String, album: String): List<ArtFound> {
        val answer = json("https://api.deezer.com/search/album?limit=$EACH&q=" + encode("$artist $album".trim()), emptyMap())
        // Deezer reports an error, its request limit too, inside a good answer.
        answer.optJSONObject("error")?.let { throw IOException(text(it, "message").ifEmpty { "error answer" }) }
        return objects(answer, "data").mapNotNull { row ->
            val full = listOf(text(row, "cover_xl"), text(row, "cover_big")).filter { it.isNotEmpty() }
            val small = text(row, "cover_medium").ifEmpty { full.firstOrNull().orEmpty() }
            if (small.isEmpty()) return@mapNotNull null
            val by = row.optJSONObject("artist")?.let { text(it, "name") }.orEmpty()
            ArtFound(ArtSite.DEEZER.label, text(row, "title"), by, "", small, full.ifEmpty { listOf(small) })
        }
    }

    private fun netEase(artist: String, album: String): List<ArtFound> {
        val form = "type=10&limit=$EACH&offset=0&total=true&csrf_token=&s=" + encode("$artist $album".trim())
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
        return objects(result, "albums").mapNotNull { row ->
            val picture = text(row, "picUrl").substringBefore('?').replaceFirst("http://", "https://")
            if (picture.isEmpty()) return@mapNotNull null
            val by = row.optJSONObject("artist")?.let { text(it, "name") }.orEmpty()
            ArtFound(
                ArtSite.NETEASE.label,
                text(row, "name"),
                by,
                "",
                "$picture?param=200y200",
                listOf("$picture?param=1200y1200", picture),
            )
        }
    }

    /** The bytes of the picture at [address], or null when it cannot be had. */
    fun picture(address: String): ByteArray? = try {
        fetch(address)
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    /** Redirects are followed by hand, so that each host is looked at. */
    private fun fetch(address: String): ByteArray? {
        var at = URI.create(address)
        repeat(REDIRECTS) {
            if (!allowed(at)) return null
            val link = at.toURL().openConnection() as HttpURLConnection
            try {
                link.connectTimeout = TIMEOUT_MS
                link.readTimeout = TIMEOUT_MS
                link.instanceFollowRedirects = false
                link.setRequestProperty("User-Agent", AGENT)
                val code = link.responseCode
                if (code == Web.OK) return read(link)
                val next = link.getHeaderField("Location")
                if (code !in 300..399 || next == null) return null
                at = at.resolve(next)
                // The Cover Art Archive names some of its own pictures with a plain address.
                if (at.scheme == "http") at = URI.create("https" + at.toString().substring(4))
            } finally {
                link.disconnect()
            }
        }
        return null
    }

    private fun allowed(at: URI): Boolean {
        val host = at.host?.lowercase() ?: return false
        return at.scheme == "https" && at.userInfo == null && hosts.any { host == it || host.endsWith(".$it") }
    }

    private fun read(link: HttpURLConnection): ByteArray? = link.inputStream.use { input ->
        val all = ByteArrayOutputStream()
        val part = ByteArray(64 * 1024)
        val started = System.nanoTime()
        while (all.size() <= MAX_PICTURE) {
            if (System.nanoTime() - started > Web.MAX_ANSWER_MS * 1_000_000) throw IOException("answer too slow")
            val count = input.read(part)
            if (count < 0) break
            all.write(part, 0, count)
        }
        all.toByteArray().takeIf { it.size <= MAX_PICTURE }
    }

    internal fun json(address: String, headers: Map<String, String>): JSONObject {
        val reply = Web.ask(address, headers)
        if (reply.code != Web.OK) throw IOException("error ${reply.code}")
        return JSONObject(reply.body)
    }

    internal fun objects(from: JSONObject, name: String): List<JSONObject> {
        val array = from.optJSONArray(name) ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    /** A JSON null would read as the word "null". */
    internal fun text(from: JSONObject, name: String): String =
        if (from.isNull(name)) "" else from.optString(name).trim()

    internal fun encode(words: String): String = URLEncoder.encode(words, "UTF-8")
}
