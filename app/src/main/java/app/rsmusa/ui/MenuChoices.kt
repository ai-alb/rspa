package app.rsmusa.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf

internal const val FAVOURITE = "Add/Remove favorite"
private const val SHARE = "Share"
private const val SHUFFLE = "Advanced shuffle"
private const val TAGS = "Edit tags"
private const val MOVE = "Move to a folder"
private const val COPY = "Copy to a folder"
private const val DELETE = "Delete permanently"

/** A menu whose options can be hidden: its row in the settings, and the options that can go. */
enum class MenuKind(val row: String, val options: List<String>) {
    MAIN("Main menu", listOf("Sleep timer", "Scan", "Close app")),
    /** The buttons under the titles of the "Now playing" tab. */
    QUICK("\"Quick access\" shortcuts", listOf(FAVOURITE, "Song info", "Add to playlists", "Sleep timer")),
    NOW_PLAYING("Options for 'Now playing' tab", listOf("Song info", FAVOURITE, TAGS, MOVE, COPY, DELETE)),
    SONG("Options for a single song", listOf(SHARE, TAGS, MOVE, COPY, DELETE, "Preview", "Stop after this song")),
    MULTI("Options for 'multi-select'", listOf(SHUFFLE, TAGS, MOVE, COPY, DELETE, "Clear playback history")),
    FOLDER(
        "Options for a folder",
        listOf("Rename this folder", "Exclude this folder from scanning", SHUFFLE, TAGS, MOVE, COPY, DELETE),
    ),
    PLAYLIST("Options for a playlist", listOf("Add shortcut to HomeScreen", SHUFFLE, SHARE, TAGS)),
}

/** The menu being drawn, or null for one with nothing to hide. */
val LocalMenuKind = compositionLocalOf<MenuKind?> { null }

/** The options the user has hidden from each menu. Saved. */
object MenuChoices {
    private val gone = mutableStateMapOf<MenuKind, Set<String>>()
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("menus", Context.MODE_PRIVATE)
        for (kind in MenuKind.entries) gone[kind] = prefs.getStringSet(kind.name, null)?.toSet().orEmpty()
    }

    fun hidden(kind: MenuKind): Set<String> = gone[kind].orEmpty()

    /** Whether the menu line [name] of [kind] is left out. */
    fun hides(kind: MenuKind, name: String): Boolean {
        // The heart's line is worded by what it would do.
        val favourite = name == "Add to favorites" || name == "Remove from favorites"
        val option = if (favourite) FAVOURITE else name
        // Only what the settings offer: other menus' lines of the same words stay.
        return option in kind.options && option in hidden(kind)
    }

    fun hide(kind: MenuKind, options: Set<String>) {
        gone[kind] = options
        prefs.edit().putStringSet(kind.name, options).apply()
    }
}
