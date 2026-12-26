package app.rsmusa.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.rsmusa.play.AutoplayGuard
import app.rsmusa.data.Library
import app.rsmusa.play.IdleClose
import app.rsmusa.play.StartOnOpen

class MainActivity : ComponentActivity() {
    private var granted by mutableStateOf(false)
    private var welcome by mutableStateOf(false)
    private var firstScan by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AutoplayGuard.opened()
        // Not again when the screen is only rebuilt.
        if (savedInstanceState == null) ShowPlaylist.from(intent)
        welcome = Welcome.due(this)
        // Only from the launcher: other ways in, such as opening one song, say themselves what plays.
        if (savedInstanceState == null && !welcome && intent.action == Intent.ACTION_MAIN) StartOnOpen.run()
        // A fresh install is asked after its welcome pages.
        if (savedInstanceState == null && !welcome) askForNotifications()
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        setContent {
            CompositionLocalProvider(LocalIndication provides GreenPress) {
                when {
                    welcome -> WelcomePages(granted, ::askForFiles, ::welcomed)
                    !granted -> Permission(::askForFiles)
                    else -> {
                        val library by Library.songs.collectAsState()
                        if (firstScan && library == null) {
                            FirstScan()
                        } else {
                            Box(Modifier.fillMaxSize()) {
                                Pages()
                                YearLine(Modifier.align(Alignment.BottomCenter))
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ShowPlaylist.from(intent)
    }

    override fun onStart() {
        super.onStart()
        IdleClose.inView(true)
        granted = Environment.isExternalStorageManager()
        // The first scan waits for the folders to be chosen.
        if (granted && !welcome) Library.rescan(onOpen = true)
    }

    override fun onStop() {
        IdleClose.inView(false)
        super.onStop()
    }

    private fun welcomed() {
        Welcome.finish(this)
        firstScan = true
        welcome = false
        Library.rescan()
        askForNotifications()
    }

    /** For the playback notification. Android shows nothing once it has been answered for good. */
    private fun askForNotifications() {
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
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
