package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Art
import app.rsmusa.data.Details
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Song
import app.rsmusa.data.Stats
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val INTERNAL = "/storage/emulated/0/"

/** A tag of a song that has a page of its own. The names are those of the group fields. */
enum class TagLink { ALBUM, ARTIST, ALBUM_ARTIST, COMPOSER, GENRE }

/** Opens the page of a song's tag. */
val LocalOpenTag = staticCompositionLocalOf<(TagLink, Song) -> Unit> { { _, _ -> } }

/** Where the song is and what it is. [onLyrics] is given where its words can be shown. */
@Composable
fun SongInfo(song: Song, onFolder: (String) -> Unit, onLyrics: (() -> Unit)? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val art by produceState<Pair<Bitmap?, Boolean>>(null to false, song.id) {
        val found = Art.full(context, song, 256)
        value = found to (found == null)
    }
    val (cover, missing) = art
    // Null until the file has been read.
    val details by produceState<Details?>(null, song.id, song.modified) { value = Details.read(context, song) }
    val stats by Stats.all.collectAsStateWithLifecycle()
    val openTag = LocalOpenTag.current
    var whole by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val bar = rememberBarAlpha(scroll)
    val folder = song.path.substringBeforeLast('/')

    fun open(tag: TagLink) {
        onClose()
        openTag(tag, song)
    }

    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = shot(40f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(shot(940f))
                    .clip(RoundedCornerShape(shot(28f)))
                    .background(Color(0xFF222222))
                    // A tap on the panel itself must not close it.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Row(
                    Modifier.padding(start = shot(63f), top = shot(63f), bottom = shot(46f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(Icons.Info, null, Modifier.size(shot(60f)), colorFilter = ColorFilter.tint(Color.White))
                    Spacer(Modifier.width(shot(40f)))
                    Label("Song info", size = shotText(52f), bold = true)
                }
                // A line under the heading once something has gone behind it.
                val under = if (scroll.value > 0) Color(0xFF333333) else Color.Transparent
                Box(Modifier.fillMaxWidth().height(shot(3f)).background(under))
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .fadingBar(scroll, bar)
                        .verticalScroll(scroll)
                        .padding(start = shot(63f), end = shot(63f), bottom = shot(63f)),
                ) {
                    Row {
                        Box(
                            Modifier
                                .size(shot(184f))
                                .background(Color(0xFF333333))
                                .clickable(enabled = cover != null, onClickLabel = "View album art") { whole = true },
                        ) {
                            if (cover != null) {
                                Image(
                                    cover.asImageBitmap(),
                                    "Album art",
                                    Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                                Corners(Modifier.align(Alignment.BottomEnd))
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
                    Heading("Location") { onFolder(folder) }
                    Value(crumbs(folder))
                    Rule()
                    Field("Title", song.title)
                    Field("Album", song.album) { open(TagLink.ALBUM) }
                    Field("Artist", song.artist) { open(TagLink.ARTIST) }
                    Field("Album-Artist", song.albumArtist) { open(TagLink.ALBUM_ARTIST) }
                    Field("Composer", song.composer) { open(TagLink.COMPOSER) }
                    Field("Genre", song.genre) { open(TagLink.GENRE) }
                    details?.let { found ->
                        if (found.hasLrc && onLyrics != null) {
                            Box(
                                Modifier
                                    .padding(top = shot(34f))
                                    .clickable {
                                        onClose()
                                        onLyrics()
                                    },
                            ) {
                                Label(
                                    ".LRC file",
                                    size = shotText(38f),
                                    color = Green,
                                    bold = true,
                                    decoration = TextDecoration.Underline,
                                )
                            }
                        }
                        Field("Lyricist", found.lyricist)
                        Field("Track number", found.track)
                        Field("Disc number", found.disc)
                        Field("Year", found.year)
                        val link = found.comment.startsWith("http://") || found.comment.startsWith("https://")
                        Field("Comment", found.comment, if (link) ({ browse(context, found.comment) }) else null)
                        Rule()
                        Field("Duration", time(song.durationMs))
                        Field("Bitrate", if (found.bitrate > 0) "${(found.bitrate + 500) / 1000} kbps" else "")
                        Field("Sample rate", if (found.sampleRate > 0) "${found.sampleRate} Hz" else "")
                        Field("Bits per sample", if (found.bits > 0) found.bits.toString() else "")
                        Field("Format", format(song.path))
                        Field("Encoding", found.encoding)
                        Field("Channels", channels(found.channels))
                        Field("Size", Formatter.formatFileSize(context, song.size))
                        Rule()
                        val stat = stats[song.path]
                        Field("Date added to library", date(found.added * 1000))
                        Field("Date modified", date(song.modified * 1000))
                        Field("Date last played", date(stat?.lastPlayed ?: 0L).ifEmpty { "Never" })
                        val plays = stat?.plays ?: 0
                        Field("Played", if (plays == 1) "1 time before" else "$plays times before")
                    }
                }
                Box(Modifier.fillMaxWidth().height(shot(3f)).background(Color(0xFF4A4A4A)))
                Row(Modifier.fillMaxWidth().padding(horizontal = shot(30f))) {
                    Action("EDIT TAGS") { later(context) }
                    Spacer(Modifier.weight(1f))
                    Action("COPY PATH") { copy(context, song.path) }
                    Spacer(Modifier.weight(1f))
                    Action("DONE", onClose)
                }
            }
        }
        if (whole) WholeCover(song) { whole = false }
    }
}

/** The four corner marks on the small cover: a tap shows it whole. */
@Composable
private fun Corners(modifier: Modifier) {
    Box(modifier.size(shot(68f)).background(Color(0x99000000))) {
        Canvas(Modifier.fillMaxSize().padding(shot(20f))) {
            val arm = size.width / 3
            val thick = size.width / 9
            for (x in listOf(0f, size.width)) {
                for (y in listOf(0f, size.height)) {
                    val inX = if (x == 0f) arm else -arm
                    val inY = if (y == 0f) arm else -arm
                    drawLine(Green, Offset(x, y), Offset(x + inX, y), thick, StrokeCap.Square)
                    drawLine(Green, Offset(x, y), Offset(x, y + inY), thick, StrokeCap.Square)
                }
            }
        }
    }
}

/** The cover alone on black. A tap or Back closes it. */
@Composable
private fun WholeCover(song: Song, onClose: () -> Unit) {
    val context = LocalContext.current
    val cover by produceState(Art.cachedFull(song, 1080), song.id) { value = Art.full(context, song, 1080) }
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        cover?.let { Image(it.asImageBitmap(), "Album art", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
    }
}

@Composable
private fun Rule() {
    Spacer(Modifier.height(shot(34f)))
    Box(Modifier.fillMaxWidth().height(shot(4f)).background(Color(0xFF4A4A4A)))
}

/** A field's name, with the green open mark when it leads somewhere. */
@Composable
private fun Heading(name: String, onOpen: (() -> Unit)?) {
    if (onOpen == null) {
        Name(name)
        return
    }
    Row(
        Modifier.clickable(onClickLabel = "Open", onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Name(name)
        Spacer(Modifier.width(shot(24f)))
        Image(Icons.OpenNew, "Open", Modifier.size(shot(40f)), colorFilter = ColorFilter.tint(Green))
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
private fun Field(name: String, value: String, onOpen: (() -> Unit)? = null) {
    Spacer(Modifier.height(shot(34f)))
    Heading(name, onOpen)
    Value(value.ifEmpty { "[unknown]" })
}

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).padding(horizontal = shot(33f), vertical = shot(42f))) {
        Label(text, size = shotText(36f), color = Green, bold = true)
    }
}

/** "9 August 2026 02:41", or "" for no date. */
private fun date(atMs: Long): String =
    if (atMs <= 0) "" else SimpleDateFormat("d MMMM yyyy HH:mm", Locale.getDefault()).format(Date(atMs))

private fun format(path: String): String =
    path.substringAfterLast('/').substringAfterLast('.', "").lowercase().replaceFirstChar { it.uppercase() }

private fun channels(count: Int): String = when (count) {
    0 -> ""
    1 -> "Mono"
    2 -> "Stereo"
    else -> "$count channels"
}

/** Opens a web address from a file's comment, at the user's tap. */
private fun browse(context: Context, address: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
    } catch (e: ActivityNotFoundException) {
        ErrorLog.add("no app for a web address", e)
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
