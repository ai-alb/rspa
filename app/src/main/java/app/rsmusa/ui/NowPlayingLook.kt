package app.rsmusa.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt

/** The strongest background setting. */
internal const val MAX_BLUR = 3

/** What the "Now playing" tab shows under the cover, as chosen in the settings. Saved. */
object NowPlayingLook {
    /** One switch; [start] is how it stands until it is changed. */
    class Option(private val key: String, val title: String, private val start: Boolean) {
        private val state: MutableState<Boolean> = mutableStateOf(start)
        val on: Boolean get() = state.value

        fun load(prefs: SharedPreferences) {
            state.value = prefs.getBoolean(key, start)
        }

        fun use(value: Boolean) {
            state.value = value
            prefs.edit().putBoolean(key, value).apply()
        }
    }

    val artist = Option("artist", "Artist name", true)
    val album = Option("album", "Album name", true)
    val icons = Option("icons", "Icons before album and artist name", false)
    val centred = Option("centred", "Center aligned song info", true)
    val scrolling = Option("scrolling", "Scrolling text", true)

    val remaining = Option("remaining", "Show remaining time instead of current time", false)
    val swipe = Option("swipe", "Swipe up / down for next / previous song", true)
    val screenTab = Option("screen_tab", "Keep screen on in \u2018Now playing\u2019 tab", false)
    val screenLyrics = Option("screen_lyrics", "Keep screen on while lyrics are shown", true)

    private val blurState = mutableStateOf(MAX_BLUR)

    /** How strongly the blurred cover shows behind the tab, 0 (black) to [MAX_BLUR]. */
    val blur: Int get() = blurState.value

    fun useBlur(level: Int) {
        if (level == blurState.value) return
        blurState.value = level
        prefs.edit().putInt("blur", level).apply()
    }

    val thumbOnly = Option(
        "thumb_only",
        "Prevent accidental touch on seekbar, allow touch on its knob (thumb) only.",
        false,
    )

    /** The first rows of the settings page: how the tab behaves. */
    val behaviour = listOf(remaining, swipe)

    /** The rows under the blur slider. */
    val screen = listOf(screenTab, screenLyrics)

    /** In the order of the settings page. */
    val options = listOf(artist, album, icons, centred, scrolling, thumbOnly)

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("now_playing", Context.MODE_PRIVATE)
        for (option in behaviour + screen + options) option.load(prefs)
        blurState.value = prefs.getInt("blur", MAX_BLUR).coerceIn(0, MAX_BLUR)
    }
}

/** The slider for the strength of the "Now playing" background. */
@Composable
internal fun BlurRow() {
    Column(Modifier.fillMaxWidth().padding(start = shot(192f), end = shot(54f), top = shot(30f))) {
        Label("Blurred background", size = shotText(42f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bar(
                fraction = NowPlayingLook.blur / MAX_BLUR.toFloat(),
                color = Green,
                modifier = Modifier.weight(1f).padding(end = shot(60f)),
                grab = true,
                steps = MAX_BLUR,
                onChange = { NowPlayingLook.useBlur((it * MAX_BLUR).roundToInt()) },
            ) { NowPlayingLook.useBlur((it * MAX_BLUR).roundToInt()) }
            Label("${NowPlayingLook.blur}x", size = shotText(34f), color = Grey)
        }
    }
}
