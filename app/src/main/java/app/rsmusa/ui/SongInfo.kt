package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.DocumentsContract
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Art
import app.rsmusa.data.Song

private const val INTERNAL = "/storage/emulated/0/"

/** Where the song is and what it is, over the player. */
@Composable
fun SongInfo(song: Song, onClose: () -> Unit) {
    val context = LocalContext.current
    val art by produceState<Pair<Bitmap?, Boolean>>(null to false, song.id) {
        val found = Art.full(context, song, 256)
        value = found to (found == null)
    }
    val (cover, missing) = art
    val folder = song.path.substringBeforeLast('/')
    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(shot(940f))
                    .clip(RoundedCornerShape(shot(28f)))
                    .background(Color(0xFF222222))
                    // A tap on the panel itself must not close it.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(shot(63f)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(Icons.Info, null, Modifier.size(shot(60f)), colorFilter = ColorFilter.tint(Color.White))
                        Spacer(Modifier.width(shot(40f)))
                        Label("Song info", size = shotText(52f), bold = true)
                    }
                    Spacer(Modifier.height(shot(46f)))
                    Row {
                        Box(Modifier.size(shot(184f)).background(Color(0xFF333333))) {
                            if (cover != null) {
                                Image(
                                    cover.asImageBitmap(),
                                    "Album art",
                                    Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else if (missing) {
                                NoArt()
                            }
                        }
                        Spacer(Modifier.width(shot(26f)))
                        Column(Modifier.weight(1f)) {
                            Name("File name")
                            Value(song.path.substringAfterLast('/'))
                        }
                    }
                    Spacer(Modifier.height(shot(40f)))
                    Row(
                        Modifier.clickable(onClickLabel = "Open folder") { openFolder(context, folder) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Name("Location")
                        Spacer(Modifier.width(shot(24f)))
                        Image(Icons.OpenNew, "Open folder", Modifier.size(shot(40f)), colorFilter = ColorFilter.tint(Green))
                    }
                    Value(crumbs(folder))
                    Spacer(Modifier.height(shot(34f)))
                    Box(Modifier.fillMaxWidth().height(shot(4f)).background(Color(0xFF4A4A4A)))
                    Field("Title", song.title)
                    Field("Album", song.album)
                    Field("Artist", song.artist)
                    Field("Size", Formatter.formatFileSize(context, song.size))
                }
                Box(Modifier.fillMaxWidth().height(shot(3f)).background(Color(0xFF4A4A4A)))
                Row(Modifier.fillMaxWidth().padding(horizontal = shot(30f))) {
                    Action("COPY PATH") { copy(context, song.path) }
                    Spacer(Modifier.weight(1f))
                    Action("DONE", onClose)
                }
            }
        }
    }
}

@Composable
private fun Name(text: String) {
    Label(text, size = shotText(38f), bold = true)
}

@Composable
private fun Value(text: String) {
    Label(text, size = shotText(36f), color = Grey, lines = 8, lineHeight = shotText(46f))
}

@Composable
private fun Field(name: String, value: String) {
    Spacer(Modifier.height(shot(34f)))
    Name(name)
    Value(value.ifEmpty { "[unknown]" })
}

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).padding(horizontal = shot(33f), vertical = shot(42f))) {
        Label(text, size = shotText(36f), color = Green, bold = true)
    }
}

private fun crumbs(folder: String): String {
    val path = "$folder/"
    val (volume, rest) = if (path.startsWith(INTERNAL)) {
        "Internal storage" to path.removePrefix(INTERNAL)
    } else {
        "SD card" to path.removePrefix("/storage/").substringAfter('/')
    }
    return (listOf(volume) + rest.split('/').filter { it.isNotEmpty() }).joinToString(" \u203a ")
}

private fun copy(context: Context, path: String) {
    // Android shows its own "copied" note.
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("File path", path))
}

/** Asks the phone's file manager to show [folder]. */
private fun openFolder(context: Context, folder: String) {
    val path = "$folder/"
    val document = if (path.startsWith(INTERNAL)) {
        "primary:" + folder.removePrefix(INTERNAL.dropLast(1)).removePrefix("/")
    } else {
        val below = path.removePrefix("/storage/")
        below.substringBefore('/') + ":" + below.substringAfter('/').removeSuffix("/")
    }
    val uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", document)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No file manager can open this folder", Toast.LENGTH_LONG).show()
    } catch (e: SecurityException) {
        ErrorLog.add("open folder refused: $folder", e)
        Toast.makeText(context, "The file manager refused to open this folder", Toast.LENGTH_LONG).show()
    }
}
