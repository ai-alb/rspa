package app.rsmusa.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.ArtSite
import app.rsmusa.data.Library
import app.rsmusa.data.OnlineTags
import app.rsmusa.data.Song
import app.rsmusa.data.TagMatch
import app.rsmusa.data.TagWriter
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One file that would change: what it has, what it would get, and whether the match is a sure one. */
private class TagChange(val song: Song, val now: Map<String, String>, val new: Map<String, String>, val sure: Boolean)

/** After this many failures in a row the site is taken to be unreachable or refusing. */
private const val GIVE_UP = 3

private val TAG_ROWS = listOf("TITLE" to "Title", "ARTIST" to "Artist", "ALBUM" to "Album", "DATE" to "Year", "TRACKNUMBER" to "Track")

/** The sites limit how often they are asked. */
private fun pause(site: ArtSite): Long = when (site) {
    ArtSite.MUSICBRAINZ -> 1100L
    ArtSite.ITUNES -> 3100L
    ArtSite.DEEZER, ArtSite.NETEASE -> 250L
}

/**
 * Looks up the tags of many songs, one after the other, at the site pressed, and lists what would
 * change. Sure matches start ticked. Only ticked songs are written, after "YES".
 */
@Composable
fun BatchTagsOnline(songs: List<Song>, onClose: () -> Unit) {
    val app = LocalContext.current.applicationContext
    var site by remember { mutableStateOf<ArtSite?>(null) }
    var run by remember { mutableIntStateOf(0) }
    var done by remember { mutableIntStateOf(0) }
    var skipped by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val rows = remember { mutableStateListOf<TagChange>() }
    val ticked = remember { mutableStateListOf<Long>() }
    val wanted = remember(songs) { songs.distinctBy { it.id } }

    // Another press drops the search before.
    LaunchedEffect(run) {
        val at = site ?: return@LaunchedEffect
        rows.clear()
        ticked.clear()
        done = 0
        skipped = 0
        problem = null
        searching = true
        var failures = 0
        for (song in wanted) {
            val tags = withContext(Dispatchers.IO) { TagWriter.read(song.path) }
            val title = tags?.get("TITLE").orEmpty().ifBlank { song.title }
            val artist = tags?.get("ARTIST").orEmpty()
            if (tags == null) {
                skipped++
            } else {
                val answer = withContext(Dispatchers.IO) { OnlineTags.search(at, artist, title) }
                if (answer.problem == null) {
                    failures = 0
                    val pick = TagMatch.best(answer.found, artist, title, tags["ALBUM"].orEmpty())
                    val new = pick?.let { TagMatch.changes(tags, it.song) }.orEmpty()
                    if (pick == null || new.isEmpty()) {
                        skipped++
                    } else {
                        rows.add(TagChange(song, tags, new, pick.sure))
                        if (pick.sure) ticked.add(song.id)
                    }
                } else {
                    failures++
                    skipped++
                    problem = answer.problem
                }
            }
            done++
            if (failures >= GIVE_UP) break
            if (tags != null) delay(pause(at))
        }
        searching = false
    }

    fun write() {
        val changes = rows.filter { it.song.id in ticked }.associate { it.song.id to it.new }
        if (changes.isEmpty()) {
            Toast.makeText(app, "Nothing is ticked", Toast.LENGTH_SHORT).show()
            return
        }
        ToConfirm.ask("Write the found tags to ${changes.size} files?") {
            val chosen = wanted.filter { it.id in changes }
            ToEdit.done()
            // The playing song pauses while the files are written.
            var held: Long? = null
            for (song in chosen) {
                if (Playback.hold(song.id)) {
                    held = song.id
                    break
                }
            }
            val current = held ?: Playback.state.value.song?.id
            Library.retagEach(chosen, changes) { written, failed ->
                if (current != null) Playback.reread(current, held != null)
                val notDone = chosen.size - written - failed
                val said = buildString {
                    append(if (failed == 0 && notDone == 0) "Done" else "$written saved")
                    if (failed > 0) append(", $failed not saved")
                    if (notDone > 0) append(", $notDone not started")
                }
                Toast.makeText(app, said, Toast.LENGTH_LONG).show()
            }
        }
    }

    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Color.Black).noSwipe().pointerInput(Unit) { detectTapGestures {} }) {
        Box(Modifier.fillMaxWidth().background(EditorHead).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(shot(145f)), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(shot(24f)))
                HeadButton(Icons.Back, "Back", Grey, onClose)
                Spacer(Modifier.width(shot(66f)))
                Label("Find tags online", Modifier.weight(1f), size = shotText(52f), medium = true)
                HeadButton(Icons.Check, "Save", Green, ::write)
                Spacer(Modifier.width(shot(14f)))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = shot(25f)),
            horizontalArrangement = Arrangement.spacedBy(shot(16f), Alignment.CenterHorizontally),
        ) {
            ArtSite.entries.forEach { each ->
                val on = each == site
                Box(
                    Modifier
                        .clip(CircleShape)
                        .border(shot(3f), if (on) Green else Color(0xFF808080), CircleShape)
                        .clickable {
                            site = each
                            run++
                        }
                        .padding(horizontal = shot(22f), vertical = shot(18f)),
                ) {
                    Label(each.label, size = shotText(32f), color = if (on) Green else Grey)
                }
            }
        }
        val said = when {
            site == null -> "Press a site to search it for ${wanted.size} songs. Only artist and title are sent."
            searching -> "Searching\u2026 $done / ${wanted.size}"
            else -> "${rows.size} to change, $skipped left as they are"
        }
        Label(said, Modifier.padding(horizontal = shot(50f)), size = shotText(36f), color = Grey, lines = 3)
        problem?.let {
            Label(it, Modifier.padding(horizontal = shot(50f), vertical = shot(10f)), size = shotText(32f), color = Grey, lines = 2)
        }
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
