package app.rsmusa.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the gear of a tab changes. Saved. */
object TabSettings {
    private const val QUEUE_ART = "queue_art"
    private const val QUEUE_SWIPE = "queue_swipe"
    private const val QUEUE_SEARCH = "queue_search"
    private const val QUEUE_CONFIRM = "queue_confirm"
    private const val QUEUE_OTHERS = "queue_others"
    private const val FOLDER_SEARCH = "folder_search"
    private const val FOLDER_TREE = "folder_tree"
    private const val MAIN_FOLDER = "main_folder"
    private const val FOLDER_INFO = "folder_info"
    private const val ALBUM_INFO = "album_info"
    private const val ALBUM_SEARCH = "album_search"
    private const val ALBUM_SPLIT = "album_split"
    private const val ALBUM_COLUMNS = "album_columns"
    private const val ALBUM_VIEW = "album_view"

    /** The ways to show the albums, by their place in the settings box. */
    const val VIEW_LIST_WITH_ART = 1
    const val VIEW_GRID = 2

    private const val ARTIST_SEARCH = "artist_search"
    private const val ARTIST_SPLIT = "artist_split"
    private const val ARTIST_KIND = "artist_kind"
    private const val ARTIST_INFO = "artist_info"
    private const val GENRE_INFO = "genre_info"
    private const val ARTIST_ALBUM_SORT = "artist_album_sort"
    private const val GENRE_SEARCH = "genre_search"
    private const val GENRE_SPLIT = "genre_split"
    private const val PLAYLIST_SEARCH = "playlist_search"

    private lateinit var prefs: SharedPreferences

    var folderSearch by mutableStateOf(true)
        private set
    var albumSearch by mutableStateOf(true)
        private set

    /** Folders within folders, instead of all folders in one list. */
    var folderTree by mutableStateOf(false)
        private set

    /** The folder the hierarchical view starts at, or "" for the storage itself. */
    var mainFolder by mutableStateOf("")
        private set

    /** What a row of the folder list adds under the path: the place of the choice in its box. */
    var folderInfo by mutableIntStateOf(0)
        private set

    /** What an album card adds under the name: the place of the choice in its box. */
    var albumInfo by mutableIntStateOf(0)
        private set

    /** Saved for the page of one album, which is not built yet. */
    var albumSplit by mutableStateOf(true)
        private set
    var albumColumns by mutableIntStateOf(3)
        private set

    var albumView by mutableIntStateOf(VIEW_GRID)
        private set

    var artistSearch by mutableStateOf(true)
        private set
    var genreSearch by mutableStateOf(true)
        private set

    /** The search line of All songs, the other lists of the Playlists tab and the user's playlists. */
    var playlistSearch by mutableStateOf(true)
        private set

    /** Saved for the pages of one artist and one genre, which are not built yet. */
    var artistSplit by mutableStateOf(true)
        private set
    var genreSplit by mutableStateOf(true)
        private set

    /** What a row of the artist or genre list adds under the name: the place of the choice in its box. */
    var artistInfo by mutableIntStateOf(0)
        private set
    var genreInfo by mutableIntStateOf(0)
        private set

    /** The order of an artist's album cards: the place of the choice in its box. */
    var artistAlbumSort by mutableIntStateOf(0)
        private set

    /** The chosen button of the Artists tab. */
    var artistKind by mutableIntStateOf(0)
        private set

    /** The Queues page's switches. */
    var queueArt by mutableStateOf(true)
        private set
    var queueSwipe by mutableStateOf(true)
        private set
    var queueSearch by mutableStateOf(true)
        private set
    var queueConfirm by mutableStateOf(true)
        private set
    var queueRemoveOthers by mutableStateOf(true)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
        queueArt = prefs.getBoolean(QUEUE_ART, true)
        queueSwipe = prefs.getBoolean(QUEUE_SWIPE, true)
        queueSearch = prefs.getBoolean(QUEUE_SEARCH, true)
        queueConfirm = prefs.getBoolean(QUEUE_CONFIRM, true)
        queueRemoveOthers = prefs.getBoolean(QUEUE_OTHERS, true)
        folderSearch = prefs.getBoolean(FOLDER_SEARCH, true)
        albumSearch = prefs.getBoolean(ALBUM_SEARCH, true)
        folderTree = prefs.getBoolean(FOLDER_TREE, false)
        mainFolder = prefs.getString(MAIN_FOLDER, "").orEmpty()
        folderInfo = prefs.getInt(FOLDER_INFO, 0)
        albumInfo = prefs.getInt(ALBUM_INFO, 0)
        albumSplit = prefs.getBoolean(ALBUM_SPLIT, true)
        albumColumns = prefs.getInt(ALBUM_COLUMNS, 3)
        albumView = prefs.getInt(ALBUM_VIEW, VIEW_GRID)
        artistSearch = prefs.getBoolean(ARTIST_SEARCH, true)
        artistSplit = prefs.getBoolean(ARTIST_SPLIT, true)
        artistKind = prefs.getInt(ARTIST_KIND, 0)
        genreSearch = prefs.getBoolean(GENRE_SEARCH, true)
        playlistSearch = prefs.getBoolean(PLAYLIST_SEARCH, true)
        genreSplit = prefs.getBoolean(GENRE_SPLIT, true)
        artistInfo = prefs.getInt(ARTIST_INFO, 0)
        genreInfo = prefs.getInt(GENRE_INFO, 0)
        artistAlbumSort = prefs.getInt(ARTIST_ALBUM_SORT, 0)
    }

    fun showQueueArt(on: Boolean) {
        queueArt = on
        prefs.edit().putBoolean(QUEUE_ART, on).apply()
    }

    fun useQueueSwipe(on: Boolean) {
        queueSwipe = on
        prefs.edit().putBoolean(QUEUE_SWIPE, on).apply()
    }

    fun showQueueSearch(on: Boolean) {
        queueSearch = on
        prefs.edit().putBoolean(QUEUE_SEARCH, on).apply()
    }

    fun useQueueConfirm(on: Boolean) {
        queueConfirm = on
        prefs.edit().putBoolean(QUEUE_CONFIRM, on).apply()
    }

    fun showQueueRemoveOthers(on: Boolean) {
        queueRemoveOthers = on
        prefs.edit().putBoolean(QUEUE_OTHERS, on).apply()
    }

    fun showFolderSearch(on: Boolean) {
        folderSearch = on
        prefs.edit().putBoolean(FOLDER_SEARCH, on).apply()
    }

    fun useFolderTree(on: Boolean) {
        folderTree = on
        prefs.edit().putBoolean(FOLDER_TREE, on).apply()
    }

    fun useMainFolder(path: String) {
        mainFolder = path
        prefs.edit().putString(MAIN_FOLDER, path).apply()
    }

    fun useFolderInfo(choice: Int) {
        folderInfo = choice
        prefs.edit().putInt(FOLDER_INFO, choice).apply()
    }

    fun useAlbumInfo(choice: Int) {
        albumInfo = choice
        prefs.edit().putInt(ALBUM_INFO, choice).apply()
    }

    fun showAlbumSearch(on: Boolean) {
        albumSearch = on
        prefs.edit().putBoolean(ALBUM_SEARCH, on).apply()
    }

    fun splitAlbums(on: Boolean) {
        albumSplit = on
        prefs.edit().putBoolean(ALBUM_SPLIT, on).apply()
    }

    fun showArtistSearch(on: Boolean) {
        artistSearch = on
        prefs.edit().putBoolean(ARTIST_SEARCH, on).apply()
    }

    fun splitArtists(on: Boolean) {
        artistSplit = on
        prefs.edit().putBoolean(ARTIST_SPLIT, on).apply()
    }

    fun useArtistKind(kind: Int) {
        artistKind = kind
        prefs.edit().putInt(ARTIST_KIND, kind).apply()
    }

    fun showPlaylistSearch(on: Boolean) {
        playlistSearch = on
        prefs.edit().putBoolean(PLAYLIST_SEARCH, on).apply()
    }

    fun showGenreSearch(on: Boolean) {
        genreSearch = on
        prefs.edit().putBoolean(GENRE_SEARCH, on).apply()
    }

    fun splitGenres(on: Boolean) {
        genreSplit = on
        prefs.edit().putBoolean(GENRE_SPLIT, on).apply()
    }

    fun useArtistInfo(choice: Int) {
        artistInfo = choice
        prefs.edit().putInt(ARTIST_INFO, choice).apply()
    }

    fun useArtistAlbumSort(choice: Int) {
        artistAlbumSort = choice
        prefs.edit().putInt(ARTIST_ALBUM_SORT, choice).apply()
    }

    fun useGenreInfo(choice: Int) {
        genreInfo = choice
        prefs.edit().putInt(GENRE_INFO, choice).apply()
    }

    fun useAlbumView(view: Int) {
        albumView = view
        prefs.edit().putInt(ALBUM_VIEW, view).apply()
    }

    fun useAlbumColumns(count: Int) {
        albumColumns = count
        prefs.edit().putInt(ALBUM_COLUMNS, count).apply()
    }
}
