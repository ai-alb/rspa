package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.CoverEdit
import app.rsmusa.data.Song
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A picture picked for a cover, and how it looks. */
class PickedCover(val edit: CoverEdit, val preview: Bitmap)

/** "Change album art": pick a picture on the phone, or look for one on the web first. */
@Composable
fun CoverChangeBox(song: Song, onPicked: (PickedCover) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    val recent by produceState(emptyList<RecentPhoto>()) {
        value = withContext(Dispatchers.IO) { recentPhotos(app) }
    }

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

    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        take(it.data?.data)
    }

    fun select() {
        val pictures = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        try {
            chooser.launch(Intent.createChooser(pictures, null))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No app found for pictures", Toast.LENGTH_SHORT).show()
        }
    }

    fun search() {
        val engine = SearchElsewhere.engine
        if (engine == null) asking = true else SearchElsewhere.searchArt(context, engine, song)
    }

    if (asking) {
        EngineBox(
            "Search album art with\u2026",
            onChosen = { engine, keep ->
                SearchElsewhere.useEngine(engine.takeIf { keep })
                asking = false
                SearchElsewhere.searchArt(context, engine, song)
            },
            onClose = { asking = false },
        )
        return
    }

    if (finding) {
        ArtOnline(song, onClose = { finding = false }) {
            onPicked(it)
            onClose()
        }
        return
    }

    Popup(onClose) {
        Label(
            "Change album art",
            Modifier.padding(start = shot(63f), top = shot(65f), bottom = shot(60f)),
            size = shotText(52f),
            medium = true,
        )
        if (recent.isNotEmpty()) RecentRow(recent, ::take)
        ArtCard(Icons.Picture, "Have Album Art in your phone?", "Select Album Art", ::select)
        Box(
            Modifier
                .padding(horizontal = shot(61f), vertical = shot(38f))
                .fillMaxWidth()
                .height(shot(3f))
                .background(CardEdge),
        )
        // Held: the list of engines again, also after a choice was remembered.
        ArtCard(Icons.Globe, "Otherwise Download it first.", "Search Album Art", ::search) { asking = true }
        Spacer(Modifier.height(shot(30f)))
        // Ours, not in the reference app: covers listed here, no browser needed.
        ArtCard(Icons.Search, "Or look right here.", "Find Album Art", { finding = true })
        Spacer(Modifier.height(shot(76f)))
    }
}

private val CardEdge = Color(0xFF3C3C3C)

/** One of the phone's newest pictures, with its small copy. */
private class RecentPhoto(val uri: Uri, val small: ImageBitmap)

private const val RECENT_COUNT = 10
private const val SMALL_SIDE = 256

@Composable
private fun RecentRow(photos: List<RecentPhoto>, onPick: (Uri) -> Unit) {
    Label(
        "Choose from recent photos:",
        Modifier.padding(start = shot(63f), bottom = shot(30f)),
        color = Grey,
        size = shotText(36f),
    )
    LazyRow(
        Modifier.fillMaxWidth().padding(bottom = shot(50f)),
        contentPadding = PaddingValues(horizontal = shot(63f)),
        horizontalArrangement = Arrangement.spacedBy(shot(20f)),
    ) {
        items(photos, key = { it.uri.toString() }) { photo ->
            Image(
                photo.small,
                "Recent photo",
                Modifier.size(shot(170f)).clickable { onPick(photo.uri) },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Newest first. All files access covers pictures too; where Android refuses there is no row. */
private fun recentPhotos(context: Context): List<RecentPhoto> = try {
    val pictures = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val order = Bundle().apply {
        putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Images.Media.DATE_ADDED))
        putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        putInt(ContentResolver.QUERY_ARG_LIMIT, RECENT_COUNT)
    }
    context.contentResolver.query(pictures, arrayOf(MediaStore.Images.Media._ID), order, null)?.use { c ->
        buildList {
            while (size < RECENT_COUNT && c.moveToNext()) {
                val uri = ContentUris.withAppendedId(pictures, c.getLong(0))
                small(context, uri)?.let { add(RecentPhoto(uri, it)) }
            }
        }
    }.orEmpty()
} catch (e: SecurityException) {
    emptyList()
}

/** Null for a picture that cannot be read; it is left out of the row. */
private fun small(context: Context, uri: Uri): ImageBitmap? = try {
    context.contentResolver.loadThumbnail(uri, Size(SMALL_SIDE, SMALL_SIDE), null).asImageBitmap()
} catch (e: IOException) {
    null
} catch (e: RuntimeException) {
    // A picture's provider may fail in any way.
    null
}

@Composable
private fun ArtCard(
    icon: ImageVector,
    small: String,
    large: String,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .padding(start = shot(63f))
            .height(shot(126f))
            .border(shot(3f), CardEdge, RoundedCornerShape(shot(14f)))
            .combinedClickable(onClick = onClick, onLongClick = onHold)
            .padding(start = shot(45f), end = shot(40f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(icon, null, Modifier.size(shot(58f)), colorFilter = ColorFilter.tint(Green))
        Column(Modifier.padding(start = shot(34f)), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(small, size = shotText(36f), medium = true)
            Label(large, size = shotText(42f), bold = true)
        }
    }
}

private const val LARGEST_BYTES = 10 * 1024 * 1024
private const val PREVIEW_SIDE = 1024
private const val LARGEST_SIDE = 4096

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
    null
} catch (e: SecurityException) {
    null
} catch (e: RuntimeException) {
    // A picture's provider may fail in any way.
    null
}

internal fun picked(bytes: ByteArray): PickedCover? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val kind = bounds.outMimeType ?: return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > PREVIEW_SIDE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val preview = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    if (kind == "image/jpeg" || kind == "image/png") return PickedCover(CoverEdit(bytes, kind), preview)
    // A very large picture decoded whole can end the app, so it is shrunk first.
    var shrink = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / shrink > LARGEST_SIDE) shrink *= 2
    val full = BitmapFactory.Options().apply { inSampleSize = shrink }
    val whole = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, full) ?: return null
    val out = ByteArrayOutputStream()
    if (!whole.compress(Bitmap.CompressFormat.JPEG, 95, out)) return null
    return PickedCover(CoverEdit(out.toByteArray(), "image/jpeg"), preview)
}
