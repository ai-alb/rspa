package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import app.rsmusa.play.EndRules
import app.rsmusa.play.QueueEnd
import app.rsmusa.play.SongEnd

private val PanelFill = Color(0xFF222222)
private val Line = Color(0xFF4A4A4A)
private val Ring = Color(0xFF8C8C8C)

fun songIcon(rule: SongEnd): ImageVector = when (rule) {
    SongEnd.STOP -> Icons.StopAfterSong
    SongEnd.PAUSE_NEXT -> Icons.PauseNext
    SongEnd.NEXT -> Icons.PlayNext
    SongEnd.ONE -> Icons.RepeatOne
}

fun queueIcon(rule: QueueEnd): ImageVector = when (rule) {
    QueueEnd.STOP -> Icons.StopAfterQueue
    QueueEnd.NEXT_QUEUE -> Icons.NextQueue
    QueueEnd.REPEAT -> Icons.RepeatQueue
}

/** The repeat choices, over the player. A choice applies at once. */
@Composable
fun RepeatPanel(rules: EndRules, onChange: (EndRules) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(shot(28f))
            Column(
                Modifier
                    .width(shot(940f))
                    .clip(shape)
                    .background(PanelFill)
                    // A tap on the panel itself must not close it.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(shot(22f)))
                    if (rules.advanced) Advanced(rules, onChange) else Simple(rules, onChange)
                    Spacer(Modifier.height(shot(14f)))
                }
                Divider()
                Row(
                    Modifier.fillMaxWidth().padding(shot(22f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Choice("Simple", !rules.advanced, shot(196f)) { onChange(rules.copy(advanced = false)) }
                    Choice("Advanced", rules.advanced, shot(241f)) { onChange(rules.copy(advanced = true)) }
                    Spacer(Modifier.weight(1f))
                    Done(onClose)
                }
            }
        }
    }
}

@Composable
private fun Simple(rules: EndRules, onChange: (EndRules) -> Unit) {
    val next = rules.songEnd == SongEnd.NEXT
    Option(next && rules.queueEnd == QueueEnd.STOP, Icons.PlayNext, "Play next song") {
        onChange(rules.copy(songEnd = SongEnd.NEXT, queueEnd = QueueEnd.STOP))
    }
    Option(next && rules.queueEnd == QueueEnd.REPEAT, Icons.RepeatQueue, "Repeat the same queue") {
        onChange(rules.copy(songEnd = SongEnd.NEXT, queueEnd = QueueEnd.REPEAT))
    }
    Option(rules.songEnd == SongEnd.ONE, Icons.RepeatOne, "Repeat the same song") {
        onChange(rules.copy(songEnd = SongEnd.ONE, queueEnd = QueueEnd.STOP))
    }
}

@Composable
private fun Advanced(rules: EndRules, onChange: (EndRules) -> Unit) {
    Heading("When a song ends\u2026")
    val songs = listOf(
        SongEnd.STOP to "Just stop there",
        SongEnd.PAUSE_NEXT to "Load next song and Pause",
        SongEnd.NEXT to "Play next song",
        SongEnd.ONE to "Repeat the same song",
    )
    for ((rule, text) in songs) {
        Option(rules.songEnd == rule, songIcon(rule), text) { onChange(rules.copy(songEnd = rule)) }
    }
    Spacer(Modifier.height(shot(14f)))
    Divider()
    Spacer(Modifier.height(shot(22f)))
    Heading("When current queue ends\u2026")
    Check(rules.toFirst, "Set current song = First song") { onChange(rules.copy(toFirst = !rules.toFirst)) }
    Check(rules.reshuffle, "Re-shuffle the queue (if shuffle mode is on)") {
        onChange(rules.copy(reshuffle = !rules.reshuffle))
    }
    Label(
        "And then\u2026",
        Modifier.padding(start = shot(63f), top = shot(12f), bottom = shot(6f)),
        size = shotText(40f),
    )
    QueueOption(rules, QueueEnd.STOP, "Just stop there", onChange)
    QueueOption(rules, QueueEnd.NEXT_QUEUE, "Jump to next queue", onChange)
    if (rules.queueEnd == QueueEnd.NEXT_QUEUE) {
        Check(rules.resumeNext, "Resume the next queue from its last position", indent = 94f) {
            onChange(rules.copy(resumeNext = !rules.resumeNext))
        }
        Check(rules.wrapQueues, "When last queue ends, jump to first queue and vise versa", indent = 94f) {
            onChange(rules.copy(wrapQueues = !rules.wrapQueues))
        }
    }
    QueueOption(rules, QueueEnd.REPEAT, "Repeat the same queue", onChange)
}

@Composable
private fun QueueOption(rules: EndRules, rule: QueueEnd, text: String, onChange: (EndRules) -> Unit) {
    Option(rules.queueEnd == rule, queueIcon(rule), text) { onChange(rules.copy(queueEnd = rule)) }
}

@Composable
private fun Heading(text: String) {
    Label(
        text,
        Modifier.padding(start = shot(54f), top = shot(24f), bottom = shot(20f)),
        size = shotText(48f),
        color = Green,
    )
}

/** A radio row: circle, icon, words. */
@Composable
private fun Option(on: Boolean, icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(shot(126f)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(shot(80f)))
        Canvas(Modifier.size(shot(52f))) {
            val stroke = size.width * 0.11f
            val color = if (on) Green else Ring
            drawCircle(color, (size.width - stroke) / 2, style = Stroke(stroke))
            if (on) drawCircle(color, size.width * 0.27f)
        }
        Spacer(Modifier.width(shot(41f)))
        Image(icon, null, Modifier.size(shot(60f)), colorFilter = ColorFilter.tint(Grey))
        Spacer(Modifier.width(shot(40f)))
        Label(text, size = shotText(40f), color = Grey)
    }
}

@Composable
private fun Check(on: Boolean, text: String, indent: Float = 0f, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = shot(126f)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(shot(82f + indent)))
        Canvas(Modifier.size(shot(48f))) {
            val corner = CornerRadius(size.width * 0.1f)
            if (on) {
                drawRoundRect(Green, cornerRadius = corner)
                drawPath(tick(size.width), PanelFill, style = Stroke(size.width * 0.13f))
            } else {
                drawRoundRect(Ring, cornerRadius = corner, style = Stroke(size.width * 0.11f))
            }
        }
        Spacer(Modifier.width(shot(40f)))
        Label(text, Modifier.weight(1f).padding(end = shot(40f)), size = shotText(40f), color = Grey, lines = 2)
    }
}

private fun tick(side: Float) = Path().apply {
    moveTo(side * 0.18f, side * 0.52f)
    lineTo(side * 0.41f, side * 0.74f)
    lineTo(side * 0.83f, side * 0.28f)
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(shot(3f)).background(Line))
}

/** One of the two list buttons; the chosen one is highlighted. */
@Composable
private fun Choice(text: String, on: Boolean, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(shot(14f))
    Box(
        Modifier
            .size(width, shot(96f))
            .background(if (on) Color(0xFF29332D) else Color.Transparent, shape)
            .border(shot(3f), if (on) Green else Line, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, size = shotText(34f), color = if (on) Green else Grey, bold = true)
    }
}

@Composable
private fun Done(onClick: () -> Unit) {
    val shape = RoundedCornerShape(shot(14f))
    Box(
        Modifier
            .size(shot(156f), shot(96f))
            .border(shot(3f), Line, shape)
            .clickable(onClickLabel = "Done", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(shot(52f))) {
            drawPath(tick(size.width), Green, style = Stroke(size.width * 0.13f, cap = StrokeCap.Square))
        }
    }
}
