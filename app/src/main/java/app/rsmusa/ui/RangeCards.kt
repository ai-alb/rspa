package app.rsmusa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

private const val DAY_MS = 24L * 60 * 60 * 1000
private val CardEdge = Color(0xFF333333)

/** One time range card; [from] gives the range's first moment, 0 for all time. */
class Range(val name: String, val from: () -> Long)

private fun past(days: Int) = Range(if (days == 1) "Past 1 day" else "Past $days days") {
    System.currentTimeMillis() - days * DAY_MS
}

private fun startOf(day: LocalDate): Long = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** The cards of [kind], all time last; none for the lists that have no cards. */
fun rangesOf(kind: SmartList): List<Range> {
    val all = Range("All time") { 0L }
    return when (kind) {
        SmartList.ADDED, SmartList.PLAYED, SmartList.NEVER ->
            listOf(past(1), past(3), past(7), past(15), past(30), past(60), past(365), all)
        SmartList.MOST -> {
            val month = LocalDate.now().month.getDisplayName(TextStyle.FULL, Locale.getDefault())
            listOf(
                Range("This week") {
                    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
                    startOf(LocalDate.now().with(TemporalAdjusters.previousOrSame(first)))
                },
                Range(month) { startOf(LocalDate.now().withDayOfMonth(1)) },
                all,
            )
        }
        SmartList.ALL, SmartList.FAVORITES -> emptyList()
    }
}

/** A row of cards, scrolled to its end unless [fromStart]. */
@Composable
fun RangeCards(ranges: List<Range>, chosen: Int, fromStart: Boolean, onChoose: (Int) -> Unit) {
    val state = rememberLazyListState(if (fromStart) 0 else ranges.lastIndex)
    LazyRow(
        Modifier.fillMaxWidth().padding(top = shot(9f)).height(shot(229f)),
        state = state,
        contentPadding = PaddingValues(start = shot(38f), end = shot(12f)),
        horizontalArrangement = Arrangement.spacedBy(shot(23f)),
    ) {
        items(ranges.size) { index ->
            val on = index == chosen
            Box(
                Modifier
                    .width(shot(209f))
                    .height(shot(229f))
                    .border(shot(4f), CardEdge, RoundedCornerShape(shot(22f)))
                    .clickable { onChoose(index) },
            ) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = shot(72f)).height(shot(50f))) {
                    Label(
                        ranges[index].name,
                        Modifier.align(Alignment.Center),
                        size = shotText(29f),
                        color = if (on) Color.White else Grey,
                        bold = on,
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = shot(9f))
                        .size(shot(131f), shot(5f))
                        .background(if (on) Green else CardEdge),
                )
            }
        }
    }
}

/** Beside the count of Most played. */
@Composable
fun ArtistsButton(onClick: () -> Unit) {
    Row(
        Modifier
            .padding(end = shot(32f))
            .size(shot(254f), shot(104f))
            .border(shot(3f), RowLine, RoundedCornerShape(shot(10f)))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Icons.Person, null, Modifier.size(shot(40f)), colorFilter = ColorFilter.tint(Grey))
        Label("Artists", Modifier.padding(start = shot(24f)), size = shotText(34f), color = Grey, bold = true)
    }
}

/** The two share buttons floating over the end of Most played. */
@Composable
fun ShareButtons(modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.padding(start = shot(42f), bottom = shot(36f)),
        horizontalArrangement = Arrangement.spacedBy(shot(42f)),
    ) {
        ShareButton("All time", 301f, Color.White, onClick)
        ShareButton(LocalDate.now().year.toString(), 246f, Green, onClick)
    }
}

@Composable
private fun ShareButton(name: String, width: Float, back: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .size(shot(width), shot(95f))
            .background(back, RoundedCornerShape(shot(10f)))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(Icons.Share, "Share", Modifier.size(shot(44f)), colorFilter = ColorFilter.tint(Color.Black))
        Label(name, Modifier.padding(start = shot(24f)), size = shotText(36f), color = Color.Black, bold = true)
    }
}
