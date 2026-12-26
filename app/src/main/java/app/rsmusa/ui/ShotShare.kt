package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.rsmusa.data.ErrorLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Takes a picture of [area] of the window (all of it when null) after [waitMs], keeps it in
 * Pictures/rsmusa and offers it to other apps.
 */
fun shareShot(context: Context, area: Rect? = null, waitMs: Long = 0) {
    val activity = context as? ComponentActivity ?: return
    // The screen's own scope: the menu that asked is gone before the picture is taken.
    activity.lifecycleScope.launch {
        delay(waitMs)
        val window = activity.window
        val whole = Rect(0, 0, window.decorView.width, window.decorView.height)
        val from = Rect(area ?: whole)
        if (!from.intersect(whole) || from.isEmpty) return@launch
        val picture = Bitmap.createBitmap(from.width(), from.height(), Bitmap.Config.ARGB_8888)
        val taken = PixelCopy.OnPixelCopyFinishedListener { result ->
            if (result == PixelCopy.SUCCESS) {
                activity.lifecycleScope.launch {
                    val uri = withContext(Dispatchers.IO) { keep(activity, picture) }
                    if (uri == null) notTaken(activity) else send(activity, uri)
                }
            } else {
                notTaken(activity)
            }
        }
        try {
            PixelCopy.request(window, from, picture, taken, Handler(Looper.getMainLooper()))
        } catch (e: IllegalArgumentException) {
            ErrorLog.add("screen not copied", e)
            notTaken(activity)
        }
    }
}

private fun notTaken(context: Context) {
    Toast.makeText(context, "Picture not taken", Toast.LENGTH_SHORT).show()
}

/** Writes [picture] to the phone's pictures. Null when that failed. */
private fun keep(context: Context, picture: Bitmap): Uri? {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "rsmusa ${System.currentTimeMillis()}.png")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/rsmusa")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    var made: Uri? = null
    var done = false
    try {
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        made = uri
        resolver.openOutputStream(uri)?.use { done = picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (done) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
    } catch (e: IOException) {
        done = false
        ErrorLog.add("picture not saved", e)
    } catch (e: RuntimeException) {
        done = false
        ErrorLog.add("picture not saved", e)
    } finally {
        // A half written picture is not left behind.
        if (!done) made?.let { resolver.delete(it, null, null) }
    }
    return made.takeIf { done }
}

private fun send(context: Context, uri: Uri) {
    Toast.makeText(context, "Saved to gallery", Toast.LENGTH_SHORT).show()
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (e: ActivityNotFoundException) {
        ErrorLog.add("no app to share with", e)
    } catch (e: RuntimeException) {
        ErrorLog.add("picture not shared", e)
    }
}
