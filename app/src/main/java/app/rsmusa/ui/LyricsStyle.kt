package app.rsmusa.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/** How the words look: text size 0..2, side 0..2 (left, middle, right), type face. */
data class LyricsStyle(
    val size: Int = 1,
    val align: Int = 1,
    val serif: Boolean = true,
    /** The English line and the word list under each lyric line. */
    val english: Boolean = true,
    val words: Boolean = true,
) {
    /** Text height in pixels of the 1080 px wide reference. */
    val pixels: Float
        get() = when (size) {
            0 -> 46f
            2 -> 78f
            else -> 57f
        }
}

/** The saved look, and how to change it. */
@Composable
fun rememberLyricsStyle(): Pair<LyricsStyle, (LyricsStyle) -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var style by remember {
        mutableStateOf(
            LyricsStyle(
                prefs.getInt("lyrics_size", 1),
                prefs.getInt("lyrics_align", 1),
                prefs.getBoolean("lyrics_serif", true),
                prefs.getBoolean("lyrics_english", true),
                prefs.getBoolean("lyrics_words", true),
            ),
        )
    }
    return style to { new ->
        style = new
        prefs.edit()
            .putInt("lyrics_size", new.size)
            .putInt("lyrics_align", new.align)
            .putBoolean("lyrics_serif", new.serif)
            .putBoolean("lyrics_english", new.english)
            .putBoolean("lyrics_words", new.words)
            .apply()
    }
}

/** The `Lyrics appearance` box; every press shows at once. */
@Composable
fun LyricsStyleBox(style: LyricsStyle, onChange: (LyricsStyle) -> Unit, onClose: () -> Unit) {
    Popup(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(shot(55f))) {
            Label("Lyrics appearance", size = shotText(48f), bold = true)
            Choices {
                listOf(28f, 40f, 54f).forEachIndexed { i, pixels ->
                    Cell(style.size == i, { onChange(style.copy(size = i)) }) { tint ->
                        BasicText("T", style = TextStyle(color = tint, fontSize = shotText(pixels)))
                    }
                }
            }
            Choices {
                listOf(Icons.AlignLeft, Icons.AlignCenter, Icons.AlignRight).forEachIndexed { i, icon ->
                    Cell(style.align == i, { onChange(style.copy(align = i)) }) { tint ->
                        Image(icon, "Align", Modifier.size(shot(54f)), colorFilter = ColorFilter.tint(tint))
                    }
                }
            }
            Choices {
                for (serif in listOf(false, true)) {
                    Cell(style.serif == serif, { onChange(style.copy(serif = serif)) }) { tint ->
                        val face = if (serif) FontFamily.Serif else FontFamily.SansSerif
                        BasicText("Abc", style = TextStyle(color = tint, fontSize = shotText(40f), fontFamily = face))
                    }
                }
            }
            Check(style.english, "English line") { onChange(style.copy(english = !style.english)) }
            Check(style.words, "Word by word") { onChange(style.copy(words = !style.words)) }
            Box(Modifier.fillMaxWidth().padding(top = shot(40f)), contentAlignment = Alignment.CenterEnd) {
                Label("CLOSE", Modifier.clickable(onClick = onClose).padding(shot(20f)), color = Green, size = shotText(36f))
            }
        }
    }
}

@Composable
private fun Choices(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = shot(50f)).height(shot(104f)), content = content)
}

@Composable
private fun RowScope.Cell(
    on: Boolean,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    Box(
        Modifier
            .weight(1f)
            .height(shot(104f))
            .background(if (on) Color(0xFF29332D) else Color.Transparent)
            .border(shot(3f), if (on) Green else Color(0xFF4D4D4D))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(if (on) Green else Grey)
    }
}
