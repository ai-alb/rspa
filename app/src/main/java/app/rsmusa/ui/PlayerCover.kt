package app.rsmusa.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.rsmusa.data.Song
import app.rsmusa.play.Playback

/** What a tap on the player's cover may do. The saved value is the name. */
private enum class ArtTap(val words: String) {
    NOTHING("Do nothing"),
    LYRICS("Show lyrics"),
    VIEW("View album art"),
    PLAY("Play or Pause"),
}

private const val KEY = "art_tap"

// Measured on screen recordings of the screenshot app.
private const val PAUSED_SCALE = 0.975f
private const val GROW_MS = 100

/** A press on the player's cover: which box or view it has opened. */
class CoverPresses(private val context: Context) {
    private val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private var chosen by mutableStateOf(
        ArtTap.entries.firstOrNull { it.name == prefs.getString(KEY, null) } ?: ArtTap.LYRICS,
    )
    private var held by mutableStateOf<Song?>(null)
    private var choosing by mutableStateOf(false)
    private var viewing by mutableStateOf<Song?>(null)

    fun tap(song: Song?, onLyrics: () -> Unit) {
        when (chosen) {
            ArtTap.NOTHING -> Unit
            ArtTap.LYRICS -> onLyrics()
            ArtTap.VIEW -> viewing = song
            ArtTap.PLAY -> Playback.toggle()
        }
    }

    fun hold(song: Song?) {
        held = song
    }

    private fun choose(tap: ArtTap) {
        chosen = tap
        prefs.edit().putString(KEY, tap.name).apply()
        choosing = false
    }

    /** Whatever is open, drawn over the whole player. */
    @Composable
    fun Boxes() {
        held?.let { song ->
            Popup({ held = null }) {
                Spacer(Modifier.height(shot(22f)))
                TapLine("View album art") {
                    held = null
                    viewing = song
                }
                TapLine("Change album art") {
                    held = null
                    ToEdit.ask(song, changeArt = true)
                }
                TapLine("When I tap on Album Art\u2026") {
                    held = null
                    choosing = true
                }
                Spacer(Modifier.height(shot(22f)))
            }
        }
        if (choosing) {
            Popup({ choosing = false }) {
                Label(
                    "When I tap on Album Art\u2026",
                    Modifier.padding(start = shot(63f), top = shot(70f), bottom = shot(30f)),
                    size = shotText(52f),
                    bold = true,
                )
                for (tap in ArtTap.entries) TapChoice(tap.words, tap == chosen) { choose(tap) }
                Row(Modifier.fillMaxWidth().padding(top = shot(40f), bottom = shot(20f))) {
                    BoxButton("RESET") { choose(ArtTap.LYRICS) }
                    Spacer(Modifier.weight(1f))
                    BoxButton("CANCEL") { choosing = false }
                }
            }
        }
        viewing?.let { song ->
            Box(Modifier.fillMaxSize().noSwipe()) { WholeCover(song) { viewing = null } }
        }
    }
}

@Composable
fun rememberCoverPresses(): CoverPresses {
    val context = LocalContext.current
    return remember { CoverPresses(context) }
}

@Composable
private fun TapLine(words: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(shot(126f)).clickable(onClick = onClick).padding(start = shot(63f)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Label(words, size = shotText(42f))
    }
}

/** One line with a round mark, filled when it is the chosen one. */
@Composable
private fun TapChoice(words: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(shot(128f)).clickable(onClick = onClick).padding(start = shot(79f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(shot(52f)).border(shot(6f), if (on) Green else Grey, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (on) Box(Modifier.size(shot(26f)).background(Green, CircleShape))
        }
        Label(words, Modifier.padding(start = shot(74f)), size = shotText(42f))
    }
}

@Composable
fun Cover(
    cover: Bitmap?,
    missing: Boolean,
    playing: Boolean,
    visible: Boolean,
    onHold: () -> Unit,
    onClick: () -> Unit,
) {
    // A playing song's cover is a little larger than a paused one's.
    val grow by animateFloatAsState(if (playing) 1f else PAUSED_SCALE, tween(GROW_MS), label = "cover")
    Box(
        Modifier
            .padding(horizontal = shot(54f))
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = grow
                scaleY = grow
                alpha = if (visible) 1f else 0f
            }
            .background(Panel)
            .combinedClickable(onClick = onClick, onLongClick = onHold),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(
                cover.asImageBitmap(),
                "Album art",
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else if (missing) {
            NoArt()
        }
    }
}
