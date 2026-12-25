package app.rsmusa

import android.app.Application
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Library
import app.rsmusa.play.Playback

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // First, so that a crash in the rest of the start is recorded.
        ErrorLog.init(this)
        Library.init(this)
        Playback.init(this)
    }
}
