package app.rsmusa.play

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer

/** Hooks on everything that follows the player and acts on its own. */
internal fun watchPlayer(app: Context, player: ExoPlayer) {
    player.addListener(PlayCounter(player))
    player.addListener(Positions(app, player))
    ResumeOnConnect.watch(app, player)
    AutoplayGuard.watch(app, player)
    MuteGuard.watch(app, player)
    FocusGuard.watch(app, player)
    IdleClose.watch(app, player)
    watchHeart(player)
}
