package app.rsmusa.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import app.rsmusa.data.TagRules

const val MERGE_TITLE = "Album merge strategy"
private const val MERGE_ABOUT = "Consider 2 albums as equal, if all the selected parameters are same:"
private const val NAME = "Album name"

private val EXTRAS = listOf(
    TagRules.SAME_ALBUM_ARTIST to "Album-Artist",
    TagRules.SAME_COMPOSER to "Composer",
    TagRules.SAME_YEAR to "Year",
)

/** What the row of the settings shows under its title. */
fun mergeValue(): String {
    val chosen = EXTRAS.filter { TagRules.albumMerge and it.first != 0 }.map { it.second }
    return "$MERGE_ABOUT\n" + (listOf(NAME) + chosen).joinToString(", ")
}

/** Which tags, besides the name, two albums must share to be shown as one. */
@Composable
fun AlbumMergeBox(onClose: () -> Unit) {
    var bits by remember { mutableIntStateOf(TagRules.albumMerge) }
    Popup(onClose) {
        Label(
            MERGE_TITLE,
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(52f),
            bold = true,
        )
        Label(MERGE_ABOUT, Modifier.padding(horizontal = shot(63f)), size = shotText(40f), lines = 3)
        // The name always counts.
        Box(Modifier.alpha(0.4f)) { Check(true, NAME) {} }
        for ((bit, name) in EXTRAS) {
            Check(bits and bit != 0, name) { bits = bits xor bit }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("CANCEL", onClose)
            BoxButton("OK") {
                TagRules.useAlbumMerge(bits)
                onClose()
            }
        }
    }
}
