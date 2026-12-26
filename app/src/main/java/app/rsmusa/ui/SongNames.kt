package app.rsmusa.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.rsmusa.data.Song

/** Whether songs are named by their file or by their title tag. Saved. */
object SongNames {
    private const val PREFS = "ui"
    private const val KEY = "file_names"

    var files by mutableStateOf(false)
        private set

    fun init(context: Context) {
        files = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    fun show(context: Context, fileNames: Boolean) {
        files = fileNames
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, fileNames).apply()
    }
}

val Song.fileName: String get() = path.substringAfterLast('/')

/** The name the lists and the player give the song. */
val Song.shownTitle: String get() = if (SongNames.files) fileName else title

/** "1 song", "2 songs". */
fun songCount(n: Int): String = if (n == 1) "1 song" else "$n songs"
