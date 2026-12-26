package app.rsmusa.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/** Says that a change did not reach the disk, from any thread. */
internal fun Context.saveFailed(what: String) {
    Handler(Looper.getMainLooper()).post {
        Toast.makeText(applicationContext, "$what could not be saved", Toast.LENGTH_LONG).show()
    }
}
