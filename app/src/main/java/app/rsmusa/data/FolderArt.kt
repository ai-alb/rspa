package app.rsmusa.data

import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * A cover picture lying next to the song, for folders Android's thumbnailer skips
 * (Downloads) and picture types it ignores (`.jpeg`, `.webp`).
 */
object FolderArt {
    private const val MAX_BYTES = 16L * 1024 * 1024
    private val names = listOf("cover", "folder", "front", "album", "albumart")
    private val types = setOf("jpg", "jpeg", "png", "webp")

    /** Picture path per folder, "" for none, so each folder is listed once. */
    private val found = ConcurrentHashMap<String, String>()

    /** The picture file next to the song, if there is one. */
    fun file(songPath: String): File? {
        val folder = File(songPath).parent ?: return null
        val path = found.getOrPut(folder) { find(folder) }
        return if (path.isEmpty()) null else File(path)
    }

    /** Folders are listed again when next asked: a picture may have been added. */
    fun rescanned() = found.clear()

    fun picture(songPath: String): ByteArray? {
        val image = file(songPath) ?: return null
        return try {
            image.takeIf { it.length() <= MAX_BYTES }?.readBytes()
        } catch (_: IOException) {
            null
        }
    }

    private fun find(folder: String): String {
        var best: File? = null
        var bestRank = names.size
        for (file in File(folder).listFiles().orEmpty()) {
            if (file.extension.lowercase() !in types) continue
            val rank = names.indexOf(file.nameWithoutExtension.lowercase())
            if (rank in 0 until bestRank && file.isFile) {
                best = file
                bestRank = rank
            }
        }
        return best?.path.orEmpty()
    }
}
