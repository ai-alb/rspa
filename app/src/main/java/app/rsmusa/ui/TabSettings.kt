package app.rsmusa.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the gear of a tab changes. Saved. */
object TabSettings {
    private const val FOLDER_SEARCH = "folder_search"
    private const val ALBUM_SEARCH = "album_search"
    private const val ALBUM_SPLIT = "album_split"
    private const val ALBUM_COLUMNS = "album_columns"

    private lateinit var prefs: SharedPreferences

    var folderSearch by mutableStateOf(true)
        private set
    var albumSearch by mutableStateOf(true)
        private set

    /** Saved for the page of one album, which is not built yet. */
    var albumSplit by mutableStateOf(true)
        private set
    var albumColumns by mutableIntStateOf(3)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
        folderSearch = prefs.getBoolean(FOLDER_SEARCH, true)
        albumSearch = prefs.getBoolean(ALBUM_SEARCH, true)
        albumSplit = prefs.getBoolean(ALBUM_SPLIT, true)
        albumColumns = prefs.getInt(ALBUM_COLUMNS, 3)
    }

    fun showFolderSearch(on: Boolean) {
        folderSearch = on
        prefs.edit().putBoolean(FOLDER_SEARCH, on).apply()
    }

    fun showAlbumSearch(on: Boolean) {
        albumSearch = on
        prefs.edit().putBoolean(ALBUM_SEARCH, on).apply()
    }

    fun splitAlbums(on: Boolean) {
        albumSplit = on
        prefs.edit().putBoolean(ALBUM_SPLIT, on).apply()
    }

    fun useAlbumColumns(count: Int) {
        albumColumns = count
        prefs.edit().putInt(ALBUM_COLUMNS, count).apply()
    }
}
