package app.rsmusa.data

import java.io.File
import java.io.IOException

/**
 * What the lyrics editor starts from; [problem] says why the file must be left alone. With a [tag]
 * the words are that property of the song's own tags, not a `.lrc` file.
 */
data class LrcDraft(val name: String, val text: String, val problem: String? = null, val tag: String? = null)

/** Editing the `.lrc` file next to a song. Reads and writes the disk: not for the main thread. */
object LrcEdit {
    private const val MAX_CHARS = 100_000

    /** The words kept inside the song file. */
    fun embedded(songPath: String): LrcDraft {
        val name = "Embedded lyrics"
        val tags = TagWriter.read(songPath)
            ?: return LrcDraft(name, "", "The tags of this file cannot be edited")
        // Written back where they were found: files name this tag in more than one way.
        val key = tags.keys.firstOrNull { it == "LYRICS" }
            ?: tags.keys.firstOrNull { it == "UNSYNCEDLYRICS" || it.startsWith("LYRICS:") }
            ?: "LYRICS"
        return LrcDraft(name, tags[key].orEmpty(), tag = key)
    }

    fun draft(songPath: String): LrcDraft {
        val file = target(songPath)
        if (!file.isFile) {
            // No file yet: start from the words in the song's tag, if it has any.
            return LrcDraft(file.name, Lyrics.embedded(songPath).orEmpty())
        }
        val read = Lyrics.raw(songPath)
        val text = read?.text
        val problem = when {
            text == null -> "This .lrc file cannot be read"
            // Saving would replace whatever was not understood.
            read?.unicode == false || '\uFFFD' in text || '\u0000' in text -> "This .lrc file is not UTF-8, it cannot be edited here"
            text.length > MAX_CHARS -> "This .lrc file is too big to edit here"
            else -> null
        }
        return LrcDraft(file.name, text.orEmpty(), problem)
    }

    /** Written beside first, then moved over, so a failure leaves the old file whole. */
    fun save(songPath: String, text: String): Boolean {
        val file = target(songPath)
        val beside = File(file.path + ".rsmusa-tmp")
        return try {
            beside.writeText(text)
            if (!beside.renameTo(file)) throw IOException("rename refused")
            true
        } catch (e: IOException) {
            beside.delete()
            false
        }
    }

    private fun target(songPath: String): File {
        val base = songPath.substringBeforeLast('.')
        return listOf("$base.lrc", "$base.LRC").map(::File).firstOrNull { it.isFile } ?: File("$base.lrc")
    }
}
