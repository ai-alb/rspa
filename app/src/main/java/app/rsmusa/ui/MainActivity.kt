package app.rsmusa.ui

import android.content.Intent
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.Library
import app.rsmusa.play.Playback

/** Places of the pages in the bottom bar. */
private const val PLAYER = 1
private const val FOLDERS = 2
private const val ALL_SONGS = 6

class MainActivity : ComponentActivity() {
    private var granted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        setContent {
            if (granted) Pages() else Permission(::askForFiles)
        }
    }

    override fun onStart() {
        super.onStart()
        granted = Environment.isExternalStorageManager()
        if (granted) Library.rescan()
    }

    private fun askForFiles() {
        startActivity(
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName"),
            ),
        )
    }
}

@Composable
private fun Permission(onAsk: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label("rsmusa needs access to your files to find and play your music.", lines = 4, size = 16.sp)
        Box(
            Modifier
                .padding(top = 24.dp)
                .background(Panel, RoundedCornerShape(8.dp))
                .clickable(onClick = onAsk)
                .padding(horizontal = 24.dp, vertical = 14.dp),
        ) {
            Label("Allow file access", color = Green, size = 16.sp)
        }
    }
}

@Composable
private fun Pages() {
    var page by rememberSaveable { mutableStateOf(PLAYER) }
    val state by Playback.state.collectAsStateWithLifecycle()
    // The folder being looked into ("" for the list of folders), and the song to point out in it.
    var folder by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf(0L) }
    var fromPlayer by rememberSaveable { mutableStateOf(false) }
    // Kept here, so that the folder list is where it was on coming back.
    val folderList = rememberLazyListState()
    val bar: @Composable () -> Unit = {
        BottomBar(page) {
            if (it == FOLDERS) folder = ""
            page = it
        }
    }
    if (page == ALL_SONGS) {
        BackHandler { page = PLAYER }
        SongsPage(state, onBack = { page = PLAYER }, onPlayer = { page = PLAYER }, bar = bar)
    } else if (page == FOLDERS && folder.isEmpty()) {
        BackHandler { page = PLAYER }
        FoldersPage(
            state,
            folderList,
            onOpen = { path ->
                folder = path
                target = 0L
                fromPlayer = false
            },
            bar = bar,
        )
    } else if (page == FOLDERS) {
        // Back goes to where the folder was opened from.
        val back: () -> Unit = {
            if (fromPlayer) {
                page = PLAYER
            } else {
                folder = ""
            }
        }
        BackHandler(onBack = back)
        FolderPage(state, folder, target, onBack = back, onPlayer = { page = PLAYER }, bar = bar)
    } else {
        PlayerPage(
            state,
            onFolder = { path, id ->
                folder = path
                target = id
                fromPlayer = true
                page = FOLDERS
            },
            bar = bar,
        )
    }
}

@Composable
private fun BottomBar(page: Int, onPage: (Int) -> Unit) {
    val context = LocalContext.current
    val items = listOf(
        Icons.Queue to "Queue",
        Icons.Player to "Player",
        Icons.Folder to "Folders",
        Icons.Album to "Albums",
        Icons.Person to "Artists",
        Icons.Genre to "Genres",
        Icons.Playlists to "Playlists",
        Icons.Search to "Search",
        Icons.MoreVert to "Menu",
    )
    val mark = if (page == PLAYER) Color.White else Green
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(2.dp).background(Color(0x33FFFFFF))) {
            for (i in items.indices) {
                Box(Modifier.weight(1f).height(2.dp).background(if (i == page) mark else Color.Transparent))
            }
        }
        Row(Modifier.fillMaxWidth().height(shot(142f)), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, (icon, name) ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    val tint = if (i == page) Color.White else Color(0xFF808080)
                    IconButton(icon, name, size = shot(if (icon == Icons.MoreVert) 68f else 64f), tint = tint) {
                        if (i == PLAYER || i == FOLDERS || i == ALL_SONGS) onPage(i) else later(context)
                    }
                }
            }
        }
    }
}
