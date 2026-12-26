package app.rsmusa.play

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** Keeps the queue on disk so it is still there after the app is closed. */
class QueueStore(context: Context, name: String) {
    private val app = context.applicationContext
    private val file = File(context.filesDir, name)
    private val temp = File(context.filesDir, "$name.tmp")

    fun delete() {
        file.delete()
    }

    fun write(ids: LongArray, order: IntArray) {
        try {
            DataOutputStream(temp.outputStream().buffered()).use { out ->
                out.writeInt(ids.size)
                for (id in ids) out.writeLong(id)
                for (i in order) out.writeInt(i)
            }
            if (!temp.renameTo(file)) failed()
        } catch (e: IOException) {
            failed()
        }
    }

    private fun failed() {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(app, "Queue could not be saved", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * The saved ids and order, or null if there are none or the file cannot be read. Such a file
     * is set aside, so that the next save does not write over it.
     */
    fun read(): Pair<LongArray, IntArray>? {
        if (!file.exists()) return null
        val saved = try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val n = input.readInt()
                if (n == 0 && file.length() == 4L) return null
                if (n <= 0 || file.length() != 4L + n * 12L) {
                    null
                } else {
                    val ids = LongArray(n) { input.readLong() }
                    val order = IntArray(n) { input.readInt() }
                    if (order.any { it < 0 || it >= n }) null else ids to order
                }
            }
        } catch (e: IOException) {
            null
        }
        if (saved == null) file.renameTo(File(file.path + ".bad"))
        return saved
    }
}
