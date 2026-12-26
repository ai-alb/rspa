package app.rsmusa.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import app.rsmusa.data.ArtSite
import app.rsmusa.data.OnlineTags
import app.rsmusa.data.TagAnswer
import app.rsmusa.data.TagFound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/**
 * A box that looks for a song's tags online. Nothing is asked before a site is pressed, and only
 * that site is told the artist and title. [onPick] gets the chosen song.
 */
@Composable
fun TagsOnline(startArtist: String, startTitle: String, onClose: () -> Unit, onPick: (TagFound) -> Unit) {
    val scope = rememberCoroutineScope()
    val artist = rememberTextFieldState(startArtist)
    val title = rememberTextFieldState(startTitle)
    var chosen by remember { mutableStateOf<ArtSite?>(null) }
    var busy by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<TagAnswer?>(null) }

    // One request at a time, as the sites ask.
    fun run(site: ArtSite) {
        val by = artist.text.toString().trim()
        val name = title.text.toString().trim()
        if (busy || (by.isEmpty() && name.isEmpty())) return
        chosen = site
        busy = true
        scope.launch {
            answer = runInterruptible(Dispatchers.IO) { OnlineTags.search(site, by, name) }
            busy = false
        }
    }

    Popup(onClose) {
        Label(
            "Find tags online",
            Modifier.padding(start = shot(50f), top = shot(40f), bottom = shot(30f)),
            size = shotText(48f),
            color = Green,
        )
        ArtWords("Artist", artist) { chosen?.let(::run) }
        ArtWords("Title", title) { chosen?.let(::run) }
        Row(
            Modifier.fillMaxWidth().padding(vertical = shot(20f)),
            horizontalArrangement = Arrangement.spacedBy(shot(12f), Alignment.CenterHorizontally),
        ) {
            ArtSite.entries.forEach { site ->
                val on = site == chosen
                Box(
                    Modifier
                        .clip(CircleShape)
                        .border(shot(3f), if (on) Green else Color(0xFF808080), CircleShape)
                        .clickable { run(site) }
                        .padding(horizontal = shot(18f), vertical = shot(18f)),
                ) {
                    Label(site.label, size = shotText(30f), color = if (on) Green else Grey)
                }
            }
        }
        val shown = answer
        val said = when {
            busy -> "Searching\u2026"
            shown == null -> "Press a site to search it"
            shown.found.isEmpty() -> shown.problem ?: "Nothing found"
            else -> null
        }
        if (said != null) {
            Label(
                said,
                Modifier.padding(horizontal = shot(50f), vertical = shot(24f)),
                size = shotText(38f),
                color = Grey,
                lines = 3,
            )
        } else if (shown != null) {
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(shown.found) { song -> TagRow(song) { onPick(song) } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CLOSE", onClose)
        }
    }
}

@Composable
private fun TagRow(song: TagFound, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = shot(50f), vertical = shot(20f)),
    ) {
        Label(song.title, size = shotText(40f), bold = true)
        Label(song.artist, size = shotText(34f), color = Grey)
        val track = if (song.track.isEmpty()) "" else "Track ${song.track}"
        Label(
            listOf(song.album, song.year, track).filter { it.isNotEmpty() }.joinToString(" \u00b7 "),
            size = shotText(34f),
            color = Grey,
            lines = 2,
        )
    }
}
