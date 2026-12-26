package app.rsmusa.data

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaScannerConnection
import android.os.SystemClock
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

object Library {
    private lateinit var context: Context
    private lateinit var db: Db
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Scans only, so that they can be stopped without the rest. */
    private val scans = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanLock = Mutex()

    private val _songs = MutableStateFlow<Songs?>(null)
    /** Null until the saved library has been loaded. */
    val songs: StateFlow<Songs?> = _songs

    private val _scanError = MutableStateFlow<String?>(null)

    /** Why the last scan failed, or null. */
    val scanError: StateFlow<String?> = _scanError

    private val _scanning = MutableStateFlow<ScanProgress?>(null)
    /** Null while no scan runs. */
    val scanning: StateFlow<ScanProgress?> = _scanning

    private val _moving = MutableStateFlow<String?>(null)
    /** How far a move of files is, in words; null while none runs. */
    val moving: StateFlow<String?> = _moving

    private lateinit var prefs: SharedPreferences
    /** The chosen folders, or null for all. Guarded by this object's lock. */
    private var folders: Set<String>? = null
    /** The folders music is shown from; empty for all. */
    var chosenFolders: Set<String> = emptySet()
        private set
    /** Folders left out, with all below them. */
    var excludedFolders: Set<String> = emptySet()
        private set
    /** Songs shorter than this are left out; zero leaves none out. */
    var minDurationMs = 0L
        private set

    fun init(app: Context) {
        context = app
        prefs = app.getSharedPreferences("library", Context.MODE_PRIVATE)
        // Before v1.25 a choice could be kept while all folders were shown.
        if (prefs.getBoolean("chosen", false)) {
            chosenFolders = prefs.getStringSet("folders", null)?.toSet().orEmpty()
        }
        folders = chosenFolders.ifEmpty { null }
        excludedFolders = prefs.getStringSet("excluded", null)?.toSet().orEmpty()
        minDurationMs = prefs.getLong("min_duration", 0L)
        db = Db(app)
        // Taken here, not inside the coroutine, so that a scan cannot start before the load.
        scanLock.tryLock()
        scope.launch {
            try {
                TagWriter.recover(app)
                val saved = db.all()
                if (saved.isNotEmpty()) publish(sorted(saved))
            } finally {
                scanLock.unlock()
            }
        }
    }

    /**
     * Looks for added, changed and removed files. Call once file access is granted. With [reload]
     * what is read from the files themselves is read again, unchanged files too.
     */
    fun rescan(onOpen: Boolean = false, reload: Boolean = false) {
        scans.launch {
            scanLock.lock()
            try {
                // With automatic scans off, opening the app only scans while there is no library.
                if (onOpen && !TagRules.autoScan && !_songs.value?.all.isNullOrEmpty()) return@launch
                val start = SystemClock.elapsedRealtime()
                _scanning.value = ScanProgress()
                scan(reload)
                // A scan with nothing new ends at once; its box stays long enough to be seen.
                delay(MIN_SCAN_MS - (SystemClock.elapsedRealtime() - start))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scanError.value = e.message ?: e.javaClass.simpleName
            } finally {
                // Lists wait for a first library, also after a scan that failed or was stopped.
                if (_songs.value == null) publish(emptyList())
                _scanning.value = null
                scanLock.unlock()
            }
        }
    }

    /** Stops the running scan. */
    fun cancelScan() {
        scans.coroutineContext.cancelChildren()
    }

    /**
     * Deletes the files of [songs] for good, with their `.lrc` files, and drops them from the
     * library. [onDone] runs on the
     * main thread with the ids that are gone and the number of files that could not be deleted.
     */
    fun delete(songs: List<Song>, onDone: (Set<Long>, Int) -> Unit) {
        scope.launch {
            val gone = HashSet<Long>()
            scanLock.lock()
            try {
                for (song in songs) if (deleteFile(song)) gone.add(song.id)
                if (gone.isNotEmpty()) {
                    deleteLyrics(songs.filter { it.id in gone }, gone)
                    synchronized(this@Library) {
                        _songs.value?.let { now -> publish(now.all.filter { it.id !in gone }) }
                    }
                    db.apply(emptyList(), gone.toList())
                }
            } catch (e: Exception) {
            } finally {
                scanLock.unlock()
            }
            val failed = songs.count { it.id !in gone }
            withContext(Dispatchers.Main) { onDone(gone, failed) }
        }
    }

    /** True once the file is not there any more. Android's index row goes with it. */
    private fun deleteFile(song: Song): Boolean = try {
        val file = File(song.path)
        // The path in the condition guards against a stale id naming another file.
        context.contentResolver.delete(song.uri, "${MediaStore.Audio.Media.DATA} = ?", arrayOf(song.path))
        !file.exists() || file.delete()
    } catch (e: Exception) {
        false
    }

    /**
     * Deletes the `.lrc` files of the [deleted] songs. One stays while a song that is not [gone],
     * of the same folder and name, still uses it.
     */
    private fun deleteLyrics(deleted: List<Song>, gone: Set<Long>) {
        // Storage takes no notice of letter case in names.
        fun stem(song: Song) = song.path.substringBeforeLast('.').lowercase()
        val used = _songs.value?.all.orEmpty().filter { it.id !in gone }.mapTo(HashSet(), ::stem)
        for (song in deleted) if (stem(song) !in used) Mover.deleteLyrics(File(song.path))
    }

    /**
     * Moves the files of [songs] into [dir]. Play counts, hearts and playlists follow by path.
     * [onDone] runs on the main thread.
     */
    fun move(songs: List<Song>, dir: File, onDone: (Moved) -> Unit) {
        val wanted = songs.distinctBy { it.id }
        stopWriting = false
        _moving.value = "Moving…"
        scope.launch {
            val paths = LinkedHashMap<String, String>()
            val ids = HashMap<Long, Long>()
            val gone = HashSet<Long>()
            scanLock.lock()
            try {
                // Songs of one folder and one name share one `.lrc` file.
                val users = _songs.value?.all.orEmpty().groupingBy { it.path.substringBeforeLast('.').lowercase() }.eachCount()
                wanted.asSequence().takeWhile { !stopWriting }.forEachIndexed { i, song ->
                    _moving.value = "Moving ${i + 1} / ${wanted.size}"
                    val shared = (users[song.path.substringBeforeLast('.').lowercase()] ?: 0) > 1
                    Mover.move(song, dir, shared)?.let {
                        paths[song.path] = it
                        // At once: the app can be killed before the last file is done.
                        val one = mapOf(song.path to it)
                        Stats.carry(one)
                        Playlists.carry(one)
                    }
                }
                follow(wanted, paths, ids, gone)
            } catch (e: Exception) {
            } finally {
                _scanning.value = null
                scanLock.unlock()
                _moving.value = null
            }
            val result = Moved(ids, gone, wanted.size - paths.size)
            withContext(Dispatchers.Main) { onDone(result) }
        }
    }

    /**
     * Copies the files of [songs] into [dir]; the copies are new songs to the library. [onDone] runs
     * on the main thread with the number of files that were not copied.
     */
    fun copy(songs: List<Song>, dir: File, onDone: (Int) -> Unit) {
        val wanted = songs.distinctBy { it.id }
        stopWriting = false
        _moving.value = "Copying\u2026"
        scope.launch {
            val made = ArrayList<String>()
            scanLock.lock()
            try {
                wanted.asSequence().takeWhile { !stopWriting }.forEachIndexed { i, song ->
                    _moving.value = "Copying ${i + 1} / ${wanted.size}"
                    Mover.copy(song, dir)?.let { made.add(it) }
                }
                if (made.isNotEmpty()) {
                    index(made)
                    scan()
                }
            } catch (e: Exception) {
            } finally {
                _scanning.value = null
                scanLock.unlock()
                _moving.value = null
            }
            val failed = wanted.size - made.size
            withContext(Dispatchers.Main) { onDone(failed) }
        }
    }

    /**
     * Makes a second file of [song] in its folder, a new song to the library. [onDone] runs on the
     * main thread with the new file's name, or null if no copy was made.
     */
    fun duplicate(song: Song, onDone: (String?) -> Unit) {
        _moving.value = "Duplicating\u2026"
        scope.launch {
            var made: String? = null
            scanLock.lock()
            try {
                made = Mover.duplicate(song)
                made?.let {
                    index(listOf(it))
                    scan()
                    // A year the app holds for the file (see keepYears) is the copy's too.
                    if (song.year != 0) keepYears(mapOf(it to song.year))
                }
            } catch (e: Exception) {
            } finally {
                _scanning.value = null
                scanLock.unlock()
                _moving.value = null
            }
            val name = made?.substringAfterLast('/')
            withContext(Dispatchers.Main) { onDone(name) }
        }
    }

    /**
     * Renames the folder at [path] to [name]. Nothing is overwritten. Everything kept by path
     * follows. [onDone] runs on the main thread; [Moved.failed] is 1 if the folder kept its name.
     */
    fun renameFolder(path: String, name: String, onDone: (Moved) -> Unit) {
        _moving.value = "Renaming\u2026"
        scope.launch {
            val ids = HashMap<Long, Long>()
            val gone = HashSet<Long>()
            var renamed = false
            scanLock.lock()
            try {
                val source = File(path)
                val target = File(source.parentFile, name)
                val taken = target.exists() && !target.path.equals(path, ignoreCase = true)
                val valid = '/' !in name && name != "." && name != ".."
                if (valid && source.isDirectory && !taken && source.renameTo(target)) {
                    renamed = true
                    fun now(old: String) =
                        if (old == path || old.startsWith("$path/")) target.path + old.removePrefix(path) else old
                    setFolders(chosenFolders.map(::now).toSet(), excludedFolders.map(::now).toSet())
                    val inside = _songs.value?.all.orEmpty().filter { it.path.startsWith("$path/") }
                    follow(inside, inside.associate { it.path to now(it.path) }, ids, gone)
                }
            } catch (e: Exception) {
            } finally {
                _scanning.value = null
                scanLock.unlock()
                _moving.value = null
            }
            val result = Moved(ids, gone, if (renamed) 0 else 1)
            withContext(Dispatchers.Main) { onDone(result) }
        }
    }

    /** Starts the progress words of a tag write to many files, which can be stopped. */
    const val SAVING_MANY = "Saving "

    @Volatile
    private var stopWriting = false

    /** No further file of a running tag write, move or copy is begun; finished ones stay so. */
    fun stopRetag() {
        stopWriting = true
    }

    /**
     * Writes [changes] into the tags of [songs], and the [cover] if one is given, one file at a
     * time, then reads the library afresh. [onDone] runs on the main thread with the number of
     * files written and the number that did not take the change.
     */
    fun retag(songs: List<Song>, changes: Map<String, String>, cover: CoverEdit?, onDone: (Int, Int) -> Unit) =
        write(songs, cover, { changes }, onDone)

    /** As [retag], with changes of its own for each song, by song id. A song with none is left alone. */
    fun retagEach(songs: List<Song>, changes: Map<Long, Map<String, String>>, onDone: (Int, Int) -> Unit) =
        write(songs.filter { !changes[it.id].isNullOrEmpty() }, null, { changes.getValue(it.id) }, onDone)

    private fun write(
        songs: List<Song>,
        cover: CoverEdit?,
        changes: (Song) -> Map<String, String>,
        onDone: (Int, Int) -> Unit,
    ) {
        val wanted = songs.distinctBy { it.id }
        stopWriting = false
        _moving.value = "Saving\u2026"
        scope.launch {
            val years = HashMap<String, Int>()
            var failed = 0
            scanLock.lock()
            try {
                for ((i, song) in wanted.withIndex()) {
                    if (stopWriting) break
                    if (wanted.size > 1) _moving.value = "$SAVING_MANY${i + 1} / ${wanted.size}"
                    val tags = TagWriter.save(context, song.path, changes(song), cover)
                    if (tags == null) failed++ else years[song.path] = yearIn(tags["DATE"])
                }
                if (years.isNotEmpty()) {
                    _moving.value = "Saving\u2026"
                    index(years.keys)
                    scan()
                    keepYears(years)
                }
            } catch (e: Exception) {
            } finally {
                _scanning.value = null
                scanLock.unlock()
                _moving.value = null
            }
            withContext(Dispatchers.Main) { onDone(years.size, failed) }
        }
    }

    private fun yearIn(date: String?): Int =
        date?.let { Regex("""(?<!\d)[12]\d{3}(?!\d)""").find(it) }?.value?.toInt() ?: 0

    /**
     * TagLib saves MP3 tags as ID3 2.4, whose year Android's index does not read: the year the file
     * has is set here, and scans keep it while the file stays as it is. [years] is by path.
     */
    private fun keepYears(years: Map<String, Int>) {
        val changed = synchronized(this) {
            val all = _songs.value?.all.orEmpty()
            val new = all.mapNotNull { song ->
                val year = years[song.path]
                if (year == null || year == song.year) null else song.copy(year = year)
            }
            if (new.isEmpty()) return
            val byId = new.associateBy { it.id }
            publish(all.map { byId[it.id] ?: it })
            new
        }
        db.apply(changed, emptyList())
    }

    /**
     * After files of [songs] changed place ([paths]: old to new): carries over what is kept by path,
     * reads the library afresh and notes the songs Android gave a new id or lost. Needs the scan lock.
     */
    private suspend fun follow(
        songs: List<Song>,
        paths: Map<String, String>,
        ids: HashMap<Long, Long>,
        gone: HashSet<Long>,
    ) {
        if (paths.isEmpty()) return
        Renamed.add(paths)
        Stats.moved(paths)
        Playlists.moved(paths)
        val indexed = index(paths.keys + paths.values)
        scan()
        val now = _songs.value?.all.orEmpty().associateBy { it.path }
        for (song in songs) {
            val new = paths[song.path] ?: continue
            val found = now[new]
            if (found == null) {
                // Not listed yet is not the same as not listed: only after a full answer.
                if (indexed) gone.add(song.id)
            } else if (found.id != song.id) {
                ids[song.id] = found.id
            }
        }
    }

    /** Has Android list [paths] afresh, and waits for it. False if it did not answer in time. */
    private suspend fun index(paths: Collection<String>): Boolean =
        withTimeoutOrNull(INDEX_WAIT_MS + paths.size * INDEX_EACH_MS) {
            suspendCancellableCoroutine<Unit> { waiting ->
                val left = AtomicInteger(paths.size)
                MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, _ ->
                    if (left.decrementAndGet() == 0) waiting.resume(Unit)
                }
            }
        } != null

    /** Shows the [chosen] folders, all if there are none, without the [excluded] ones. No file is touched. */
    @Synchronized
    fun setFolders(chosen: Set<String>, excluded: Set<String>) {
        chosenFolders = chosen
        excludedFolders = excluded
        folders = chosen.ifEmpty { null }
        prefs.edit()
            .putBoolean("chosen", chosen.isNotEmpty())
            .putStringSet("folders", chosen)
            .putStringSet("excluded", excluded)
            .apply()
        _songs.value?.let { publish(it.all) }
    }

    /** Leaves out songs shorter than [ms]. No file is touched. */
    @Synchronized
    fun setMinDuration(ms: Long) {
        minDurationMs = ms
        prefs.edit().putLong("min_duration", ms).apply()
        _songs.value?.let { publish(it.all) }
    }

    @Synchronized
    private fun publish(all: List<Song>) {
        _songs.value = Songs(all, folders, excludedFolders, minDurationMs)
    }

    /** Puts the songs in title order again, after the sorting settings changed. */
    fun resort() {
        scope.launch {
            scanLock.lock()
            try {
                val all = _songs.value?.all ?: return@launch
                publish(sorted(all))
            } finally {
                scanLock.unlock()
            }
        }
    }

    private suspend fun scan(reload: Boolean = false) {
        Art.rescanned()
        val old = _songs.value?.byId.orEmpty()
        val listed = Scanner.list(context) { n, all, at -> _scanning.value = ScanProgress(n, all, at.substringBeforeLast('/')) }
        currentCoroutineContext().ensureActive()
        val yearsRead = prefs.getBoolean(YearFill.DONE, false)
        val unread = ArrayList<String>()
        val merged = listed.map { new ->
            val was = old[new.id]?.takeIf { it.modified == new.modified }
            if (new.year == 0 && (reload || was == null || (!yearsRead && was.year == 0))) unread += new.path
            if (new.year == 0 && was != null) new.copy(year = was.year) else new
        }.associateBy { it.id }
        val changed = merged.values.filter { old[it.id]?.asTagged() != it }
        val removed = old.keys.filter { it !in merged }
        _scanning.value = ScanProgress(merged.size, merged.size, listed.lastOrNull()?.path.orEmpty().substringBeforeLast('/'))
        if (removed.isNotEmpty() || changed.isNotEmpty() || _songs.value == null) {
            publish(sorted(merged.values))
        }
        Art.sweep(context, merged.values)
        // Its end waits for this scan's lock, so the songs are saved before their years.
        YearFill.start(unread, prefs) { years -> scanLock.withLock { keepYears(years) } }
        db.apply(changed, removed)
        _scanError.value = null
    }

    private fun sorted(songs: Collection<Song>): List<Song> {
        val order = NameOrder(SortTag.TITLE)
        val keyed = songs.map { it.tidied(TagRules.hideAll) }.map { order.key(it.title) to it }
        return keyed.sortedBy { it.first }.map { it.second }
    }

    private const val MIN_SCAN_MS = 1000L
    private const val INDEX_WAIT_MS = 30_000L
    private const val INDEX_EACH_MS = 100L
}
