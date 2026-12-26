package app.rsmusa.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * What was typed into an editor and not yet saved, kept on disk from the moment the app leaves
 * the screen: Android may end it there without a word. A field is held with what the file had,
 * so that it is offered back only while the file still has that.
 */
object Drafts {
    private fun prefs(context: Context) = context.getSharedPreferences("drafts", Context.MODE_PRIVATE)

    /** [changed]: by field, what the file had and what was typed. */
    fun keep(context: Context, key: String, changed: Map<String, Pair<String, String>>) {
        if (changed.isEmpty()) return
        val json = JSONObject()
        for ((name, values) in changed) json.put(name, JSONArray().put(values.first).put(values.second))
        prefs(context).edit().putString(key, json.toString()).apply()
    }

    fun load(context: Context, key: String): Map<String, Pair<String, String>> {
        val kept = prefs(context).getString(key, null) ?: return emptyMap()
        return try {
            val json = JSONObject(kept)
            json.keys().asSequence().associateWith { name ->
                val values = json.getJSONArray(name)
                values.getString(0) to values.getString(1)
            }
        } catch (e: JSONException) {
            emptyMap()
        }
    }

    fun clear(context: Context, key: String) {
        prefs(context).edit().remove(key).apply()
    }
}

/**
 * Keeps what [changed] gives under [key] and, on opening, asks whether to put it back.
 * [original] is what the file has in a field.
 */
@Composable
fun KeepDraft(
    key: String,
    original: (String) -> String,
    changed: () -> Map<String, Pair<String, String>>,
    restore: (Map<String, String>) -> Unit,
) {
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { Drafts.keep(context, key, changed()) }
    LaunchedEffect(key) {
        val kept = Drafts.load(context, key)
            .filter { (name, values) -> values.first == original(name) && values.second != values.first }
        if (kept.isNotEmpty()) {
            ToConfirm.askNamed("Restore what you had typed and not saved?", "RESTORE", "NO") {
                restore(kept.mapValues { it.value.second })
            }
        }
    }
}
