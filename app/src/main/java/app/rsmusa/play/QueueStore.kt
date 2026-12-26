package app.rsmusa.play

import android.content.Context
import app.rsmusa.data.ErrorLog
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** Keeps the queue on disk so it is still there after the app is closed. */
class QueueStore(context: Context, name: String) {
    private val file = File(context.filesDir, name)
    private val temp = File(context.filesDir, "$name.tmp")

    fun delete() {
        if (file.exists() && !file.delete()) ErrorLog.add("queue not removed")
    }

    fun write(ids: LongArray, order: IntArray) {
        try {
            DataOutputStream(temp.outputStream().buffered()).use { out ->
                out.writeInt(ids.size)
                for (id in ids) out.writeLong(id)
                for (i in order) out.writeInt(i)
            }
            if (!temp.renameTo(file)) ErrorLog.add("queue not saved: rename failed")
        } catch (e: IOException) {
            ErrorLog.add("queue not saved", e)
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
            ErrorLog.add("queue not read", e)
            null
        }
    }
}
