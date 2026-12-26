package app.rsmusa.ui

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import app.rsmusa.data.LrcDraft
import app.rsmusa.data.LrcEdit
import app.rsmusa.data.Library
import app.rsmusa.data.Song
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Goes up with every saved `.lrc` file, so that the words on screen are read again. */
var lyricsSaves by mutableIntStateOf(0)
    private set

/** For words saved from another file. */
internal fun lyricsSaved() {
    lyricsSaves++
}

private val FrameLine = Color(0xFF5E5E5E)
private val Chosen = Color(0xFF0C1710)

/**
 * The words of [song] as text, over the whole screen: those of its `.lrc` file, or with [inTag]
 * those inside the song file. Nothing is written before the check mark.
 */
@Composable
fun LyricsEditor(song: Song, inTag: Boolean = false, onClose: () -> Unit) {
    val context = LocalContext.current
    val draft by produceState<LrcDraft?>(null, song.id) {
        value = withContext(Dispatchers.IO) { if (inTag) LrcEdit.embedded(song.path) else LrcEdit.draft(song.path) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        val shown = draft
        val problem = shown?.problem
        if (problem != null) {
            LaunchedEffect(problem) {
                Toast.makeText(context, problem, Toast.LENGTH_LONG).show()
                onClose()
            }
        } else if (shown != null) {
            Editor(context, song, shown, onClose)
        } else {
            BackHandler(onBack = onClose)
        }
    }
}

@Composable
private fun Editor(context: Context, song: Song, draft: LrcDraft, onClose: () -> Unit) {
    val text = rememberTextFieldState(draft.text, TextRange(0))
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var synced by rememberSaveable { mutableStateOf(false) }
    var online by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }

    val key = "words:${if (draft.tag != null) "tag" else "lrc"}:${song.path}"
    KeepDraft(
        key,
        original = { draft.text },
        changed = {
            val typed = text.text.toString()
            if (typed == draft.text) emptyMap() else mapOf(WORDS to (draft.text to typed))
        },
        restore = { kept ->
            text.edit {
                replace(0, length, kept[WORDS].orEmpty())
                selection = TextRange(0)
            }
        },
    )

    // Saved or given up: nothing is left to offer back.
    fun close() {
        Drafts.clear(context, key)
        onClose()
    }

    // Typed words are not thrown away without asking.
    fun leave() {
        if (text.text.toString() == draft.text) close() else ToConfirm.ask("Discard changes?", ::close)
    }

    // Words found online go into the editor only; the check mark still saves them.
    fun take(words: String) {
        val put = {
            text.edit {
                replace(0, length, words)
                selection = TextRange(0)
            }
            online = false
        }
        val typed = text.text.toString()
        if (typed == draft.text || typed.isBlank()) put() else ToConfirm.ask("Replace the text in the editor?", put)
    }

    fun save() {
        val words = text.text.toString()
        if (saving || words.isBlank()) return
        saving = true
        val tag = draft.tag
        if (tag != null) {
            val app = context.applicationContext
            val resume = Playback.hold(song.id)
            Library.retag(listOf(song), mapOf(tag to words), null) { count, _ ->
                val done = count == 1
                Playback.reread(song.id, resume)
                saving = false
                Toast.makeText(app, if (done) "Done" else "Not saved", Toast.LENGTH_SHORT).show()
                // Kept open when refused, so that the typed words are not lost.
                if (done) {
                    lyricsSaves++
                    close()
                }
            }
            return
        }
        scope.launch {
            val done = withContext(Dispatchers.IO) { LrcEdit.save(song.path, words) }
            saving = false
            Toast.makeText(context, if (done) "Done" else "Not saved", Toast.LENGTH_SHORT).show()
            if (done) {
                lyricsSaves++
                close()
            }
        }
    }

    BackHandler { leave() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = shot(43f))) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = shot(36f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.Close, "Close", Color(0xFF1C1C1C), Grey, ::leave)
            Spacer(Modifier.weight(1f))
            ModeTab("Simple", !synced) { synced = false }
            ModeTab("Synced", synced) { synced = true }
            Spacer(Modifier.weight(1f))
            val on = text.text.isNotBlank()
            RoundButton(Icons.Check, "Save", if (on) Green else Green.copy(alpha = 0.4f), Color.Black, ::save)
        }
        if (synced) {
            LyricsSync(song, text, Modifier.fillMaxWidth().weight(1f))
        } else {
            // The text in a frame, the file's name set into its top line.
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = shot(20f))
                        .border(shot(3f), FrameLine, RoundedCornerShape(shot(16f))),
                ) {
                    BasicTextField(
                        state = text,
                        modifier = Modifier.fillMaxSize().padding(shot(40f)).focusRequester(focus),
                        textStyle = TextStyle(color = Color.White, fontSize = shotText(42f), lineHeight = shotText(49f)),
                        cursorBrush = SolidColor(Green),
                    )
                }
                Label(
                    draft.name,
                    Modifier.padding(start = shot(26f)).background(Color.Black).padding(horizontal = shot(14f)),
                    size = shotText(34f),
                    color = Grey,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = shot(36f)),
                horizontalArrangement = Arrangement.spacedBy(shot(22f)),
            ) {
                EditorButton(shot(278f), {
                    val engine = SearchElsewhere.engine
                    if (engine == null) asking = true else SearchElsewhere.searchLyrics(context, engine, song)
                }) {
                    Image(Icons.Search, null, Modifier.size(shot(46f)), colorFilter = ColorFilter.tint(Green))
                    Label("Search", Modifier.padding(start = shot(20f)), size = shotText(36f), medium = true)
                }
                EditorButton(shot(278f), { online = true }) {
                    Image(Icons.Search, null, Modifier.size(shot(46f)), colorFilter = ColorFilter.tint(Green))
                    Label("Online", Modifier.padding(start = shot(20f)), size = shotText(36f), medium = true)
                }
                EditorButton(shot(125f), {
                    text.edit { selection = TextRange(0, length) }
                    focus.requestFocus()
                }) {
                    Image(Icons.SelectAll, "Select all", Modifier.size(shot(52f)), colorFilter = ColorFilter.tint(Color.White))
                }
                EditorButton(shot(125f), { paste(context, text) }) {
                    Image(Icons.Paste, "Paste", Modifier.size(shot(52f)), colorFilter = ColorFilter.tint(Color.White))
                }
            }
        }
    }
    if (online) LyricsOnline(song, { online = false }, ::take)
    if (asking) {
        EngineBox(
            "Search lyrics with\u2026",
            onChosen = { engine, keep ->
                SearchElsewhere.useEngine(engine.takeIf { keep })
                asking = false
                SearchElsewhere.searchLyrics(context, engine, song)
            },
            onClose = { asking = false },
        )
    }
}

private const val WORDS = "words"

@Composable
private fun RoundButton(icon: ImageVector, name: String, fill: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(shot(104f)).background(fill, CircleShape).clickable(onClickLabel = name, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, name, Modifier.size(shot(56f)), colorFilter = ColorFilter.tint(tint))
    }
}

@Composable
private fun ModeTab(name: String, chosen: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(shot(10f))
    Box(
        Modifier
            .width(shot(350f))
            .height(shot(96f))
            .background(if (chosen) Chosen else Color.Black, shape)
            .border(shot(3f), if (chosen) Green else Color(0xFF3C3C3C), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Label(name, size = shotText(38f), color = if (chosen) Green else Grey, medium = true)
    }
}

@Composable
private fun EditorButton(width: Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier
            .width(width)
            .height(shot(96f))
            .border(shot(3f), Color(0xFF3C3C3C), RoundedCornerShape(shot(14f)))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/** Puts the clipboard's text where the cursor is, over anything selected. */
private fun paste(context: Context, text: TextFieldState) {
    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return
    if (clip.itemCount == 0) return
    val words = clip.getItemAt(0).coerceToText(context)
    text.edit { replace(selection.min, selection.max, words) }
}
