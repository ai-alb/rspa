package app.rsmusa

import android.app.Application
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Library
import app.rsmusa.data.Playlists
import app.rsmusa.data.Stats
import app.rsmusa.play.Playback
import app.rsmusa.ui.SongNames
import app.rsmusa.ui.TabSettings

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // First, so that a crash in the rest of the start is recorded.
        ErrorLog.init(this)
        SongNames.init(this)
        TabSettings.init(this)
        Library.init(this)
        Stats.init(this)
        Playlists.init(this)
        Playback.init(this)
    }
}
