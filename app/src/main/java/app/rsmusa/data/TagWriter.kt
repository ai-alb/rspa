package app.rsmusa.data

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import com.kyant.taglib.Picture
import com.kyant.taglib.PropertyMap
import com.kyant.taglib.TagLib
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow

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
        null
    } catch (e: RuntimeException) {
        null
    }

    /**
     * Writes [changes] into the file at [path]; an empty value takes the tag out, other tags stay.
     * A [cover] takes the place of all pictures in the file.
     * Returns the tags the file then has, or null if it was left as it was. One call at a time.
     */
    @Synchronized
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
        if (mark.exists()) {
            warn(mark)
            return null
        }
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
            null
        } catch (e: RuntimeException) {
            null
        } catch (e: LinkageError) {
            null
        }.also { saved ->
            if (mark.exists()) {
                if (saved != null) {
                    // The mark goes first: without it the copy is never put back.
                    if (mark.delete()) backup.delete()
                } else {
                    restore(file, backup, mark, modified)
                    if (mark.exists()) warn(mark)
                }
            } else {
                backup.delete()
            }
        }
    }

    /** Set when a copy that will not go back blocks tag saving: the question to ask. */
    val stuck = MutableStateFlow<String?>(null)

    /**
     * Moves the copy that cannot be put back out of the way, so that tags can be saved again.
     * It goes beside the song, or stays in the app's storage if that fails; nothing is lost.
     */
    @Synchronized
    fun setAside(context: Context) {
        val dir = File(context.filesDir, DIR)
        val backup = File(dir, "backup")
        val mark = File(dir, "path")
        try {
            if (!mark.isFile) return
            // A copy that cannot be moved keeps its mark, so that it is not written over.
            if (backup.isFile && !moveOut(dir, backup, File(mark.readText()))) return
            mark.delete()
        } catch (e: IOException) {
        } catch (e: SecurityException) {
        }
    }

    /** Puts back the copy of a file whose writing never finished. */
    @Synchronized
    fun recover(context: Context) {
        val dir = File(context.filesDir, DIR)
        val backup = File(dir, "backup")
        val mark = File(dir, "path")
        try {
            if (!mark.isFile) return
            val path = mark.readText()
            val file = File(path)
            if (backup.isFile && file.isFile) {
                // Dated well away from the write: another app's file may be there now. An
                // older date counts too, a copied file can keep the date it had.
                val apart = file.lastModified() - mark.lastModified()
                if (apart !in -WRITE_MS..WRITE_MS && !sameBytes(file, backup)) keepNewer(dir, file)
                restore(file, backup, mark, 0L)
            } else {
                // The file has gone from there; the copy is kept, out of the way.
                if (backup.isFile) moveOut(dir, backup, file)
                mark.delete()
            }
        } catch (e: IOException) {
        } catch (e: SecurityException) {
        }
    }

    private fun sameBytes(a: File, b: File): Boolean =
        a.length() == b.length() && a.inputStream().buffered().use { first ->
            b.inputStream().buffered().use { second ->
                var same = true
                while (same) {
                    val byte = first.read()
                    if (byte != second.read()) same = false else if (byte < 0) break
                }
                same
            }
        }

    /** A copy that stays: the put-back that follows writes over [file]. Throws if it cannot. */
    private fun keepNewer(dir: File, file: File) {
        if (putBeside(file, file)) return
        val part = File(dir, "newer.part")
        copy(file, part)
        if (!part.renameTo(kept(dir, file))) throw IOException("the newer file could not be kept")
    }

    /** Takes [backup], a copy of [song], out of the way of the next save. */
    private fun moveOut(dir: File, backup: File, song: File): Boolean {
        if (!putBeside(backup, song)) return backup.renameTo(kept(dir, song))
        backup.delete()
        return true
    }

    private fun kept(dir: File, song: File) =
        File(dir, "kept-${System.currentTimeMillis()}-${song.name.takeLast(60)}")

    /** Writes [from] next to [song] as `name (kept copy)`, where the user can get at it. */
    private fun putBeside(from: File, song: File): Boolean {
        val folder = song.parentFile ?: return false
        val extension = if (song.extension.isEmpty()) "" else ".${song.extension}"
        val to = (1..MAX_KEPT).asSequence()
            .map { n -> File(folder, "${song.nameWithoutExtension} (kept copy${if (n == 1) "" else " $n"})$extension") }
            .firstOrNull { !it.exists() } ?: return false
        var part: File? = null
        return try {
            val written = File.createTempFile("rsmusa-kept-", ".part", folder)
            part = written
            copy(from, written)
            written.length() == from.length() && !to.exists() && written.renameTo(to)
        } catch (e: IOException) {
            false
        } catch (e: SecurityException) {
            false
        } finally {
            part?.takeIf { it.exists() }?.delete()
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
            problem = e.message
        } catch (e: SecurityException) {
            problem = e.message
        }
    }

    /** While a copy waits to be put back no tags can be saved: says which file, and why. */
    private fun warn(mark: File) {
        // Once for a batch of files, not once for each.
        val now = SystemClock.elapsedRealtime()
        if (now - warnedAt < WARN_GAP_MS) return
        warnedAt = now
        val name = try {
            File(mark.readText()).name
        } catch (e: IOException) {
            "a file"
        }
        val why = problem?.let { " ($it)" }.orEmpty()
        stuck.value = "No tags can be saved: the old copy of $name cannot be put back$why. " +
            "Keep that copy and save tags again? It is put beside the song as \"(kept copy)\" if possible."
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
    private const val WARN_GAP_MS = 10_000L
    private const val WRITE_MS = 60_000L
    private const val MAX_KEPT = 20
    private var warnedAt = -WARN_GAP_MS
    private var problem: String? = null
}
