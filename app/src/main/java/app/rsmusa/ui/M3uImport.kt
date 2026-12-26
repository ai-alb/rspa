package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Library
import app.rsmusa.data.Playlists
import app.rsmusa.data.m3uFind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

// A list of 50,000 songs is well below this.
private const val MOST_BYTES = 8 * 1024 * 1024

/**
 * Making a playlist from an .m3u file the user picks. Returns what opens the file picker. Call it
 * from something that stays on screen while the picker is open, or the answer is lost.
 */
@Composable
fun rememberM3uImport(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val app = context.applicationContext
            scope.launch {
                val said = withContext(Dispatchers.IO) { bring(app, uri) }
                Toast.makeText(app, said, Toast.LENGTH_SHORT).show()
            }
        }
    }
    return {
        try {
            // Every type: phones do not agree on the type of an .m3u file.
            launcher.launch(arrayOf("*/*"))
            Toast.makeText(context, "Select a '.m3u' file", Toast.LENGTH_SHORT).show()
        } catch (e: ActivityNotFoundException) {
            ErrorLog.add("no app to pick a file with", e)
        }
    }
}

/** Reads the file and makes the playlist. Returns what to tell the user. */
private fun bring(context: Context, uri: Uri): String {
    val failed = "Could not read the file"
    val songs = Library.songs.value?.all ?: return "Library not loaded yet"
    return try {
        val file = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: return failed
        val type = file.substringAfterLast('.', "").lowercase()
        if (type != "m3u" && type != "m3u8") return "Not a .m3u file"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MOST_BYTES + 1) }
            ?: return failed
        if (bytes.size > MOST_BYTES) return "The file is too big"
        val found = m3uFind(textOf(bytes), songs)
        if (found.paths.isEmpty()) return "No songs of this playlist found"
        Playlists.create(file.substringBeforeLast('.').ifBlank { "Playlist" }, found.paths)
        if (found.paths.size < found.entries) "${found.paths.size} of ${found.entries} songs added" else "Done"
    } catch (e: IOException) {
        ErrorLog.add("playlist file not read", e)
        failed
    } catch (e: RuntimeException) {
        // The app that holds the file can throw nearly anything.
        ErrorLog.add("playlist file not read", e)
        failed
    }
}

/** UTF-8, or else the old Western Windows letters, which older players wrote. */
private fun textOf(bytes: ByteArray): String = try {
    Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
} catch (e: CharacterCodingException) {
    String(bytes, Charset.forName("windows-1252"))
}
