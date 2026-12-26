package app.rsmusa.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Moving, copying and tidying up after a song's file. Reads and writes the disk: not for the main thread. */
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

    /**
     * Copies the file of [song] into [dir] and returns the new path, or null if no copy was made.
     * Nothing is overwritten. The `.lrc` file of the same name is copied too.
     */
    fun copy(song: Song, dir: File): String? = copyTo(song, File(dir, File(song.path).name))

    /**
     * Copies the file of [song] next to itself as `name (copy)`, or `name (copy 2)` and so on, and
     * returns the new path, or null if no copy was made. The `.lrc` file is copied to match.
     */
    fun duplicate(song: Song): String? {
        val from = File(song.path)
        val extension = if (from.extension.isEmpty()) "" else ".${from.extension}"
        for (n in 1..MAX_COPIES) {
            val mark = if (n == 1) " (copy)" else " (copy $n)"
            val name = shortened(from.nameWithoutExtension, MAX_NAME_BYTES - (mark + extension).toByteArray().size) + mark
            // A words file left over under that name would pass for the copy's own.
            val taken = listOf("$name$extension", "$name.lrc", "$name.LRC").any { File(from.parentFile, it).exists() }
            if (!taken) return copyTo(song, File(from.parentFile, "$name$extension"))
        }
        return null
    }

    /** [name] cut, at a whole character, to at most [bytes] bytes: file names have a limit. */
    private fun shortened(name: String, bytes: Int): String {
        var cut = name
        while (cut.toByteArray().size > bytes) cut = cut.dropLast(if (cut.last().isLowSurrogate()) 2 else 1)
        return cut
    }

    private fun copyTo(song: Song, to: File): String? {
        val from = File(song.path)
        try {
            if (!from.isFile || to.exists()) return null
            write(from, to)
        } catch (e: IOException) {
            ErrorLog.add("not copied: ${song.path}", e)
            return null
        } catch (e: SecurityException) {
            ErrorLog.add("not copied: ${song.path}", e)
            return null
        }
        // Copying is what a shared words file gets: the old one stays.
        lyrics(from, to, shared = true)
        return to.path
    }

    /** Deletes the `.lrc` file of the song file [from], if it has one. */
    fun deleteLyrics(from: File) {
        for (end in listOf("lrc", "LRC")) {
            val words = File(from.parentFile, "${from.nameWithoutExtension}.$end")
            try {
                if (words.isFile && !words.delete()) ErrorLog.add("lyrics file not deleted: ${words.path}")
            } catch (e: SecurityException) {
                ErrorLog.add("lyrics file not deleted: ${words.path}", e)
            }
        }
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
                ErrorLog.add("lyrics file left behind: ${old.path}", e)
            } catch (e: SecurityException) {
                ErrorLog.add("lyrics file left behind: ${old.path}", e)
            }
        }
    }

    private fun transfer(from: File, to: File) {
        if (from.renameTo(to)) return
        // Another storage: a copy first, and the old file goes only once the copy is whole.
        write(from, to)
        if (!from.delete()) {
            to.delete()
            throw IOException("the old file could not be removed")
        }
    }

    /** A whole copy of [from] named [to], or an exception and nothing left behind. */
    private fun write(from: File, to: File) {
        val part = File.createTempFile("copy", ".part", to.parentFile)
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
    }

    private const val MAX_NAME_BYTES = 255
    private const val MAX_COPIES = 99
}
