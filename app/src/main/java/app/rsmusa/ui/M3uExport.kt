package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Song
import app.rsmusa.data.csv
import app.rsmusa.data.m3u
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Saving [songs] as an .m3u file where the user says. Returns what opens the save box. Call it from
 * something that stays on screen while that box is open, or the answer is lost.
 */
@Composable
fun rememberM3uExport(songs: List<Song>, name: String = "Queue"): () -> Unit =
    rememberSongExport(songs, "$name.m3u", "audio/x-mpegurl", ::m3u)

/** The same for the .csv file of [songs] with their [plays] by file path. */
@Composable
fun rememberCsvExport(songs: List<Song>, plays: Map<String, Int>, name: String): () -> Unit =
    rememberSongExport(songs, "$name.csv", "text/csv") { csv(it, plays) }

@Composable
private fun rememberSongExport(
    songs: List<Song>,
    fileName: String,
    type: String,
    text: (List<Song>) -> String,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(songs)
    val words by rememberUpdatedState(text)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(type),
    ) { uri ->
        if (uri != null) {
            val chosen = latest
            val write = words
            scope.launch {
                val saved = withContext(Dispatchers.IO) { save(context, uri, chosen, write) }
                val text = if (saved) "Saved" else "Could not save the file"
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }
    return {
        if (latest.isNotEmpty()) {
            try {
                launcher.launch(fileName)
            } catch (e: ActivityNotFoundException) {
                ErrorLog.add("no app to save a file with", e)
            }
        }
    }
}

private fun save(context: Context, uri: Uri, songs: List<Song>, text: (List<Song>) -> String): Boolean {
    // An empty list here means it was not read back yet: leave no hollow file.
    if (songs.isEmpty()) return false
    return try {
        context.contentResolver.openOutputStream(uri, "wt")?.use {
            it.write(text(songs).toByteArray(Charsets.UTF_8))
        } != null
    } catch (e: IOException) {
        ErrorLog.add("file not saved", e)
        false
    } catch (e: RuntimeException) {
        ErrorLog.add("file not saved", e)
        false
    }
}
