package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.rsmusa.data.Song

/**
 * Where pictures and words can be looked for on the web: each engine's name, its web search and
 * its picture search, and what it calls the words asked for.
 */
enum class SearchEngine(val words: String, val web: String, val pictures: String, val query: String, val pictureQuery: String = query) {
    GOOGLE("Google", "https://www.google.com/search", "https://www.google.com/search?tbm=isch", "q"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/", "https://duckduckgo.com/?iax=images&ia=images", "q"),
    BING("Bing", "https://www.bing.com/search", "https://www.bing.com/images/search", "q"),
    YANDEX("Yandex", "https://yandex.com/search/", "https://yandex.com/images/search", "text"),
    BAIDU("Baidu", "https://www.baidu.com/s", "https://image.baidu.com/search/index?tn=baiduimage", "wd", "word"),
    KAGI("Kagi", "https://kagi.com/search", "https://kagi.com/images", "q"),
}

/** The engine and the words used to search in the browser, as chosen. Saved. */
object SearchElsewhere {
    // The name the engine was remembered under before it had a settings row.
    private const val ENGINE = "art_search_engine"
    private const val ART_QUERY = "art_query"
    private const val LYRICS_QUERY = "lyrics_query"
    const val DEFAULT_ART = "album art <al> <t>"
    const val DEFAULT_LYRICS = "lyrics <t> <al>"

    private lateinit var prefs: SharedPreferences

    /** Null: ask every time. */
    var engine by mutableStateOf<SearchEngine?>(SearchEngine.GOOGLE)
        private set
    var artQuery by mutableStateOf(DEFAULT_ART)
        private set
    var lyricsQuery by mutableStateOf(DEFAULT_LYRICS)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
        // Nothing saved: never chosen. An empty name: ask every time.
        val name = prefs.getString(ENGINE, null) ?: SearchEngine.GOOGLE.name
        engine = SearchEngine.entries.firstOrNull { it.name == name }
        artQuery = prefs.getString(ART_QUERY, null) ?: DEFAULT_ART
        lyricsQuery = prefs.getString(LYRICS_QUERY, null) ?: DEFAULT_LYRICS
    }

    fun useEngine(chosen: SearchEngine?) {
        engine = chosen
        prefs.edit().putString(ENGINE, chosen?.name.orEmpty()).apply()
    }

    fun useArtQuery(query: String) {
        artQuery = query
        prefs.edit().putString(ART_QUERY, query).apply()
    }

    fun useLyricsQuery(query: String) {
        lyricsQuery = query
        prefs.edit().putString(LYRICS_QUERY, query).apply()
    }

    fun searchArt(context: Context, engine: SearchEngine, song: Song) =
        open(context, engine.pictures, engine.pictureQuery, fill(artQuery, song))

    fun searchLyrics(context: Context, engine: SearchEngine, song: Song) =
        open(context, engine.web, engine.query, fill(lyricsQuery, song))

    /** [query] with the song's title, album and artist put in for `<t>`, `<al>` and `<ar>`. */
    private fun fill(query: String, song: Song): String =
        Regex("<(t|al|ar)>").replace(query) {
            when (it.groupValues[1]) {
                "t" -> song.title
                "al" -> song.album
                else -> song.artist
            }
        }.split(' ').filter { it.isNotBlank() }.joinToString(" ")

    private fun open(context: Context, address: String, name: String, words: String) {
        val web = Uri.parse(address).buildUpon().appendQueryParameter(name, words).build()
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, web))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Asks which engine to use this time. The second value of [onChosen] says whether to keep it. */
@Composable
fun EngineBox(heading: String, onChosen: (SearchEngine, Boolean) -> Unit, onClose: () -> Unit) {
    var keep by remember { mutableStateOf(true) }
    Popup(onClose) {
        // Scrolls where the screen is too low for the whole list.
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Label(
                heading,
                Modifier.padding(start = shot(63f), top = shot(65f), bottom = shot(50f)),
                size = shotText(52f),
                medium = true,
            )
            for (engine in SearchEngine.entries) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(126f))
                        .clickable { onChosen(engine, keep) }
                        .padding(start = shot(63f)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Label(engine.words, size = shotText(44f))
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(shot(126f))
                    .clickable { keep = !keep }
                    .padding(start = shot(63f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckMark(keep)
                Label("Remember my choice", Modifier.padding(start = shot(18f)), size = shotText(38f))
            }
            Row(Modifier.padding(start = shot(13f), top = shot(20f), bottom = shot(20f))) {
                BoxButton("CANCEL", onClose)
            }
        }
    }
}
