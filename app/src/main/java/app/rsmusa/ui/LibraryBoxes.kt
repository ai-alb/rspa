package app.rsmusa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

private const val TYPES = "3gp, aac, amr, flac, m4a, m4b, mka, mkv, mp3, mp4, oga, ogg, opus, ts, wav, webm"

/** The file types the player can play. */
@Composable
fun FileTypesBox(onClose: () -> Unit) {
    Popup(onClose) {
        InfoTitle("Supported file types")
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = shot(63f))) {
            Label(TYPES, size = shotText(40f), lines = 8)
            Label(
                "What is inside a file also counts: some, such as ALAC in m4a, need a decoder from the phone.",
                Modifier.padding(top = shot(30f)),
                size = shotText(34f),
                color = Grey,
                lines = 5,
            )
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("OK", onClose)
        }
    }
}

/** The phone's storages and how full each is. */
@Composable
fun StoragesBox(onClose: () -> Unit) {
    val context = LocalContext.current
    val all = remember { storages(context) }
    Popup(onClose) {
        InfoTitle("Storage Devices")
        for (storage in all) {
            val total = remember(storage) { storage.top.totalSpace }
            val used = remember(storage) { total - storage.top.usableSpace }
            Column(Modifier.fillMaxWidth().padding(horizontal = shot(63f), vertical = shot(24f))) {
                Label(storage.name, size = shotText(42f))
                Label("${gigabytes(used)} / ${gigabytes(total)}", size = shotText(34f), color = Grey)
                Box(Modifier.padding(top = shot(12f)).fillMaxWidth().height(shot(10f)).background(Edge)) {
                    val part = if (total > 0) used.toFloat() / total else 0f
                    Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(Green))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CLOSE", onClose)
        }
    }
}

@Composable
private fun InfoTitle(text: String) {
    Label(
        text,
        Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
        size = shotText(52f),
        bold = true,
    )
}

private fun gigabytes(bytes: Long): String = String.format(Locale.US, "%.1f GB", bytes / 1e9)
