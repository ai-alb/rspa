package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.CoverEdit
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Song
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A picture picked for a cover, and how it looks. */
class PickedCover(val edit: CoverEdit, val preview: Bitmap)

/** Where a picture can be looked for on the web: the engine's name and its picture search. */
private enum class ArtEngine(val words: String, val address: String, val query: String) {
    GOOGLE("Google", "https://www.google.com/search?tbm=isch", "q"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?iax=images&ia=images", "q"),
    BING("Bing", "https://www.bing.com/images/search", "q"),
    YANDEX("Yandex", "https://yandex.com/images/search", "text"),
    BAIDU("Baidu", "https://image.baidu.com/search/index?tn=baiduimage", "word"),
    KAGI("Kagi", "https://kagi.com/images", "q"),
}

private const val ENGINE = "art_search_engine"

/** "Change album art": pick a picture on the phone, or look for one on the web first. */
@Composable
fun CoverChangeBox(song: Song, onPicked: (PickedCover) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var asking by remember { mutableStateOf(false) }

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
        val remembered = prefs.getString(ENGINE, null)
        val engine = ArtEngine.entries.firstOrNull { it.name == remembered }
        if (engine == null) asking = true else open(context, engine, song)
    }

    if (asking) {
        EngineBox(
            onChosen = { engine, keep ->
                prefs.edit().putString(ENGINE, if (keep) engine.name else null).apply()
                asking = false
                open(context, engine, song)
            },
            onClose = { asking = false },
        )
        return
    }

    Popup(onClose) {
        Label(
            "Change album art",
            Modifier.padding(start = shot(63f), top = shot(65f), bottom = shot(60f)),
            size = shotText(52f),
            medium = true,
        )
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
        Spacer(Modifier.height(shot(76f)))
    }
}

private val CardEdge = Color(0xFF3C3C3C)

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

@Composable
private fun EngineBox(onChosen: (ArtEngine, Boolean) -> Unit, onClose: () -> Unit) {
    var keep by remember { mutableStateOf(true) }
    Popup(onClose) {
        // Scrolls where the screen is too low for the whole list.
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Label(
                "Search album art with\u2026",
                Modifier.padding(start = shot(63f), top = shot(65f), bottom = shot(50f)),
                size = shotText(52f),
                medium = true,
            )
            for (engine in ArtEngine.entries) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(126f))
                        .clickable { onChosen(engine, keep) }
                        .padding(start = shot(63f)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Label(engine.words, size = shotText(44f))
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(shot(126f))
                    .clickable { keep = !keep }
                    .padding(start = shot(63f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckMark(keep)
                Label("Remember my choice", Modifier.padding(start = shot(18f)), size = shotText(38f))
            }
            Row(Modifier.padding(start = shot(13f), top = shot(20f), bottom = shot(20f))) {
                BoxButton("CANCEL", onClose)
            }
        }
    }
}

/** A picture search for "album art <album> <title>", in the browser. */
private fun open(context: Context, engine: ArtEngine, song: Song) {
    val words = listOf("album art", song.album, song.title).filter { it.isNotBlank() }.joinToString(" ")
    val web = Uri.parse(engine.address).buildUpon().appendQueryParameter(engine.query, words).build()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, web))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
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
