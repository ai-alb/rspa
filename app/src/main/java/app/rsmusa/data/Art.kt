package app.rsmusa.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import android.util.Size
import app.rsmusa.play.Behaviour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Cover pictures, shrunk while decoding. Row covers are also kept on disk between starts. */
object Art {
    private val thumbs = cache(24)
    private val covers = cache(64)
    private val none = HashSet<String>()
    private val gate = Semaphore(ROW_DECODES)

    private fun cache(megabytes: Int) = object : LruCache<String, Bitmap>(megabytes * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    // Kept per song: songs of one Android album can carry different pictures, or none.
    // The file date is part of the key, so a changed file is read again.
    private fun key(song: Song) = "${song.id}_${song.modified}"

    fun cached(song: Song): Bitmap? = if (Behaviour.loadArt) thumbs.get(key(song)) else null

    /** True once a row cover was looked for and not found. Forgotten when the app closes. */
    fun missing(song: Song): Boolean = !Behaviour.loadArt || synchronized(none) { key(song) in none }

    fun cachedFull(song: Song, px: Int): Bitmap? =
        if (Behaviour.loadArt) covers.get("${key(song)}_$px") else null

    suspend fun thumbnail(context: Context, song: Song, px: Int): Bitmap? {
        if (!Behaviour.loadArt) return null
        val key = key(song)
        thumbs.get(key)?.let { return it }
        if (missing(song)) return null
        return withContext(Dispatchers.IO) {
            gate.withPermit {
                val file = File(context.cacheDir, "thumbs/${key}_$px${folderStamp(song.path)}.jpg")
                val bitmap = saved(file)
                    ?: (load(context, song, px) ?: embedded(song.path, px) ?: folder(song.path, px))
                        ?.also { save(it, file) }
                if (bitmap == null) synchronized(none) { none.add(key) } else thumbs.put(key, bitmap)
                bitmap
            }
        }
    }

    /**
     * A folder's row cover: the picture lying in the folder if there is one, else that of the first
     * of [songs] that has one. [stamp] changes when a song of the folder does. [tree] is the folder
     * of a hierarchical row, whose [songs] may lie further down.
     */
    suspend fun folderCover(context: Context, songs: List<Song>, stamp: Long, px: Int, tree: String? = null): Bitmap? {
        if (!Behaviour.loadArt) return null
        val first = songs.firstOrNull() ?: return null
        // FolderArt looks beside the path it is given.
        val inside = if (tree == null) first.path else "$tree/."
        val own: Bitmap? = withContext(Dispatchers.IO) {
            val image = FolderArt.file(inside) ?: return@withContext null
            // Path and date of the picture are in the key, so a changed picture is read again.
            val key = "dir_${image.path.hashCode()}_${image.lastModified()}"
            thumbs.get(key) ?: gate.withPermit {
                val file = File(context.cacheDir, "thumbs/${key}_$px.jpg")
                // The folder's own row: the setting is about covers of songs.
                val bitmap = saved(file) ?: FolderArt.picture(inside)?.let { decode(it, px) }?.also { save(it, file) }
                bitmap?.also { thumbs.put(key, it) }
            }
        }
        val key = if (tree == null) {
            "any_${first.path.substringBeforeLast('/').hashCode()}_$stamp"
        } else {
            "tree_${tree.hashCode()}_$stamp"
        }
        return own ?: songCover(context, songs, key, px)
    }

    // The answer is kept per folder, so songs without a cover are not all read again for each look.
    private suspend fun songCover(context: Context, songs: List<Song>, key: String, px: Int): Bitmap? {
        thumbs.get(key)?.let { return it }
        if (synchronized(none) { key in none }) return null
        val file = File(context.cacheDir, "thumbs/${key}_$px.jpg")
        withContext(Dispatchers.IO) { saved(file) }?.let {
            thumbs.put(key, it)
            return it
        }
        // One song at a time: a row that scrolls away stops here, and other rows get their turn.
        for (song in songs) {
            val bitmap = thumbnail(context, song, px) ?: continue
            withContext(Dispatchers.IO) { save(bitmap, file) }
            thumbs.put(key, bitmap)
            return bitmap
        }
        synchronized(none) { none.add(key) }
        return null
    }

    /**
     * An album's card cover: that of the first of [songs] that has one. Kept apart from the row
     * covers, which are smaller. [stamp] changes when a song of the album does.
     */
    suspend fun albumCover(context: Context, songs: List<Song>, stamp: Long, px: Int): Bitmap? {
        if (!Behaviour.loadArt) return null
        val key = "album_${stamp}_$px"
        thumbs.get(key)?.let { return it }
        if (synchronized(none) { key in none }) return null
        val file = withContext(Dispatchers.IO) {
            File(context.cacheDir, "thumbs/$key${songs.firstOrNull()?.let { folderStamp(it.path) }.orEmpty()}.jpg")
        }
        withContext(Dispatchers.IO) { saved(file) }?.let {
            thumbs.put(key, it)
            return it
        }
        for (song in songs) {
            val bitmap = withContext(Dispatchers.IO) {
                gate.withPermit {
                    (load(context, song, px) ?: embedded(song.path, px) ?: folder(song.path, px))
                        ?.also { save(it, file) }
                }
            } ?: continue
            thumbs.put(key, bitmap)
            return bitmap
        }
        synchronized(none) { none.add(key) }
        return null
    }

    /** The large player cover: the embedded picture if there is one. */
    suspend fun full(context: Context, song: Song, px: Int): Bitmap? {
        if (!Behaviour.loadArt) return null
        return cachedFull(song, px) ?: withContext(Dispatchers.IO) {
            (embedded(song.path, px) ?: load(context, song, px) ?: folder(song.path, px))
                ?.also { covers.put("${key(song)}_$px", it) }
        }
    }

    /** The cover as stored and decoded large, for the whole-cover view. */
    class Original(val bytes: ByteArray, val bitmap: Bitmap, val file: String?)

    /** The embedded picture if one decodes, else the folder's. Not cached: it can be large. */
    suspend fun original(song: Song): Original? {
        if (!Behaviour.loadArt) return null
        return withContext(Dispatchers.IO) {
            stored(song.path)
                .mapNotNull { (bytes, file) -> decodeWithin(bytes, LARGEST_SIDE)?.let { Original(bytes, it, file) } }
                .firstOrNull()
        }
    }

    /** What the picture of [original] is, without decoding it. */
    suspend fun info(song: Song): ArtInfo? = withContext(Dispatchers.IO) {
        stored(song.path).mapNotNull { (bytes, file) -> ArtInfo.of(bytes, file) }.firstOrNull()
    }

    /** The stored pictures of a song, the embedded ones first; the folder's comes with its name. */
    private fun stored(path: String): Sequence<Pair<ByteArray, String?>> = sequence {
        for (reader in readers) reader(path)?.let { yield(it to null) }
        if (folderAllowed(path)) FolderArt.picture(path)?.let { yield(it to FolderArt.file(path)?.name) }
    }

    /** Halves the picture until no side is over [side]. */
    private fun decodeWithin(bytes: ByteArray, side: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > side) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun saved(file: File): Bitmap? = if (file.isFile) BitmapFactory.decodeFile(file.path) else null

    /** A failed write only means the cover is read from the song again next time. */
    private fun save(bitmap: Bitmap, file: File) {
        try {
            val dir = file.parentFile ?: return
            dir.mkdirs()
            val part = File.createTempFile("new", null, dir)
            try {
                val written = part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                if (written) part.renameTo(file)
            } finally {
                part.delete()
            }
        } catch (e: IOException) {
        } catch (e: RuntimeException) {
        }
    }

    // Android's thumbnail can itself be the folder's picture, so it is asked only where that may be.
    private fun load(context: Context, song: Song, px: Int): Bitmap? = try {
        if (!folderAllowed(song.path)) null else context.contentResolver.loadThumbnail(song.uri, Size(px, px), null)
    } catch (_: IOException) {
        // The usual answer for a song without a cover.
        null
    } catch (e: RuntimeException) {
        null
    }

    /** The first embedded picture that decodes: each reader can give a different one, or a damaged one. */
    private fun embedded(path: String, px: Int): Bitmap? {
        for (reader in readers) {
            val bytes = reader(path) ?: continue
            decode(bytes, px)?.let { return it }
        }
        return null
    }

    private val readers: List<(String) -> ByteArray?> = listOf(
        { path -> platformPicture(path) },
        { path -> OggArt.picture(path) },
        { path -> Id3Art.picture(path) },
    )

    private fun folder(path: String, px: Int): Bitmap? {
        if (!folderAllowed(path)) return null
        val bytes = FolderArt.picture(path) ?: return null
        return decode(bytes, px)
    }

    /** Folders holding songs of one album only, for the library last looked at. */
    @Volatile
    private var single: Pair<List<Song>, Set<String>>? = null

    private fun folderAllowed(path: String): Boolean = when (TagRules.folderPictures) {
        TagRules.NEVER -> false
        TagRules.ONE_ALBUM -> path.substringBeforeLast('/') in singleAlbumFolders()
        else -> true
    }

    private fun singleAlbumFolders(): Set<String> {
        val all = Library.songs.value?.all.orEmpty()
        single?.let { (of, folders) -> if (of === all) return folders }
        val folders = all.groupBy { it.path.substringBeforeLast('/') }
            .filterValues { songs -> songs.all { it.album == songs.first().album } }
            .keys
        single = all to folders
        return folders
    }

    // In the name of a kept cover, so that a replaced folder picture is not hidden by the old one.
    private fun folderStamp(path: String): String = FolderArt.file(path)?.let { "_${it.lastModified()}" }.orEmpty()

    private var swept = false

    /** Deletes, once a run, the row covers kept for files that have changed or gone. Disk work. */
    fun sweep(context: Context, songs: Collection<Song>) {
        if (swept || songs.isEmpty()) return
        swept = true
        val live = songs.mapTo(HashSet()) { key(it) }
        for (file in File(context.cacheDir, "thumbs").listFiles().orEmpty()) {
            // Song covers start with id and file date; folder and album ones with a word.
            val parts = file.name.split('_')
            if (parts.size >= 3 && parts[0].toLongOrNull() != null && "${parts[0]}_${parts[1]}" !in live) file.delete()
        }
    }

    /** After a scan, songs once found without a cover are looked at again. */
    fun rescanned() {
        synchronized(none) { none.clear() }
        FolderArt.rescanned()
    }

    /** Drops every kept cover, after the rule for them changed. Deletes files: not for the main thread. */
    fun forget(context: Context) {
        thumbs.evictAll()
        covers.evictAll()
        synchronized(none) { none.clear() }
        File(context.cacheDir, "thumbs").deleteRecursively()
    }

    private fun decode(bytes: ByteArray, px: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun platformPicture(path: String): ByteArray? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            r.embeddedPicture
        } catch (_: RuntimeException) {
            null
        } finally {
            r.release()
        }
    }

    private const val ROW_DECODES = 4
    private const val LARGEST_SIDE = 4096
}
