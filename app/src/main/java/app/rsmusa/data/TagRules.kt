package app.rsmusa.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The settings of the `Song library and tags` page. */
object TagRules {
    private const val AUTO_SCAN = "auto_scan"
    private const val EMBEDDED_FIRST = "embedded_lyrics_first"

    private const val FOLDER_PICTURES = "folder_pictures"
    private const val ALBUM_MERGE = "album_merge"
    private const val HIDE_NOW = "hide_extra_now"
    private const val HIDE_ALL = "hide_extra_all"
    private const val ARTIST_FILLS = "artist_as_album_artist"

    /** When a picture file in the folder stands in for a missing cover: the place of the choice in its box. */
    const val NEVER = 0
    const val ONE_ALBUM = 1
    const val ALWAYS = 2

    /** What two albums must share besides the name to count as one: bits of [albumMerge]. */
    const val SAME_ALBUM_ARTIST = 1
    const val SAME_COMPOSER = 2
    const val SAME_YEAR = 4

    private lateinit var prefs: SharedPreferences

    /** Look for changed files whenever the app is opened. */
    var autoScan by mutableStateOf(true)
        private set

    /** Which words win where a song has both: those in its tag, or its `.lrc` file. */
    var embeddedFirst by mutableStateOf(false)
        private set

    var folderPictures by mutableIntStateOf(ALWAYS)
        private set

    var albumMerge by mutableIntStateOf(0)
        private set

    /** Hide web addresses and the like from the tags of the song playing, or of every song. */
    var hideNow by mutableStateOf(false)
        private set

    var hideAll by mutableStateOf(false)
        private set

    /** A song with no album-artist tag counts under its artist. */
    var artistFills by mutableStateOf(false)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
        autoScan = prefs.getBoolean(AUTO_SCAN, true)
        embeddedFirst = prefs.getBoolean(EMBEDDED_FIRST, false)
        folderPictures = prefs.getInt(FOLDER_PICTURES, ALWAYS)
        albumMerge = prefs.getInt(ALBUM_MERGE, 0)
        hideNow = prefs.getBoolean(HIDE_NOW, false)
        hideAll = prefs.getBoolean(HIDE_ALL, false)
        artistFills = prefs.getBoolean(ARTIST_FILLS, false)
    }

    fun useArtistFills(on: Boolean) {
        artistFills = on
        prefs.edit().putBoolean(ARTIST_FILLS, on).apply()
        // A new library object, so that lists made from the old one are made again.
        Library.resort()
    }

    fun useHideNow(on: Boolean) {
        hideNow = on
        prefs.edit().putBoolean(HIDE_NOW, on).apply()
    }

    fun useHideAll(on: Boolean) {
        hideAll = on
        prefs.edit().putBoolean(HIDE_ALL, on).apply()
        Library.resort()
    }

    fun useAlbumMerge(bits: Int) {
        albumMerge = bits
        prefs.edit().putInt(ALBUM_MERGE, bits).apply()
    }

    fun useFolderPictures(choice: Int) {
        folderPictures = choice
        prefs.edit().putInt(FOLDER_PICTURES, choice).apply()
    }

    fun useAutoScan(on: Boolean) {
        autoScan = on
        prefs.edit().putBoolean(AUTO_SCAN, on).apply()
    }

    fun useEmbeddedFirst(on: Boolean) {
        embeddedFirst = on
        prefs.edit().putBoolean(EMBEDDED_FIRST, on).apply()
    }
}
