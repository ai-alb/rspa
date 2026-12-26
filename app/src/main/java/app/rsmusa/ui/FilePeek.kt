package app.rsmusa.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.rsmusa.data.ErrorLog
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TEXT_CHARS = 100_000
private const val IMAGE_PX = 1080

private val TEXT_FILES = setOf("lrc", "txt", "m3u", "m3u8", "cue", "log")

internal enum class Peek { AUDIO, IMAGE, TEXT }

/** How [file] can be looked into, going by its name; null if it cannot. */
internal fun peekKind(file: File): Peek? {
    val extension = file.extension.lowercase()
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension).orEmpty()
    return when {
        extension in TEXT_FILES -> Peek.TEXT
        mime.startsWith("audio/") -> Peek.AUDIO
        mime.startsWith("image/") -> Peek.IMAGE
        else -> null
    }
}

/** A box showing what is in [file]: audio plays, a picture or a text is shown. */
@Composable
fun FilePeek(file: File, onClose: () -> Unit) {
    when (peekKind(file)) {
        Peek.AUDIO -> AudioPeek(file, onClose)
        Peek.IMAGE -> ImagePeek(file, onClose)
        Peek.TEXT -> TextPeek(file, onClose)
        null -> Unit
    }
}

@Composable
private fun AudioPeek(file: File, onClose: () -> Unit) {
    // Whether the queue was playing, to carry on with it once the box is closed.
    val resume = remember { Playback.state.value.playing }

    fun close() {
        onClose()
        if (resume && !Playback.state.value.playing) Playback.toggle()
    }

    val player = rememberPreviewPlayer(Uri.fromFile(file), file.path, ::close)
    // Leaving the app ends the preview, and the queue stays paused.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onClose() }
    Popup(::close) {
        PreviewHead(::close) {
            Image(Icons.Preview, null, Modifier.size(shot(62f)))
            Label("Preview", Modifier.padding(start = shot(60f)), size = shotText(48f), medium = true)
        }
        Label(file.name, Modifier.padding(horizontal = shot(40f)), size = shotText(36f), bold = true, lines = 3)
        PreviewSeek(player, 0)
    }
}

@Composable
private fun ImagePeek(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    var picture by remember(file) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file) {
        val read = withContext(Dispatchers.IO) { decode(file) }
        if (read == null) {
            Toast.makeText(context, "Cannot open this file", Toast.LENGTH_SHORT).show()
            onClose()
        } else {
            picture = read
        }
    }
    val shown = picture ?: return
    Popup(onClose) {
        PreviewHead(onClose) {
            Label(file.name, Modifier.padding(end = shot(150f)), size = shotText(40f), medium = true)
        }
        Image(
            shown.asImageBitmap(),
            file.name,
            Modifier.weight(1f, fill = false).fillMaxWidth().padding(shot(40f)),
            contentScale = ContentScale.Fit,
        )
    }
}

/** The picture in [file], shrunk while it is read; null if there is none. */
private fun decode(file: File): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > IMAGE_PX * 2) sample *= 2
    options.inJustDecodeBounds = false
    options.inSampleSize = sample
    return BitmapFactory.decodeFile(file.path, options)
}

@Composable
private fun TextPeek(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    var text by remember(file) { mutableStateOf<String?>(null) }
    LaunchedEffect(file) {
        val read = withContext(Dispatchers.IO) {
            try {
                file.bufferedReader().use { reader ->
                    val chars = CharArray(TEXT_CHARS)
                    var count = 0
                    while (count < chars.size) {
                        val got = reader.read(chars, count, chars.size - count)
                        if (got < 0) break
                        count += got
                    }
                    String(chars, 0, count)
                }
            } catch (e: Exception) {
                ErrorLog.add("file not read: ${file.path}", e)
                null
            }
        }
        if (read == null) {
            Toast.makeText(context, "Cannot open this file", Toast.LENGTH_SHORT).show()
            onClose()
        } else {
            text = read
        }
    }
    text?.let { TextBox(file.name, it, "CLOSE", onClose) }
}
