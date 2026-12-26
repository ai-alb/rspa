package app.rsmusa.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.CoverEdit
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.Playback

/** Title and track number are each song's own: one value for all would only destroy them. */
private val SHARED_FIELDS = FIELDS.filter { it.first != "TITLE" && it.first != "TRACKNUMBER" }

/**
 * The tag editor for several songs at once. A field left blank and an untouched picture leave
 * every file as it is. Nothing is written before the check mark and the "YES" after it.
 */
@Composable
fun BatchTagEditor(songs: List<Song>) {
    val context = LocalContext.current
    val fields = remember(songs) { SHARED_FIELDS.map { TextFieldState() } }
    // What the check mark is to do with the pictures, if anything.
    var newCover by remember(songs) { mutableStateOf<CoverEdit?>(null) }
    var preview by remember(songs) { mutableStateOf<Bitmap?>(null) }
    var changing by remember(songs) { mutableStateOf(false) }

    fun changes(): Map<String, String> = buildMap {
        SHARED_FIELDS.forEachIndexed { i, (name, _) ->
            val now = fields[i].text.toString().trim()
            if (now.isNotEmpty()) put(name, now)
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
    Column(Modifier.fillMaxSize().background(Color.Black).noSwipe().pointerInput(Unit) { detectTapGestures {} }) {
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
            val centre = Modifier.align(Alignment.CenterHorizontally)
            Box(
                centre.padding(top = shot(22f)).size(shot(577f)).background(Color(0xFF333333)),
                contentAlignment = Alignment.Center,
            ) {
                preview?.let {
                    Image(it.asImageBitmap(), "Album art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
                cover == null -> "Album art unchanged"
                cover.picture == null -> "Album art will be removed"
                else -> "New album art"
            }
            Label(art, centre.padding(top = shot(20f)), size = shotText(34f), color = Grey)
            Label("${songs.size} songs", centre.padding(top = shot(30f), bottom = shot(45f)), size = shotText(40f))
            SHARED_FIELDS.forEachIndexed { i, (_, name) -> TagField(name, fields[i], hint = "Unchanged") }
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
}
