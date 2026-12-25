package app.rsmusa

import android.app.Application
import app.rsmusa.data.Library
import app.rsmusa.play.Playback

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Library.init(this)
        Playback.init(this)
    }
}
