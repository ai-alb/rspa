package app.rsmusa.ui

import android.content.Context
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import app.rsmusa.data.Art
import app.rsmusa.data.ArtInfo
import app.rsmusa.data.CoverEdit
import app.rsmusa.data.TagFound
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.data.TagWriter
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "Edit tags": the song whose tags are being edited. */
object ToEdit {
    var song by mutableStateOf<Song?>(null)
        private set

    /** Several songs whose tags are being edited together. */
    var many by mutableStateOf<List<Song>?>(null)
        private set

    /** The editor is to open with "Change album art" already up. */
    var picture = false
        private set

    fun ask(of: Song, changeArt: Boolean = false) {
        picture = changeArt
        song = of
    }

    /** One song gets the editor of one; more get the editor for all of them. */
    fun ask(songs: List<Song>) {
        val one = songs.singleOrNull()
        if (one != null) {
            ask(one)
        } else if (songs.isNotEmpty()) {
            many = songs.toList()
        }
    }

    fun done() {
        song = null
        many = null
    }
}

/** The fields, as TagLib names them and as they are shown. */
internal val FIELDS = listOf(
    "TITLE" to "Title",
    "ALBUM" to "Album",
    "ARTIST" to "Artist",
    "ALBUMARTIST" to "Album-Artist",
    "COMPOSER" to "Composer",
    "GENRE" to "Genre",
    "LYRICIST" to "Lyricist",
    "TRACKNUMBER" to "Track number",
    "DISCNUMBER" to "Disc number",
    "DATE" to "Year",
    "COMMENT" to "Comment",
)

internal val EditorHead = Color(0xFF181818)
private val UnderLine = Color(0xFFB0B0B0)

private class Read(val tags: Map<String, String>?)

/** The tag editor, over the whole screen. Nothing is written before the check mark. */
@Composable
fun TagEditor() {
    val several = ToEdit.many
    if (several != null) {
        BatchTagEditor(several)
        return
    }
    val song = ToEdit.song ?: return
    val context = LocalContext.current
    key(song.id) {
        val read by produceState<Read?>(null) {
            value = withContext(Dispatchers.IO) { Read(TagWriter.read(song.path)) }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .noSwipe()
                .pointerInput(Unit) { detectTapGestures {} },
        ) {
            val got = read
            val tags = got?.tags
            if (tags != null) {
                Page(context, song, tags)
            } else {
                BackHandler(onBack = ToEdit::done)
                if (got != null) {
                    LaunchedEffect(Unit) {
                        Toast.makeText(context, "The tags of this file cannot be edited", Toast.LENGTH_LONG).show()
                        ToEdit.done()
                    }
                }
            }
        }
    }
}

@Composable
private fun Page(context: Context, song: Song, tags: Map<String, String>) {
    val fields = remember { FIELDS.map { TextFieldState(tags[it.first].orEmpty()) } }
    val cover by produceState(Art.cachedFull(song, COVER_PX)) { value = Art.full(context, song, COVER_PX) }
    val stored by produceState<ArtInfo?>(null) { value = Art.info(song) }
    // What the check mark is to do with the picture, if anything.
    var newCover by remember { mutableStateOf<CoverEdit?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var changing by remember { mutableStateOf(ToEdit.picture) }
    var words by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<String?>(null) }

    fun field(name: String) = fields[FIELDS.indexOfFirst { it.first == name }]

    /** Puts what the site knows into the boxes. The file is written by the check mark, as ever. */
    fun fill(found: TagFound) {
        listOf(
            "TITLE" to found.title,
            "ARTIST" to found.artist,
            "ALBUM" to found.album,
            "DATE" to found.year,
            "TRACKNUMBER" to found.track,
        ).forEach { (name, value) ->
            if (value.isNotEmpty()) field(name).setTextAndPlaceCursorAtEnd(value)
        }
    }

    /** Only the fields typed in: the others are left exactly as the file has them. */
    fun changes(): Map<String, String> = buildMap {
        FIELDS.forEachIndexed { i, (name, _) ->
            val now = fields[i].text.toString()
            if (now != tags[name].orEmpty()) put(name, now.trim())
        }
    }

    // Typed fields only; a picked picture is not kept.
    val key = "tags:${song.path}"
    KeepDraft(
        key,
        original = { tags[it].orEmpty() },
        changed = {
            buildMap {
                FIELDS.forEachIndexed { i, (name, _) ->
                    val had = tags[name].orEmpty()
                    val now = fields[i].text.toString()
                    if (now != had) put(name, had to now)
                }
            }
        },
        restore = { kept -> kept.forEach { (name, value) -> field(name).setTextAndPlaceCursorAtEnd(value) } },
    )

    fun discard() {
        Drafts.clear(context, key)
        ToEdit.done()
    }

    fun leave() {
        if (changes().isEmpty() && newCover == null) discard() else ToConfirm.ask("Discard changes?", ::discard)
    }

    fun save() {
        val changed = changes()
        val picture = newCover
        ToEdit.done()
        val app = context.applicationContext
        if (changed.isEmpty() && picture == null) {
            Drafts.clear(app, key)
            return
        }
        val resume = Playback.hold(song.id)
        Library.retag(listOf(song), changed, picture) { done, _ ->
            Playback.reread(song.id, resume)
            // Kept when refused, to be offered at the next opening.
            if (done == 1) Drafts.clear(app, key)
            Toast.makeText(app, if (done == 1) "Done" else "Not saved", Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler { leave() }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(EditorHead).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(shot(145f)), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(shot(24f)))
                HeadButton(Icons.Back, "Back", Grey, ::leave)
                Spacer(Modifier.width(shot(66f)))
                Label("Tag editor", Modifier.weight(1f), size = shotText(52f), medium = true)
                HeadButton(Icons.Check, "Save", Green, ::save)
                Spacer(Modifier.width(shot(14f)))
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = shot(22f))
                    .size(shot(577f))
                    .background(Color(0xFF333333)),
                contentAlignment = Alignment.Center,
            ) {
                val art = if (newCover == null) cover else preview
                if (art != null) {
                    Image(art.asImageBitmap(), "Album art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(shot(46f))) {
                    CoverButton(Icons.Edit, "Change album art") { changing = true }
                    CoverButton(Icons.Delete, "Remove album art") {
                        preview = null
                        newCover = CoverEdit(null)
                    }
                }
            }
            // Of the picture in the box: the chosen one before it is saved, else the song's own.
            val edit = newCover
            val art = if (edit == null) stored else remember(edit) { edit.picture?.let { ArtInfo.of(it) } }
            if (art != null) {
                val source = if (edit == null) artSource(art) else "New picture, not saved yet"
                val centre = Modifier.align(Alignment.CenterHorizontally)
                Label(artFacts(context, art), centre.padding(top = shot(20f)), size = shotText(34f), color = Grey)
                Label(source, centre.padding(top = shot(6f)), size = shotText(30f), color = Grey)
            }
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = shot(45f))
                    .clickable { words = true }
                    .padding(horizontal = shot(30f), vertical = shot(20f)),
            ) {
                Label(
                    "EDIT EMBEDDED LYRICS",
                    size = shotText(36f),
                    color = Green,
                    medium = true,
                    spacing = shotText(3f),
                )
            }
            // Ours, not in the reference app.
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = shot(45f))
                    .clickable { finding = true }
                    .padding(horizontal = shot(30f), vertical = shot(20f)),
            ) {
                Label(
                    "FIND TAGS ONLINE",
                    size = shotText(36f),
                    color = Green,
                    medium = true,
                    spacing = shotText(3f),
                )
            }
            TagLlmButtons(listOf(song)) { pasted ->
                if (changes().isEmpty() && newCover == null) {
                    answer = pasted
                } else {
                    ToConfirm.ask("Discard changes?") { answer = pasted }
                }
            }
            Spacer(Modifier.height(shot(10f)))
            FIELDS.forEachIndexed { i, (_, name) -> TagField(name, fields[i]) }
        }
    }
    if (changing) {
        val take = { picked: PickedCover ->
            preview = picked.preview
            newCover = picked.edit
        }
        CoverChangeBox(song, take) { changing = false }
    }
    if (words) LyricsEditor(song, inTag = true) { words = false }
    answer?.let { TagsLlm(listOf(song), it) { answer = null } }
    if (finding) {
        TagsOnline(
            field("ARTIST").text.toString(),
            field("TITLE").text.toString().ifEmpty { song.title },
            onClose = { finding = false },
        ) {
            fill(it)
            finding = false
        }
    }
}

@Composable
internal fun TagField(name: String, state: TextFieldState, hint: String = name) {
    Label(name, Modifier.padding(start = shot(127f)), size = shotText(38f))
    Column(Modifier.fillMaxWidth().padding(start = shot(137f), end = shot(139f), top = shot(28f))) {
        Box(Modifier.fillMaxWidth()) {
            if (state.text.isEmpty()) Label(hint, size = shotText(48f), color = Grey)
            BasicTextField(
                state = state,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Color.White, fontSize = shotText(48f)),
                lineLimits = if (name == "Comment") {
                    TextFieldLineLimits.MultiLine(1, 6)
                } else {
                    TextFieldLineLimits.SingleLine
                },
                cursorBrush = SolidColor(Green),
            )
        }
        Box(Modifier.padding(top = shot(12f)).fillMaxWidth().height(shot(3f)).background(UnderLine))
    }
    Spacer(Modifier.height(shot(56f)))
}

@Composable
internal fun HeadButton(icon: ImageVector, name: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(shot(104f)).clickable(onClickLabel = name, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, name, Modifier.size(shot(66f)), colorFilter = ColorFilter.tint(tint))
    }
}

@Composable
internal fun CoverButton(icon: ImageVector, name: String, onClick: () -> Unit) {
    Box(
        Modifier.size(shot(122f)).background(Color(0x99000000), CircleShape).clickable(onClickLabel = name, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, name, Modifier.size(shot(60f)), colorFilter = ColorFilter.tint(Color.White))
    }
}

private const val COVER_PX = 576
