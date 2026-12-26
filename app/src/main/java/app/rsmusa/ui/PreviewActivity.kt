package app.rsmusa.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.rsmusa.R
import app.rsmusa.data.Library
import app.rsmusa.data.Outside
import app.rsmusa.data.Song
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext

/** "Open with" from a file manager: a box over it that plays the one file. */
class PreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        val uri = intent.data
        // Files only: nothing is fetched from the network for another app.
        if (uri == null || uri.scheme != "content" && uri.scheme != "file") {
            finish()
            return
        }
        // For a file that has only just arrived, and so that there is a library to look in at all.
        if (Environment.isExternalStorageManager()) Library.rescan(onOpen = true)
        // Whether the queue was playing, to carry on with it once the box is closed.
        val resume = Playback.state.value.playing
        setContent {
            CompositionLocalProvider(LocalIndication provides GreenPress) {
                OutsideBox(
                    uri,
                    onClose = {
                        if (resume && !Playback.state.value.playing) Playback.toggle()
                        finish()
                    },
                    onOpen = ::openApp,
                )
            }
        }
    }

    private fun openApp(song: Song) {
        Playback.show(song.id)
        ShowPlayer.asked = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}

/** What is known of the file. [song] is null if the library does not have it. */
private class Found(val song: Song?, val tags: Outside.Tags?, val picture: Bitmap?)

@Composable
private fun OutsideBox(uri: Uri, onClose: () -> Unit, onOpen: (Song) -> Unit) {
    val context = LocalContext.current
    val player = rememberPreviewPlayer(uri, uri.toString(), onClose)
    // Leaving ends the preview; the queue stays paused.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { (context as? ComponentActivity)?.finish() }
    val found by produceState<Found?>(null, uri) {
        val app = context.applicationContext
        // Looked up again when the scan brings changes.
        Library.songs.filterNotNull().collect { songs ->
            value = withContext(Dispatchers.IO) {
                val song = Outside.find(app, uri, songs)
                if (song != null) {
                    Found(song, null, null)
                } else {
                    val tags = Outside.tags(app, uri)
                    Found(null, tags, tags.picture?.let(::small))
                }
            }
        }
    }
    val song = found?.song
    val tags = found?.tags
    val art = if (song != null) rememberPreviewCover(song) else found?.picture

    Popup(onClose) {
        PreviewHead(onClose) {
            AppIcon()
            Label("rsmusa", Modifier.padding(start = shot(32f)), size = shotText(48f), medium = true)
        }
        PreviewSong(
            art,
            song?.title ?: tags?.title.orEmpty(),
            song?.artist ?: tags?.artist.orEmpty(),
            song?.album ?: tags?.album.orEmpty(),
        )
        PreviewSeek(player, song?.durationMs ?: tags?.durationMs ?: 0L)
        Label(
            uri.toString(),
            Modifier.padding(horizontal = shot(40f), vertical = shot(20f)),
            size = shotText(36f),
            color = Grey,
            overflow = TextOverflow.Clip,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(shot(127f))
                .clickable {
                    if (song != null) {
                        onOpen(song)
                    } else if (found != null) {
                        Toast.makeText(context, "This file is not in the library", Toast.LENGTH_SHORT).show()
                    }
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(Icons.OpenNew, null, Modifier.size(shot(46f)), colorFilter = ColorFilter.tint(Color.White))
            Label("Open in main app", Modifier.padding(start = shot(32f)), size = shotText(38f))
        }
    }
}

/** The launcher icon as a circle. Only the middle two thirds of its drawing are meant to show. */
@Composable
private fun AppIcon() {
    Box(
        Modifier.size(shot(80f)).clip(CircleShape).background(colorResource(R.color.launcher_green)),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_front), null, Modifier.requiredSize(shot(120f)))
    }
}

/** A file's own cover, shrunk on the way in. */
private fun small(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SMALL_SIDE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

private const val SMALL_SIDE = 256
