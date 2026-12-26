package app.rsmusa.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rsmusa.data.listedAlbumArtist
import app.rsmusa.data.Playlists
import app.rsmusa.data.Song
import app.rsmusa.data.albumKey
import app.rsmusa.data.albumMember
import app.rsmusa.data.albumName
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import kotlinx.coroutines.launch

/** Places of the pages in the bottom bar. */
private const val QUEUE = 0
private const val PLAYER = 1
private const val FOLDERS = 2
private const val ALBUMS = 3
private const val ARTISTS = 4
private const val GENRES = 5
private const val ALL_SONGS = 6
private const val SEARCH = 7
private const val MENU = 8

/** Behind a tab bar on top and the status bar over it. */
private val BarFill = Color(0xFF181818)

/** Set to have the player page shown, from outside the pages. */
object ShowPlayer {
    var asked by mutableStateOf(false)
}

@Composable
fun Pages() {
    // The pages there are, side by side in bar order; the Player is always second.
    val pages = TabBarSettings.pages()
    val onTop = TabBarSettings.top
    val pager = rememberPagerState(initialPage = PLAYER) { TabBarSettings.pages().size }
    fun shownPlace() = pages.getOrElse(pager.currentPage) { PLAYER }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val state by Playback.state.collectAsStateWithLifecycle()
    // The folder being looked into ("" for the list of folders), and the song to point out in it.
    var folder by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf(0L) }
    // The page the folder was opened from, or -1 for the list of folders.
    var from by rememberSaveable { mutableStateOf(-1) }
    // Kept here, so that the folder list is where it was on coming back.
    val folderList = rememberLazyListState()
    var folderSettings by rememberSaveable { mutableStateOf(false) }
    // The structure as it was when the settings were opened.
    var treeBefore by rememberSaveable { mutableStateOf(false) }
    // The folder of the hierarchical view whose own songs are open, or "".
    var ownSongs by rememberSaveable { mutableStateOf("") }
    val tree = rememberFolderTree(TabSettings.folderTree)
    // The list open on the Playlists tab, or "" for the tab itself.
    var playlist by rememberSaveable { mutableStateOf("") }
    // The open playlist is in its edit mode.
    var editing by rememberSaveable { mutableStateOf(false) }
    // An edit left behind in any way is forgotten.
    if (!editing) LaunchedEffect(Unit) { dropEdits() }
    // The album, artist and genre open on their tabs, or "" for the tab itself.
    var album by rememberSaveable { mutableStateOf("") }
    var artist by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    // The song to point out on an album, artist or genre page reached from it, or 0.
    var tagTarget by rememberSaveable { mutableStateOf(0L) }
    // Goes up with each jump from a song, so that the same jump made again blinks again. One for
    // each page a jump can open, so that the others stay as they are.
    var folderJump by rememberSaveable { mutableStateOf(0) }
    var albumJump by rememberSaveable { mutableStateOf(0) }
    var artistJump by rememberSaveable { mutableStateOf(0) }
    var genreJump by rememberSaveable { mutableStateOf(0) }
    // Keeps a tab's place and search while something on it is open.
    val tabs = rememberSaveableStateHolder()
    var menu by remember { mutableStateOf(false) }
    // Black over a page that a jump from a song has just opened.
    val fade = remember { Animatable(0f) }

    fun go(place: Int) {
        val index = pages.indexOf(place)
        if (index < 0) {
            Toast.makeText(context, "This tab is hidden", Toast.LENGTH_SHORT).show()
        } else {
            scope.launch { pager.scrollToPage(index) }
        }
    }
    val toPlayer = { go(PLAYER) }
    LaunchedEffect(ShowPlayer.asked) {
        if (ShowPlayer.asked) {
            menu = false
            toPlayer()
            ShowPlayer.asked = false
        }
    }
    LaunchedEffect(ShowPlaylist.asked) {
        val id = ShowPlaylist.asked ?: return@LaunchedEffect
        menu = false
        playlist = "$OWN$id"
        editing = false
        go(ALL_SONGS)
        ShowPlaylist.asked = null
    }
    val openFolder: (String, Long) -> Unit = { path, id ->
        val place = shownPlace()
        scope.fadeIn(fade)
        folder = path
        ownSongs = ""
        target = id
        folderJump++
        if (place != FOLDERS) from = place
        go(FOLDERS)
    }

    val openTag: (TagLink, Song) -> Unit = { tag, song ->
        fun key(name: String) = "${tag.name}\n${name.ifEmpty { "<unknown>" }}"
        tagTarget = song.id
        scope.fadeIn(fade)
        when (tag) {
            TagLink.ALBUM -> {
                album = albumKey(song)
                albumJump++
                go(ALBUMS)
            }
            TagLink.ARTIST -> {
                artist = key(song.artist)
                artistJump++
                go(ARTISTS)
            }
            TagLink.ALBUM_ARTIST -> {
                artist = key(song.listedAlbumArtist)
                artistJump++
                go(ARTISTS)
            }
            TagLink.COMPOSER -> {
                artist = key(song.composer)
                artistJump++
                go(ARTISTS)
            }
            TagLink.GENRE -> {
                genre = key(song.genre)
                genreJump++
                go(GENRES)
            }
        }
    }

    val openMost = {
        playlist = SmartList.MOST.name
        editing = false
        go(ALL_SONGS)
    }

    // Leaving a page puts the keyboard away.
    LaunchedEffect(pager.settledPage) { focus.clearFocus() }
    val exitAsked = TabBack(pager, PLAYER, pages, toPlayer)

    CompositionLocalProvider(LocalOpenTag provides openTag, LocalOpenMost provides openMost) {
        HorizontalPager(pager, Modifier.fillMaxSize().background(Color.Black), key = { TabBarSettings.pages().getOrElse(it) { _ -> -1 } }) { index ->
            val shown = pager.settledPage == index
            val tabBar: @Composable () -> Unit = {
                StillBar(pager, index, pages) {
                    if (it == MENU) {
                        menu = true
                    } else {
                        if (it == FOLDERS) {
                            folder = ""
                            ownSongs = ""
                            target = 0L
                            from = -1
                        }
                        if (it == ALL_SONGS) {
                            playlist = ""
                            editing = false
                        }
                        if (it == ALBUMS) album = ""
                        if (it == ARTISTS) artist = ""
                        if (it == GENRES) genre = ""
                        go(it)
                    }
                }
            }
            // A bar on top is drawn here; the pages then have none of their own.
            val bar: @Composable () -> Unit = if (onTop) ({}) else tabBar
            val place = pages.getOrElse(index) { PLAYER }
            // The player draws the top bar itself, over its background; search has none.
            val headed = onTop && place != PLAYER && place != SEARCH
            Column(Modifier.fillMaxSize()) {
            if (headed) Box(Modifier.fillMaxWidth().background(BarFill).statusBarsPadding()) { tabBar() }
            val under = if (headed) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier
            Box(Modifier.weight(1f).fillMaxWidth().then(under)) {
                when (place) {
                    QUEUE -> QueuePage(state, shown, onPlayer = toPlayer, onFolder = openFolder, bar = bar)
                    ALBUMS -> if (album.isEmpty()) {
                        tabs.SaveableStateProvider("albums") {
                            AlbumsPage(state, onOpen = { album = it; tagTarget = 0L }, bar = bar)
                        }
                    } else {
                        val back = { album = "" }
                        BackHandler(enabled = shown, onBack = back)
                        key(album) {
                            FolderPage(state, album, tagTarget, back, toPlayer, openFolder, bar, albumName(album), albumMember(album), "album:$album", kinds = if (TabSettings.albumSplit) NAME_CARDS else emptyList(), jump = albumJump)
                        }
                    }
                    ARTISTS -> if (artist.isEmpty()) {
                        tabs.SaveableStateProvider("artists") {
                            ArtistsPage(state, onOpen = { artist = it; tagTarget = 0L }, bar = bar)
                        }
                    } else {
                        val back = { artist = "" }
                        BackHandler(enabled = shown, onBack = back)
                        key(artist) {
                            FolderPage(state, artist, tagTarget, back, toPlayer, openFolder, bar, groupName(artist), groupMember(artist), "artist:$artist", kinds = if (TabSettings.artistSplit) listOf(CardKind.ALBUMS) else emptyList(), jump = artistJump)
                        }
                    }
                    GENRES -> if (genre.isEmpty()) {
                        tabs.SaveableStateProvider("genres") {
                            GenresPage(state, onOpen = { genre = it; tagTarget = 0L }, bar = bar)
                        }
                    } else {
                        val back = { genre = "" }
                        BackHandler(enabled = shown, onBack = back)
                        key(genre) {
                            FolderPage(state, genre, tagTarget, back, toPlayer, openFolder, bar, groupName(genre), groupMember(genre), "genre:$genre", kinds = if (TabSettings.genreSplit) CardKind.entries else emptyList(), jump = genreJump)
                        }
                    }
                    PLAYER -> PlayerPage(state, shown, onFolder = openFolder, bar = bar, top = if (onTop) tabBar else ({}))
                    ALL_SONGS -> if (playlist.isEmpty()) {
                        PlaylistsPage(
                            state,
                            onOpen = { playlist = it.name },
                            onOpenOwn = {
                                editing = false
                                playlist = "$OWN$it"
                            },
                            onEdit = {
                                editing = true
                                playlist = "$OWN$it"
                            },
                            onPlayer = toPlayer,
                            bar = bar,
                        )
                    } else {
                        val back = {
                            playlist = ""
                            editing = false
                        }
                        BackHandler(enabled = shown, onBack = back)
                        key(playlist) {
                            val kind = SmartList.entries.firstOrNull { it.name == playlist }
                            if (kind == null) {
                                OwnPlaylistPage(
                                    state, playlist.removePrefix(OWN), shown, editing, { editing = it },
                                    back, toPlayer, openFolder, bar,
                                )
                            } else if (kind == SmartList.ALL) {
                                SongsPage(state, onBack = back, onPlayer = toPlayer, onFolder = openFolder, bar = bar)
                            } else {
                                SmartListPage(state, kind, back, toPlayer, openFolder, bar)
                            }
                        }
                    }
                    SEARCH -> SearchPage(state, shown, onBack = toPlayer, onPlayer = toPlayer, onFolder = openFolder, bar = bar)
                    else -> {
                        // A folder reached from a song or another tab is shown with its songs.
                        val inTree = TabSettings.folderTree && from < 0 && target == 0L
                        val node = if (inTree) tree?.folder(folder) else null
                        val treePage = inTree && (ownSongs.isEmpty() || ownSongs != folder) &&
                            (folder.isEmpty() || node?.dirs?.isNotEmpty() == true)
                        // Back goes up in the tree, else to where the folder was opened from.
                        val back: () -> Unit = {
                            if (ownSongs.isNotEmpty() && ownSongs == folder) {
                                ownSongs = ""
                                if (folder == tree?.top) folder = ""
                            } else if (TabSettings.folderTree && from < 0) {
                                folder = tree?.parent(folder).orEmpty()
                                target = 0L
                            } else {
                                folder = ""
                                target = 0L
                                if (from >= 0) go(from)
                                from = -1
                            }
                        }
                        if (treePage) {
                            if (folder.isNotEmpty()) BackHandler(enabled = shown, onBack = back)
                            tabs.SaveableStateProvider("tree:$folder") {
                                FolderTreePage(
                                    node,
                                    tree,
                                    onBack = if (folder.isEmpty()) null else back,
                                    onOpen = { path ->
                                        folder = path
                                        target = 0L
                                        from = -1
                                    },
                                    onOwnSongs = { path ->
                                        folder = path
                                        // With folders below it, Back returns to its own tree page.
                                        ownSongs = if (tree?.folder(path)?.dirs?.isNotEmpty() == true) path else ""
                                        target = 0L
                                        from = -1
                                    },
                                    onSettings = {
                                        treeBefore = TabSettings.folderTree
                                        folderSettings = true
                                    },
                                    onPlayer = toPlayer,
                                    bar = bar,
                                )
                            }
                        } else if (folder.isEmpty()) {
                            FoldersPage(
                                state,
                                folderList,
                                onOpen = { path ->
                                    folder = path
                                    target = 0L
                                    from = -1
                                },
                                onPlayer = toPlayer,
                                onSettings = {
                                        treeBefore = TabSettings.folderTree
                                        folderSettings = true
                                    },
                                bar = bar,
                            )
                        } else {
                            BackHandler(enabled = shown, onBack = back)
                            key(folder) {
                                FolderPage(state, folder, target, back, toPlayer, openFolder, bar, jump = folderJump)
                            }
                        }
                    }
                }
            }
            }
        }
    }
    PageFade(fade)
    // After the pages, so that Back closes it first.
    AddToPlaylists()
    AddToQueue()
    AdvancedShuffleBox(toPlayer)
    TagEditor()
    ConfirmBox()
    MoveBox()
    PreviewBox()
    if (folderSettings) {
        FolderSettings {
            folderSettings = false
            // A folder page of the other structure may have no place in this one.
            if (TabSettings.folderTree != treeBefore) {
                folder = ""
                ownSongs = ""
                target = 0L
                from = -1
            }
        }
    }
    if (menu) AppMenu(state) { menu = false }
    if (exitAsked) BackToExitBar()
}

/** An album is split by the names on its songs. */
private val NAME_CARDS = listOf(CardKind.ARTISTS, CardKind.ALBUM_ARTISTS, CardKind.COMPOSERS)

/** Marks the open entry of the Playlists tab as one of the user's own. */
private const val OWN = "own:"

@Composable
private fun OwnPlaylistPage(
    state: PlayState,
    id: String,
    shown: Boolean,
    editing: Boolean,
    onEditing: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPlayer: () -> Unit,
    onFolder: (String, Long) -> Unit,
    bar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val playlists by Playlists.all.collectAsStateWithLifecycle()
    // Empty until the playlists are read, after the app was closed with this page open.
    val playlist = playlists.firstOrNull { it.id.toString() == id }
    val box = rememberPlaylistBox()
    val picking = "$OWN$id"
    Box(Modifier.fillMaxSize()) {
        if (editing && playlist != null) {
            PlaylistEdit(
                playlist, shown,
                onDone = { onEditing(false) },
                onSelect = {
                    selectionOf(picking).begin()
                    onEditing(false)
                },
                onPlayer, onFolder, bar,
            )
        } else {
            val actions = remember(playlist?.id) {
                playlist?.let { list ->
                    PlaylistActions(
                        edit = { onEditing(true) },
                        more = { box.menu = list.id },
                        // Taking out the only song takes the playlist away too.
                        drop = { song ->
                            val now = Playlists.all.value.firstOrNull { it.id == list.id }
                            if (now?.paths == listOf(song.path)) {
                                Playlists.remove(list.id)
                                dropPlaylistShortcut(context, list.id)
                                onBack()
                            } else {
                                Playlists.take(list.id, setOf(song.path))
                            }
                        },
                    )
                }
            }
            FolderPage(
                state, picking, 0L, onBack, onPlayer, onFolder, bar,
                heading = playlist?.name.orEmpty(),
                picking = picking,
                paths = playlist?.paths.orEmpty(),
                own = actions,
            )
        }
        PlaylistMenuLayer(
            box,
            onPage = true,
            onEdit = { onEditing(true) },
            onPlayer = onPlayer,
            onSelect = { _, _ -> selectionOf(picking).begin() },
            onRemoved = onBack,
        )
    }
}
