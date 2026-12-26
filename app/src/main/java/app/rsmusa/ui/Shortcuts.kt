package app.rsmusa.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.rsmusa.R
import app.rsmusa.data.ErrorLog

private const val PLAYLIST_ID = "app.rsmusa.PLAYLIST"

/** A playlist a home screen shortcut asked to see, until the pages have opened it. */
object ShowPlaylist {
    var asked by mutableStateOf<Long?>(null)

    /** Takes the playlist out of [intent], if a shortcut sent it. */
    fun from(intent: Intent) {
        // A start from the list of recent apps repeats the old request.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val id = intent.getLongExtra(PLAYLIST_ID, -1L)
        if (id >= 0) asked = id
    }
}

private fun shortcutName(id: Long) = "playlist-$id"

private fun shortcut(context: Context, id: Long, name: String): ShortcutInfo =
    ShortcutInfo.Builder(context, shortcutName(id))
        // A shortcut's label may not be empty.
        .setShortLabel(name.ifBlank { "Playlist" })
        .setIcon(Icon.createWithResource(context, R.drawable.ic_launcher))
        .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(PLAYLIST_ID, id))
        .build()

/** Asks the home screen to take a shortcut to the playlist; the phone shows its own box. */
fun addPlaylistShortcut(context: Context, id: Long, name: String) {
    val asked = changeShortcuts(context) {
        it.isRequestPinShortcutSupported && it.requestPinShortcut(shortcut(context, id, name), null)
    }
    if (asked != true) Toast.makeText(context, "The home screen takes no shortcuts", Toast.LENGTH_SHORT).show()
}

/** Puts the new name on the playlist's shortcut, if it has one. */
fun renamePlaylistShortcut(context: Context, id: Long, name: String) {
    changeShortcuts(context) { manager ->
        if (manager.pinnedShortcuts.any { it.id == shortcutName(id) }) {
            manager.updateShortcuts(listOf(shortcut(context, id, name)))
        }
    }
}

/** Greys out the shortcut of a playlist that is gone. */
fun dropPlaylistShortcut(context: Context, id: Long) {
    changeShortcuts(context) { manager ->
        if (manager.pinnedShortcuts.any { it.id == shortcutName(id) }) {
            manager.disableShortcuts(listOf(shortcutName(id)), "This playlist was removed")
        }
    }
}

/** The system refuses these calls in some states, the app not being in front among them. */
private fun <T> changeShortcuts(context: Context, change: (ShortcutManager) -> T): T? {
    val manager = context.getSystemService(ShortcutManager::class.java) ?: return null
    return try {
        change(manager)
    } catch (e: IllegalArgumentException) {
        ErrorLog.add("shortcut not changed", e)
        null
    } catch (e: IllegalStateException) {
        ErrorLog.add("shortcut not changed", e)
        null
    }
}
