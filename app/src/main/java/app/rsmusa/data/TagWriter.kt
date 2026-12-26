package app.rsmusa.data

import android.content.Context
import android.os.ParcelFileDescriptor
import com.kyant.taglib.Picture
import com.kyant.taglib.PropertyMap
import com.kyant.taglib.TagLib
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** A new cover for a file; a null [picture] takes the pictures out. */
class CoverEdit(val picture: ByteArray?, val mime: String = "")

/**
 * Reads and writes the tags inside a song file, through TagLib. Reads and writes the disk: not for
 * the main thread. A copy of the file is kept while it is being written, and put back if the
 * result is not right, also at the next start if the app died in between.
 */
object TagWriter {

    /** Property names of TagLib and their values; several values are shown joined. Null: cannot. */
    fun read(path: String): Map<String, String>? = try {
        properties(File(path))?.mapValues { joined(it.value) }
    } catch (e: IOException) {
        ErrorLog.add("tags not read: $path", e)
        null
    } catch (e: RuntimeException) {
        ErrorLog.add("tags not read: $path", e)
        null
    }

    /**
     * Writes [changes] into the file at [path]; an empty value takes the tag out, other tags stay.
     * A [cover] takes the place of all pictures in the file.
     * Returns the tags the file then has, or null if it was left as it was. One call at a time.
     */
    fun save(
        context: Context,
        path: String,
        changes: Map<String, String>,
        cover: CoverEdit? = null,
    ): Map<String, String>? {
        recover(context)
        val dir = File(context.filesDir, DIR)
        val backup = File(dir, "backup")
        val mark = File(dir, "path")
        // A copy that could not be put back must not be written over.
        if (mark.exists()) return null
        val file = File(path)
        val modified = file.lastModified()
        return try {
            if (!file.isFile || !file.canWrite()) return null
            dir.mkdirs()
            copy(file, backup)
            if (backup.length() != file.length()) throw IOException("the copy is short")
            val named = File(dir, "path.part")
            named.writeText(path)
            if (!named.renameTo(mark)) throw IOException("the copy could not be noted")
            write(file, changes, cover)
        } catch (e: IOException) {
            ErrorLog.add("tags not saved: $path", e)
            null
        } catch (e: RuntimeException) {
            ErrorLog.add("tags not saved: $path", e)
            null
        } catch (e: LinkageError) {
            ErrorLog.add("tag library not loaded", e)
            null
        }.also { saved ->
            if (mark.exists()) {
                if (saved != null) {
                    // The mark goes first: without it the copy is never put back.
                    if (mark.delete()) backup.delete()
                } else {
                    restore(file, backup, mark, modified)
                }
            } else {
                backup.delete()
            }
        }
    }

    /** Puts back the copy of a file whose writing never finished. */
    fun recover(context: Context) {
        val dir = File(context.filesDir, DIR)
        val backup = File(dir, "backup")
        val mark = File(dir, "path")
        try {
            if (!mark.isFile) return
            val path = mark.readText()
            val file = File(path)
            if (backup.isFile && file.isFile) {
                ErrorLog.add("putting back a file left half written: $path")
                restore(file, backup, mark, 0L)
            } else {
                // The file has gone from there; the copy is kept, out of the way.
                ErrorLog.add("unfinished tag write, copy kept in the app: $path")
                if (backup.isFile) backup.renameTo(File(dir, "kept-${System.currentTimeMillis()}-${file.name}"))
                mark.delete()
            }
        } catch (e: IOException) {
            ErrorLog.add("unfinished tag write not looked at", e)
        } catch (e: SecurityException) {
            ErrorLog.add("unfinished tag write not looked at", e)
        }
    }

    private fun write(file: File, changes: Map<String, String>, cover: CoverEdit?): Map<String, String>? {
        val before = properties(file) ?: return null
        val map = PropertyMap(before)
        for ((name, value) in changes) {
            if (value.isEmpty()) map.remove(name) else map[name] = arrayOf(value)
        }
        if (changes.isNotEmpty() && !writing(file) { TagLib.savePropertyMap(it, map) }) return null
        if (cover != null && !putCover(file, cover)) return null
        val after = properties(file)?.mapValues { joined(it.value) } ?: return null
        val wrong = changes.filter { (name, value) -> !same(name, value, after[name].orEmpty()) }
        if (wrong.isNotEmpty()) {
            ErrorLog.add("tags not kept by this file: ${wrong.keys.joinToString()}: ${file.path}")
            return null
        }
        return after
    }

    /** TagLib closes the descriptor it is given. */
    private fun writing(file: File, save: (Int) -> Boolean): Boolean =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE).use { save(it.dup().detachFd()) }

    /** Writes the cover and reads it back. */
    private fun putCover(file: File, cover: CoverEdit): Boolean {
        val bytes = cover.picture
        val pictures: Array<Picture> =
            if (bytes == null) emptyArray() else arrayOf(Picture(bytes, "", "Front Cover", cover.mime))
        if (!writing(file) { TagLib.savePictures(it, pictures) }) return false
        val got = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use {
            TagLib.getMetadata(it.dup().detachFd(), true)?.pictures
        } ?: return false
        val kept = if (bytes == null) got.isEmpty() else got.any { it.data.contentEquals(bytes) }
        if (!kept) ErrorLog.add("cover not kept by this file: ${file.path}")
        return kept
    }

    private fun properties(file: File): PropertyMap? =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use {
            TagLib.getMetadata(it.dup().detachFd(), false)?.propertyMap
        }

    private fun joined(values: Array<String>) = values.joinToString("; ")

    /** TagLib writes numbers its own way ("03" as "3") and may name a genre given as a number. */
    private fun same(name: String, asked: String, got: String): Boolean {
        val number = asked.toLongOrNull()
        return asked == got || (number != null && (number == got.toLongOrNull() || name == "GENRE"))
    }

    /** Writes over the file itself, so that Android keeps knowing it as the same song. */
    private fun restore(file: File, backup: File, mark: File, modified: Long) {
        try {
            copy(backup, file)
            if (modified > 0) file.setLastModified(modified)
            if (mark.delete()) backup.delete()
        } catch (e: IOException) {
            ErrorLog.add("file not put back, its copy is kept in the app: ${file.path}", e)
        } catch (e: SecurityException) {
            ErrorLog.add("file not put back, its copy is kept in the app: ${file.path}", e)
        }
    }

    private fun copy(from: File, to: File) {
        from.inputStream().use { input ->
            FileOutputStream(to).use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }
    }

    private const val DIR = "tagedit"
}
