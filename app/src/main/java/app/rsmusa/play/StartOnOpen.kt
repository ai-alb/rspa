package app.rsmusa.play

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** Playing as soon as the app is opened, if the settings ask for it. */
object StartOnOpen {
    private val main = MainScope()

    fun run() {
        if (!Behaviour.playOnStart) return
        main.launch {
            Playback.awaitRestore()
            if (!Playback.state.value.playing) Playback.toggle()
        }
    }
}
