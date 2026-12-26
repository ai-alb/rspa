package app.rsmusa.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

private val VolumePanel = Color(0xFF282828)

/** Sent by Android's audio service on every change of a volume; not named in the public API. */
private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

/** The phone's media volume, as last seen. */
class Volume(private val audio: AudioManager) {
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    var level by mutableIntStateOf(now())
        private set

    /** The speaker without waves at zero, with one up to half way, with two above. */
    val icon: ImageVector
        get() = when {
            level <= 0 -> Icons.VolumeMute
            level * 2 <= max -> Icons.VolumeDown
            else -> Icons.VolumeUp
        }

    private fun now() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    /** Picks up a change made from elsewhere. */
    fun refresh() {
        level = now()
    }

    fun set(fraction: Float) {
        level = (fraction * max + 0.5f).toInt()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
    }
}

/** The volume, kept up to date while the screen is shown. */
@Composable
fun rememberVolume(): Volume {
    val context = LocalContext.current
    val volume = remember { Volume(context.getSystemService(Context.AUDIO_SERVICE) as AudioManager) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    volume.refresh()
                }
            }
            context.registerReceiver(receiver, IntentFilter(VOLUME_CHANGED), Context.RECEIVER_NOT_EXPORTED)
            try {
                volume.refresh()
                awaitCancellation()
            } finally {
                context.unregisterReceiver(receiver)
            }
        }
    }
    return volume
}

/** The volume card. Closes by itself after a few still seconds with no finger on the slider. */
@Composable
fun VolumeCard(volume: Volume, modifier: Modifier, onClose: () -> Unit) {
    var touched by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }

    fun set(fraction: Float) {
        touched++
        volume.set(fraction)
    }

    // Follows the volume keys while open and on screen, also where no change is announced.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(200)
                volume.refresh()
            }
        }
    }
    // A new level, from the finger or a key, starts the wait again.
    LaunchedEffect(touched, held, volume.level) {
        if (!held) {
            delay(3000)
            onClose()
        }
    }

    val shape = RoundedCornerShape(shot(20f))
    Box(
        modifier
            .size(shot(715f), shot(128f))
            .shadow(shot(24f), shape)
            .background(VolumePanel, shape)
            .border(shot(4f), Color(0xFF555555), shape)
            // A tap on the card itself must not reach the layer that closes it.
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.CenterStart,
    ) {
        val textSize = with(LocalDensity.current) { shot(42f).toSp() }
        IconButton(
            volume.icon,
            "Volume",
            Modifier.offset(x = shot(22f)).size(shot(100f)),
            shot(52f),
            Color.White,
            onClose,
        )
        Label(volume.level.toString(), Modifier.offset(x = shot(143f)), size = textSize)
        Bar(
            fraction = volume.level.toFloat() / volume.max,
            color = Green,
            modifier = Modifier.offset(x = shot(246f)).width(shot(415f)),
            height = shot(120f),
            thickness = shot(5f),
            radius = shot(15.5f),
            track = Color(0xFF555555),
            onChange = ::set,
            grab = true,
            steps = volume.max,
            heldRadius = shot(24f),
            halo = shot(42.5f),
            onHeld = { held = it },
            onDone = ::set,
        )
    }
}
