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
fun rememberM3uExport(songs: List<Song>, name: String = "Queue"): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(songs)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        if (uri != null) {
            val chosen = latest
            scope.launch {
                val saved = withContext(Dispatchers.IO) { write(context, uri, chosen) }
                val text = if (saved) "Saved" else "Could not save the file"
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }
    return {
        if (latest.isNotEmpty()) {
            try {
                launcher.launch("$name.m3u")
            } catch (e: ActivityNotFoundException) {
                ErrorLog.add("no app to save a file with", e)
            }
        }
    }
}

private fun write(context: Context, uri: Uri, songs: List<Song>): Boolean {
    // An empty list here means the queue was not read back yet: leave no hollow playlist.
    if (songs.isEmpty()) return false
    return try {
        context.contentResolver.openOutputStream(uri, "wt")?.use {
            it.write(m3u(songs).toByteArray(Charsets.UTF_8))
        } != null
    } catch (e: IOException) {
        ErrorLog.add("playlist not saved", e)
        false
    } catch (e: RuntimeException) {
        ErrorLog.add("playlist not saved", e)
        false
    }
}
