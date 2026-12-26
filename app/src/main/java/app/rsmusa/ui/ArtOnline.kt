package app.rsmusa.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import app.rsmusa.data.ArtFound
import app.rsmusa.data.ArtSite
import app.rsmusa.data.OnlineArt
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** A box that looks for a cover for [song] online; [onPick] gets the chosen picture. */
@Composable
fun ArtOnline(song: Song, onClose: () -> Unit, onPick: (PickedCover) -> Unit) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    fun known(value: String) = value.takeIf { it != "<unknown>" }.orEmpty()
    val artist = rememberTextFieldState(known(song.albumArtist).ifEmpty { known(song.artist) })
    val album = rememberTextFieldState(known(song.album).ifEmpty { song.title })
    var asked by remember { mutableIntStateOf(0) }
    var found by remember { mutableStateOf(emptyList<ArtFound>()) }
    var problems by remember { mutableStateOf(emptyList<String>()) }
    var waiting by remember { mutableIntStateOf(0) }
    var taking by remember { mutableStateOf(false) }

    // Each site adds its covers as it answers. A new search drops the one before.
    LaunchedEffect(asked) {
        val by = artist.text.toString().trim()
        val name = album.text.toString().trim()
        found = emptyList()
        problems = emptyList()
        waiting = 0
        if (by.isEmpty() && name.isEmpty()) return@LaunchedEffect
        waiting = ArtSite.entries.size
        ArtSite.entries.forEach { site ->
            launch {
                val answer = runInterruptible(Dispatchers.IO) { OnlineArt.search(site, by, name) }
                found = (found + answer.found).distinctBy { it.small }
                answer.problem?.let { problems = problems + it }
                waiting--
            }
        }
    }

    fun take(cover: ArtFound) {
        if (taking) return
        taking = true
        scope.launch {
            val picture = withContext(Dispatchers.IO) {
                cover.full.firstNotNullOfOrNull { address -> OnlineArt.picture(address)?.let { picked(it) } }
            }
            taking = false
            if (picture == null) {
                Toast.makeText(app, "This picture cannot be used", Toast.LENGTH_SHORT).show()
            } else {
                onPick(picture)
            }
        }
    }

    Popup(onClose) {
        Label(
            "Find album art",
            Modifier.padding(start = shot(50f), top = shot(40f), bottom = shot(30f)),
            size = shotText(48f),
            color = Green,
        )
        ArtWords("Artist", artist) { asked++ }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ArtWords("Album", album) { asked++ } }
            Box(
                Modifier.size(shot(110f)).clickable(onClickLabel = "Search") { asked++ },
                contentAlignment = Alignment.Center,
            ) {
                Image(Icons.Search, "Search", Modifier.size(shot(52f)), colorFilter = ColorFilter.tint(Green))
            }
        }
        val said = when {
            taking -> "Downloading\u2026"
            waiting > 0 -> "Searching\u2026"
            found.isEmpty() -> "Nothing found"
            else -> null
        }
        if (said != null) {
            Label(said, Modifier.padding(horizontal = shot(50f), vertical = shot(24f)), size = shotText(38f), color = Grey)
        }
        problems.forEach {
            Label(it, Modifier.padding(horizontal = shot(50f)), size = shotText(32f), color = Grey, lines = 2)
        }
        LazyVerticalGrid(
            GridCells.Fixed(3),
            Modifier.weight(1f, fill = false).fillMaxWidth(),
            contentPadding = PaddingValues(shot(30f)),
            horizontalArrangement = Arrangement.spacedBy(shot(20f)),
            verticalArrangement = Arrangement.spacedBy(shot(20f)),
        ) {
            items(found, key = { it.small }) { cover -> ArtTile(cover) { take(cover) } }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CLOSE", onClose)
        }
    }
}

@Composable
internal fun ArtWords(hint: String, words: TextFieldState, onSearch: () -> Unit) {
    BasicTextField(
        state = words,
        decorator = { field ->
            Box {
                if (words.text.isEmpty()) Label(hint, color = Grey, size = shotText(40f))
                field()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = shot(40f), vertical = shot(10f))
            .border(shot(3f), Color(0xFF5E5E5E), RoundedCornerShape(shot(14f)))
            .padding(horizontal = shot(30f), vertical = shot(20f)),
        textStyle = TextStyle(color = Color.White, fontSize = shotText(40f)),
        cursorBrush = SolidColor(Green),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { onSearch() },
    )
}

/** A cover with where it came from. One that does not load cannot be picked. */
@Composable
private fun ArtTile(cover: ArtFound, onClick: () -> Unit) {
    var failed by remember(cover.small) { mutableStateOf(false) }
    val small by produceState<ImageBitmap?>(null, cover.small) {
        value = withContext(Dispatchers.IO) {
            OnlineArt.picture(cover.small)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
        failed = value == null
    }
    Column(Modifier.clickable(enabled = small != null, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            val picture = small
            if (picture != null) {
                Image(picture, cover.album, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Label(if (failed) "No picture" else "\u2026", size = shotText(32f), color = Grey)
            }
        }
        Label(cover.album, size = shotText(30f), lines = 1)
        Label(
            listOf(cover.source, cover.year).filter { it.isNotEmpty() }.joinToString(" \u00b7 "),
            size = shotText(28f),
            color = Grey,
        )
    }
}
