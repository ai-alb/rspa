package app.rsmusa.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import app.rsmusa.data.CoverEdit
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.TagWriter
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A title is each song's own, so it has no field here. */
private val SHARED_FIELDS = FIELDS.filter { it.first != "TITLE" }

/**
 * The tag editor for several songs at once. A field with the same value in every song starts with
 * it, the others start empty. A field left as it started or emptied, and an untouched picture,
 * leave every file as it is. Nothing is written before the check mark and the "YES" after it.
 */
@Composable
fun BatchTagEditor(songs: List<Song>) {
    var read by remember(songs) { mutableIntStateOf(0) }
    var common by remember(songs) { mutableStateOf<Map<String, String>?>(null) }
    LaunchedEffect(songs) {
        var same: Map<String, String>? = null
        for (song in songs) {
            // A file that cannot be read has no say; the save counts it as not saved.
            val tags = withContext(Dispatchers.IO) { TagWriter.read(song.path) }
            if (tags != null) {
                val before = same
                same = SHARED_FIELDS.associate { (name, _) ->
                    val value = tags[name].orEmpty()
                    name to if (before == null || before[name] == value) value else ""
                }
            }
            read++
        }
        common = same.orEmpty()
    }
    Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures {} }) {
        val filled = common
        if (filled == null) {
            Preparing(read, songs.size)
        } else {
            BatchPage(songs, filled)
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit, onSave: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(EditorHead).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(shot(145f)), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(shot(24f)))
            HeadButton(Icons.Back, "Back", Grey, onBack)
            Spacer(Modifier.width(shot(66f)))
            Label("Tag editor", Modifier.weight(1f), size = shotText(52f), medium = true)
            HeadButton(Icons.Check, "Save", Green, onSave)
            Spacer(Modifier.width(shot(14f)))
        }
    }
}

/** Shown while the tags of all the songs are read. */
@Composable
private fun Preparing(done: Int, total: Int) {
    // The empty editor is behind the box; there is nothing to save yet.
    Column(Modifier.fillMaxSize().background(Color.Black)) { TopBar(ToEdit::done) {} }
    Popup({}) {
        Column(Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f))) {
            Label("Preparing the tag editor", size = shotText(38f))
            Box(Modifier.padding(top = shot(45f)).fillMaxWidth().height(shot(8f)).background(Green.copy(alpha = 0.3f))) {
                Box(Modifier.fillMaxWidth(done.toFloat() / total).height(shot(8f)).background(Green))
            }
            Row(Modifier.fillMaxWidth().padding(top = shot(20f))) {
                Label("${done * 100 / total}%", Modifier.weight(1f), size = shotText(36f))
                Label("$done / $total", size = shotText(36f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", ToEdit::done)
        }
    }
    BackHandler(onBack = ToEdit::done)
}

/** Said once on every opening, before anything can be typed. */
@Composable
private fun Attention(count: Int, onUnderstood: () -> Unit) {
    val words = buildAnnotatedString {
        append("You are editing tags of $count songs. Any changes made here will be applied to ")
        withStyle(SpanStyle(color = Green, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
            append("all $count songs")
        }
        append(".")
    }
    Popup(ToEdit::done) {
        Column(Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(30f))) {
            Label("Attention!", size = shotText(50f), medium = true)
            BasicText(
                words,
                Modifier.padding(top = shot(45f)),
                style = TextStyle(color = Color(0xFFD0D0D0), fontSize = shotText(40f), lineHeight = shotText(58f)),
            )
        }
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", ToEdit::done)
            BoxButton("I UNDERSTAND THIS", onUnderstood)
        }
    }
}

@Composable
private fun BatchPage(songs: List<Song>, filled: Map<String, String>) {
    val context = LocalContext.current
    val fields = remember(songs) { SHARED_FIELDS.map { TextFieldState(filled[it.first].orEmpty()) } }
    var understood by remember(songs) { mutableStateOf(false) }
    // What the check mark is to do with the pictures, if anything.
    var newCover by remember(songs) { mutableStateOf<CoverEdit?>(null) }
    var preview by remember(songs) { mutableStateOf<Bitmap?>(null) }
    var changing by remember(songs) { mutableStateOf(false) }
    var finding by remember(songs) { mutableStateOf(false) }
    var answer by remember(songs) { mutableStateOf<String?>(null) }

    fun changes(): Map<String, String> = buildMap {
        SHARED_FIELDS.forEachIndexed { i, (name, _) ->
            val now = fields[i].text.toString().trim()
            if (now.isNotEmpty() && now != filled[name].orEmpty().trim()) put(name, now)
        }
    }

    fun leave() {
        if (changes().isEmpty() && newCover == null) ToEdit.done() else ToConfirm.ask("Discard changes?", ToEdit::done)
    }

    fun save() {
        val changed = changes()
        val picture = newCover
        if (changed.isEmpty() && picture == null) {
            ToEdit.done()
            return
        }
        val parts = SHARED_FIELDS.filter { it.first in changed }.map { it.second } +
            listOfNotNull(picture?.let { if (it.picture == null) "no album art" else "album art" })
        val app = context.applicationContext
        ToConfirm.ask("Write ${parts.joinToString()} to ${songs.size} files?") {
            ToEdit.done()
            // The playing song pauses while the files are written.
            var held: Long? = null
            for (song in songs) {
                if (Playback.hold(song.id)) {
                    held = song.id
                    break
                }
            }
            val current = held ?: Playback.state.value.song?.id
            Library.retag(songs, changed, picture) { done, failed ->
                if (current != null) Playback.reread(current, held != null)
                val notDone = songs.size - done - failed
                val said = buildString {
                    append(if (failed == 0 && notDone == 0) "Done" else "$done saved")
                    if (failed > 0) append(", $failed not saved")
                    if (notDone > 0) append(", $notDone not started")
                }
                Toast.makeText(app, said, Toast.LENGTH_LONG).show()
            }
        }
    }

    BackHandler { leave() }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        TopBar(::leave, ::save)
        Label(
            "You are editing tags of ${songs.size} songs.",
            Modifier.fillMaxWidth().padding(vertical = shot(20f)),
            size = shotText(36f),
            bold = true,
            align = TextAlign.Center,
        )
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            val centre = Modifier.align(Alignment.CenterHorizontally)
            Box(
                centre.padding(top = shot(22f)).size(shot(577f)).background(Color(0xFF333333)),
                contentAlignment = Alignment.Center,
            ) {
                val picked = preview
                if (picked != null) {
                    Image(picked.asImageBitmap(), "Album art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Image(Icons.Note, null, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(Color(0xFF666666)))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(shot(46f))) {
                    CoverButton(Icons.Edit, "Change album art") { changing = true }
                    CoverButton(Icons.Delete, "Remove album art") {
                        preview = null
                        newCover = CoverEdit(null)
                    }
                }
            }
            val cover = newCover
            val art = when {
                cover == null -> "Some or all songs may have different album arts. No changes done on them yet."
                cover.picture == null -> "Album art will be removed"
                else -> "New album art"
            }
            Label(
                art,
                Modifier.fillMaxWidth().padding(start = shot(100f), end = shot(100f), top = shot(20f)),
                size = shotText(34f),
                lines = 3,
                align = TextAlign.Center,
            )
            // Ours, not in the reference app. It writes on its own, so typed fields are not mixed in.
            Box(
                centre
                    .padding(top = shot(30f))
                    .clickable {
                        if (changes().isEmpty() && newCover == null) {
                            finding = true
                        } else {
                            ToConfirm.ask("Discard changes?") { finding = true }
                        }
                    }
                    .padding(horizontal = shot(30f), vertical = shot(20f)),
            ) {
                Label("FIND TAGS ONLINE", size = shotText(36f), color = Green, medium = true, spacing = shotText(3f))
            }
            TagLlmButtons(songs) { pasted ->
                if (changes().isEmpty() && newCover == null) {
                    answer = pasted
                } else {
                    ToConfirm.ask("Discard changes?") { answer = pasted }
                }
            }
            Label(
                "For the following tags, some or all songs may have different values. If you write a value of a " +
                    "tag it will be applied to all songs. If you don\u2019t want to change a tag, then keep it blank.",
                Modifier.fillMaxWidth().padding(horizontal = shot(41f), vertical = shot(45f)),
                size = shotText(36f),
                color = Color(0xFFD0D0D0),
                lines = 8,
            )
            SHARED_FIELDS.forEachIndexed { i, (_, name) -> TagField(name, fields[i], hint = "Not changed") }
        }
    }
    if (changing) {
        val take = { picked: PickedCover ->
            preview = picked.preview
            newCover = picked.edit
        }
        // No song's title in the web search for a picture of them all.
        CoverChangeBox(songs.first().copy(title = ""), take) { changing = false }
    }
    if (finding) BatchTagsOnline(songs) { finding = false }
    answer?.let { TagsLlm(songs, it) { answer = null } }
    if (!understood) Attention(songs.size) { understood = true }
}
