package app.rsmusa.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.ArtSite
import app.rsmusa.data.OnlineTags
import app.rsmusa.data.Song
import app.rsmusa.data.TagMatch
import app.rsmusa.data.TagWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** After this many failures in a row the site is taken to be unreachable or refusing. */
private const val GIVE_UP = 3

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
                val answer = runInterruptible(Dispatchers.IO) { OnlineTags.search(at, artist, title) }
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

    TagReview("Find tags online", rows, ticked, { writeTicked(app, rows, ticked) }, onClose) {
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
    }
}
