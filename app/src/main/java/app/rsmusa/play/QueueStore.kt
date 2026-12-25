package app.rsmusa.play

import android.content.Context
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** Keeps the queue on disk so it is still there after the app is closed. */
class QueueStore(context: Context) {
    private val file = File(context.filesDir, "queue")
    private val temp = File(context.filesDir, "queue.tmp")

    fun write(ids: LongArray, order: IntArray) {
        try {
            DataOutputStream(temp.outputStream().buffered()).use { out ->
                out.writeInt(ids.size)
                for (id in ids) out.writeLong(id)
                for (i in order) out.writeInt(i)
            }
            if (!temp.renameTo(file)) Log.w("rsmusa", "queue not saved")
        } catch (e: IOException) {
            Log.w("rsmusa", "queue not saved", e)
        }
    }

    /** The saved ids and order, or null if there are none or the file is damaged. */
    fun read(): Pair<LongArray, IntArray>? {
        if (!file.exists()) return null
        return try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val n = input.readInt()
                if (n <= 0 || file.length() != 4L + n * 12L) return null
                val ids = LongArray(n) { input.readLong() }
                val order = IntArray(n) { input.readInt() }
                if (order.any { it < 0 || it >= n }) null else ids to order
            }
        } catch (e: IOException) {
            Log.w("rsmusa", "queue not read", e)
            null
        }
    }
}
