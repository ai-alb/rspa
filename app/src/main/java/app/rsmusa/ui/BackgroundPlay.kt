package app.rsmusa.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal const val BACKGROUND_TITLE = "Allow background playback"
internal const val BACKGROUND_ABOUT =
    "This prevents the Android system from closing rsmusa while it is playing music in background. " +
        "(when the screen is off or while using other apps.)"

private const val ALREADY_ALLOWED =
    "App is already allowed to work in background. If it still stops, then please try this:\n\n" +
        "\u2022 In the 'recent apps' (or app-switching) screen, Keep rsmusa in locked (pinned) position."

/**
 * Asks Android to leave the app running in the background. False if it already does, so that there
 * is nothing to ask and [BackgroundAllowedBox] is the answer.
 */
// The app is not from a store, whose rules limit who may ask this.
@SuppressLint("BatteryLife")
fun askBackgroundPlayback(context: Context): Boolean {
    val power = context.getSystemService(PowerManager::class.java)
    if (power.isIgnoringBatteryOptimizations(context.packageName)) return false
    val ask = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    )
    // A phone without that box has the list of apps, or nothing at all.
    if (!open(context, ask) && !open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
        Toast.makeText(context, "This phone has no setting for it", Toast.LENGTH_SHORT).show()
    }
    return true
}

private fun open(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

@Composable
fun BackgroundAllowedBox(onClose: () -> Unit) {
    Popup(onClose) {
        Label(
            ALREADY_ALLOWED,
            Modifier.padding(start = shot(63f), end = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(38f),
            lines = 8,
        )
        Row(Modifier.fillMaxWidth().padding(bottom = shot(20f))) {
            Spacer(Modifier.weight(1f))
            BoxButton("OK", onClose)
        }
    }
}
