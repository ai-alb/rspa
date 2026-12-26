package app.rsmusa.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.CoverEdit
import app.rsmusa.data.ErrorLog
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A picture picked for a cover, and how it looks. */
class PickedCover(val edit: CoverEdit, val preview: Bitmap)

/** "Change album art": where the new picture comes from. */
@Composable
fun CoverChangeBox(onPicked: (PickedCover) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()

    fun take(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            val picked = withContext(Dispatchers.IO) { read(app, uri) }
            if (picked == null) {
                Toast.makeText(app, "This picture cannot be used", Toast.LENGTH_SHORT).show()
            } else {
                onPicked(picked)
            }
            // Only now: closing takes this scope away.
            onClose()
        }
    }

    val media = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { take(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { take(it) }

    Popup(onClose) {
        Column(Modifier.padding(vertical = shot(25f))) {
            Label(
                "Change album art",
                Modifier.padding(start = shot(63f), top = shot(35f), bottom = shot(30f)),
                size = shotText(48f),
                bold = true,
            )
            Label(
                "Select Album Art",
                Modifier.padding(start = shot(63f), bottom = shot(10f)),
                size = shotText(38f),
                color = Grey,
            )
            MenuItem(Icons.Album, "Media picker", 77f) {
                media.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            MenuItem(Icons.Folder, "Files", 77f) { files.launch("image/*") }
            MenuItem(Icons.Search, "Search Album Art", 77f) { later(context) }
        }
    }
}

private const val LARGEST_BYTES = 10 * 1024 * 1024
private const val PREVIEW_SIDE = 1024

/** JPEG and PNG go into the file as they are; another kind of picture is made a JPEG first. */
private fun read(context: Context, uri: Uri): PickedCover? = try {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val part = ByteArray(64 * 1024)
        while (out.size() <= LARGEST_BYTES) {
            val count = input.read(part)
            if (count < 0) break
            out.write(part, 0, count)
        }
        out.toByteArray().takeIf { it.size <= LARGEST_BYTES }
    }
    bytes?.let { picked(it) }
} catch (e: IOException) {
    ErrorLog.add("picture not read", e)
    null
} catch (e: SecurityException) {
    ErrorLog.add("picture not read", e)
    null
}

private fun picked(bytes: ByteArray): PickedCover? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val kind = bounds.outMimeType ?: return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > PREVIEW_SIDE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val preview = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    if (kind == "image/jpeg" || kind == "image/png") return PickedCover(CoverEdit(bytes, kind), preview)
    val whole = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val out = ByteArrayOutputStream()
    if (!whole.compress(Bitmap.CompressFormat.JPEG, 95, out)) return null
    return PickedCover(CoverEdit(out.toByteArray(), "image/jpeg"), preview)
}
