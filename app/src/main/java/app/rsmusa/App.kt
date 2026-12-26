package app.rsmusa

import android.app.Application
import app.rsmusa.data.Library
import app.rsmusa.data.Playlists
import app.rsmusa.data.SortRules
import app.rsmusa.data.Stats
import app.rsmusa.data.TagRules
import app.rsmusa.play.Behaviour
import app.rsmusa.play.Playback
import app.rsmusa.ui.MenuChoices
import app.rsmusa.ui.NowPlayingLook
import app.rsmusa.ui.SearchElsewhere
import app.rsmusa.ui.SongNames
import app.rsmusa.ui.TabBarSettings
import app.rsmusa.ui.TabSettings

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        SongNames.init(this)
        SearchElsewhere.init(this)
        TabSettings.init(this)
        TabBarSettings.init(this)
        TagRules.init(this)
        NowPlayingLook.init(this)
        MenuChoices.init(this)
        Behaviour.init(this)
        SortRules.init(this)
        Library.init(this)
        Stats.init(this)
        Playlists.init(this)
        Playback.init(this)
    }
}
