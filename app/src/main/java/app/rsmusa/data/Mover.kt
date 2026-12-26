package app.rsmusa.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Moving a song's file to another folder. Reads and writes the disk: not for the main thread. */
object Mover {
    /**
     * Moves the file of [song] into [dir] and returns its new path, or null if it stayed where it
     * was. Nothing is overwritten. The `.lrc` file of the same name goes along; it is only copied
     * when [shared], that is when another song uses it too.
     */
    fun move(song: Song, dir: File, shared: Boolean): String? {
        val from = File(song.path)
        val to = File(dir, from.name)
        try {
            if (!from.isFile || to.exists()) return null
            transfer(from, to)
        } catch (e: IOException) {
            ErrorLog.add("not moved: ${song.path}", e)
            return null
        } catch (e: SecurityException) {
            ErrorLog.add("not moved: ${song.path}", e)
            return null
        }
        lyrics(from, to, shared)
        return to.path
    }

    /** The words are worth a line in the log if they stay behind, but the song has moved. */
    private fun lyrics(from: File, to: File, shared: Boolean) {
        for (end in listOf("lrc", "LRC")) {
            val old = File(from.parentFile, "${from.nameWithoutExtension}.$end")
            val new = File(to.parentFile, "${to.nameWithoutExtension}.$end")
            try {
                if (!old.isFile || new.exists()) continue
                if (shared) old.copyTo(new) else transfer(old, new)
            } catch (e: IOException) {
                ErrorLog.add("lyrics file not moved: ${old.path}", e)
            } catch (e: SecurityException) {
                ErrorLog.add("lyrics file not moved: ${old.path}", e)
            }
        }
    }

    private fun transfer(from: File, to: File) {
        if (from.renameTo(to)) return
        // Another storage: a copy first, and the old file goes only once the copy is whole.
        val part = File.createTempFile("move", ".part", to.parentFile)
        try {
            from.inputStream().use { input ->
                FileOutputStream(part).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            if (part.length() != from.length()) throw IOException("the copy is short")
            part.setLastModified(from.lastModified())
            if (to.exists() || !part.renameTo(to)) throw IOException("the copy could not be named")
        } finally {
            if (part.exists()) part.delete()
        }
        if (!from.delete()) {
            to.delete()
            throw IOException("the old file could not be removed")
        }
    }
}
