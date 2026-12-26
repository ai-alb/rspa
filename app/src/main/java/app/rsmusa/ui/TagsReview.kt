package app.rsmusa.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.Playback

/** One file that would change: what it has, what it would get, and whether the match is a sure one. */
internal class TagChange(val song: Song, val now: Map<String, String>, val new: Map<String, String>, val sure: Boolean)

private val TAG_ROWS = listOf(
    "TITLE" to "Title",
    "ARTIST" to "Artist",
    "ALBUM" to "Album",
    "DATE" to "Year",
    "TRACKNUMBER" to "Track",
    "GENRE" to "Genre",
)

/** Writes the ticked rows after "YES" and closes the tag editor. */
internal fun writeTicked(app: Context, rows: List<TagChange>, ticked: List<Long>) {
    val chosen = rows.filter { it.song.id in ticked }
    if (chosen.isEmpty()) {
        Toast.makeText(app, "Nothing is ticked", Toast.LENGTH_SHORT).show()
        return
    }
    val songs = chosen.map { it.song }
    val changes = chosen.associate { it.song.id to it.new }
    ToConfirm.ask("Write the found tags to ${songs.size} files?") {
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
        Library.retagEach(songs, changes) { written, failed ->
            if (current != null) Playback.reread(current, held != null)
            val notDone = songs.size - written - failed
            val said = buildString {
                append(if (failed == 0 && notDone == 0) "Done" else "$written saved")
                if (failed > 0) append(", $failed not saved")
                if (notDone > 0) append(", $notDone not started")
            }
            Toast.makeText(app, said, Toast.LENGTH_LONG).show()
        }
    }
}

/** The page that lists what would change. [head] goes above the two select buttons. */
@Composable
internal fun TagReview(
    title: String,
    rows: List<TagChange>,
    ticked: SnapshotStateList<Long>,
    onSave: () -> Unit,
    onClose: () -> Unit,
    head: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Color.Black).noSwipe().pointerInput(Unit) { detectTapGestures {} }) {
        Box(Modifier.fillMaxWidth().background(EditorHead).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(shot(145f)), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(shot(24f)))
                HeadButton(Icons.Back, "Back", Grey, onClose)
                Spacer(Modifier.width(shot(66f)))
                Label(title, Modifier.weight(1f), size = shotText(52f), medium = true)
                HeadButton(Icons.Check, "Save", Green, onSave)
                Spacer(Modifier.width(shot(14f)))
            }
        }
        head()
        Row {
            BoxButton("SELECT ALL", rows.isNotEmpty()) {
                ticked.clear()
                ticked.addAll(rows.map { it.song.id })
            }
            BoxButton("SELECT NONE", rows.isNotEmpty()) { ticked.clear() }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            items(rows, key = { it.song.id }) { row ->
                val on = row.song.id in ticked
                ChangeRow(row, on) {
                    if (on) ticked.remove(row.song.id) else ticked.add(row.song.id)
                }
            }
        }
    }
}

@Composable
private fun ChangeRow(row: TagChange, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = shot(50f), vertical = shot(24f))) {
        Tick(on, minus = false)
        Column(Modifier.weight(1f).padding(start = shot(40f))) {
            Label(row.song.path.substringAfterLast('/'), size = shotText(38f), bold = true, lines = 2)
            if (!row.sure) Label("Not a sure match: check it", size = shotText(32f), color = Color(0xFFFFB74D))
            TAG_ROWS.forEach { (key, name) ->
                row.new[key]?.let {
                    val old = row.now[key].orEmpty().ifBlank { "(empty)" }
                    Label("$name: $old \u2192 $it", size = shotText(34f), color = Grey, lines = 4)
                }
            }
        }
    }
}
