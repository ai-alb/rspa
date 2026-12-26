package app.rsmusa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role

private val HeaderFill = Color(0xFF181818)
private val TrackOn = Color(0xFF205032)
private val TrackOff = Color(0xFF4D4D4D)
private val Disabled = Color(0xFF555555)

// Names as the reference app; the value is the number of columns.
private val GRID_SIZES = listOf("Smaller" to 5, "Small" to 4, "Medium" to 3, "Big" to 2, "Bigger" to 1)

// Both lists are in the order of the reference app; the saved choice is the place in its list.
private val ALBUM_INFO = listOf(
    "Decide automatically as per the sorting type",
    "None",
    "Number of songs",
    "Duration",
    "Date updated",
    "Year",
    "Artist",
    "Album-Artist",
    "Composer",
)

private val FOLDER_INFO = listOf(
    "Decide automatically as per the sorting type",
    "None",
    "Number of songs",
    "Duration",
    "Date updated",
)

/** The choices for the rows of artists and genres. */
private val GROUP_INFO = FOLDER_INFO + "Year"

/** The settings of the Queues page. */
@Composable
fun QueueTabSettings(onClose: () -> Unit) {
    SettingsPage("Queues", onClose) {
        SwitchRow("Show album arts", TabSettings.queueArt, TabSettings::showQueueArt)
        SwitchRow("Swipe right to remove", TabSettings.queueSwipe, TabSettings::useQueueSwipe)
        SwitchRow("Quick search box", TabSettings.queueSearch, TabSettings::showQueueSearch)
        SwitchRow("Confirm before removing any queue", TabSettings.queueConfirm, TabSettings::useQueueConfirm)
        SwitchRow(
            "In queue-select dialog, Show an option to remove all other queues except the currently playing queue",
            TabSettings.queueRemoveOthers,
            TabSettings::showQueueRemoveOthers,
        )
    }
}

/** The settings of the Folders tab. */
@Composable
fun FolderSettings(onClose: () -> Unit) {
    var structure by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val linear = "Linear (all folders at once)"
    val tree = "Hierarchical (folders within folders)"
    val treeOn = TabSettings.folderTree
    SettingsPage("Folders", onClose) {
        SwitchRow("Quick search box", TabSettings.folderSearch, TabSettings::showFolderSearch)
        SettingRow("Folder tab's structure", if (treeOn) tree else linear) { structure = true }
        if (treeOn) {
            val main = TabSettings.mainFolder
            SettingRow(
                "Reset main music folder",
                if (main.isEmpty()) "Main music folder is not set yet." else shownPath(main),
                enabled = main.isNotEmpty(),
            ) { TabSettings.useMainFolder("") }
            SettingRow(
                "Show extra info in the list of folders",
                "Not available for hierarchical folder structure",
                enabled = false,
            ) {}
        } else {
            SettingRow("Show extra info in the list of folders") { info = true }
            SettingRow("Reset main music folder", "Not available for linear folder structure", enabled = false) {}
        }
    }
    if (structure) {
        ChoiceBox("Folder tab's structure", listOf(linear, tree), if (treeOn) 1 else 0, {
            TabSettings.useFolderTree(it == 1)
        }) { structure = false }
    }
    if (info) {
        ChoiceBox("Show extra info in the list of folders", FOLDER_INFO, TabSettings.folderInfo, {
            TabSettings.useFolderInfo(it)
        }) { info = false }
    }
}

private val ALBUM_VIEWS = listOf("List without thumbnail", "List with thumbnail", "Grid view")

/** The settings of the Albums tab. */
@Composable
fun AlbumSettings(onClose: () -> Unit) {
    var mode by remember { mutableStateOf(false) }
    var sizes by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val size = GRID_SIZES.indexOfFirst { it.second == TabSettings.albumColumns }.coerceAtLeast(0)
    val view = TabSettings.albumView.coerceIn(ALBUM_VIEWS.indices)
    SettingsPage("Albums", onClose) {
        SettingRow("Album view mode", ALBUM_VIEWS[view]) { mode = true }
        SettingRow("Grid size", GRID_SIZES[size].first, enabled = view == TabSettings.VIEW_GRID) { sizes = true }
        SettingRow("Show extra info in the list of albums") { info = true }
        SwitchRow(
            "Split songs of each album into subcategories such as its artists, album-artists or composers",
            TabSettings.albumSplit,
            TabSettings::splitAlbums,
        )
        SwitchRow("Quick search box", TabSettings.albumSearch, TabSettings::showAlbumSearch)
    }
    if (mode) {
        ChoiceBox("Album view mode", ALBUM_VIEWS, view, {
            TabSettings.useAlbumView(it)
        }) { mode = false }
    }
    if (sizes) {
        val medium = GRID_SIZES.indexOfFirst { it.first == "Medium" }
        ChoiceBox(
            "Grid size",
            GRID_SIZES.map { it.first },
            size,
            { TabSettings.useAlbumColumns(GRID_SIZES[it].second) },
            // Only when there is something to go back from.
            onReset = if (size == medium) null else ({ TabSettings.useAlbumColumns(GRID_SIZES[medium].second) }),
        ) { sizes = false }
    }
    if (info) {
        ChoiceBox("Show extra info in the list of albums", ALBUM_INFO, TabSettings.albumInfo, {
            TabSettings.useAlbumInfo(it)
        }) { info = false }
    }
}

/** The settings of the Artists tab. */
@Composable
fun ArtistSettings(onClose: () -> Unit) {
    var info by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    SettingsPage("Artists", onClose) {
        SettingRow("Show extra info in the list of artists") { info = true }
        SwitchRow(
            "Split songs of each artist/album-artist/composers into subcategories such as their albums",
            TabSettings.artistSplit,
            TabSettings::splitArtists,
        )
        SettingRow("Sort albums of an artist/album-artist/composer") { sorting = true }
        SwitchRow("Quick search box", TabSettings.artistSearch, TabSettings::showArtistSearch)
    }
    if (info) {
        ChoiceBox("Show extra info in the list of artists", GROUP_INFO, TabSettings.artistInfo, {
            TabSettings.useArtistInfo(it)
        }) { info = false }
    }
    if (sorting) {
        val sorts = directions("Name") + directions("Year")
        ChoiceBox("Sort albums of an artist/album-artist/composer", sorts, TabSettings.artistAlbumSort, {
            TabSettings.useArtistAlbumSort(it)
        }) { sorting = false }
    }
}

/** The settings of the Genres tab. */
@Composable
fun GenreSettings(onClose: () -> Unit) {
    var info by remember { mutableStateOf(false) }
    SettingsPage("Genres", onClose) {
        SettingRow("Show extra info in the list of genres") { info = true }
        SwitchRow(
            "Split songs of each genre into subcategories such as albums, artists, album-artists or composer",
            TabSettings.genreSplit,
            TabSettings::splitGenres,
        )
        SwitchRow("Quick search box", TabSettings.genreSearch, TabSettings::showGenreSearch)
    }
    if (info) {
        ChoiceBox("Show extra info in the list of genres", GROUP_INFO, TabSettings.genreInfo, {
            TabSettings.useGenreInfo(it)
        }) { info = false }
    }
}

/** The settings of the Playlists tab. */
@Composable
fun PlaylistSettings(onClose: () -> Unit) {
    SettingsPage("Playlists", onClose) {
        SwitchRow("Quick search box", TabSettings.playlistSearch, TabSettings::showPlaylistSearch)
    }
}

/** A page over the whole tab, bottom bar included. Back closes it. */
@Composable
fun SettingsPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .noSwipe()
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        Box(Modifier.fillMaxWidth().background(HeaderFill).statusBarsPadding()) {
            Row(Modifier.height(shot(160f)), verticalAlignment = Alignment.CenterVertically) {
                TipBox("Back", onClose, Modifier.padding(start = shot(7f)).size(shot(131f))) {
                    Image(Icons.Back, "Back", Modifier.size(shot(70f)))
                }
                Label(title, Modifier.padding(start = shot(52f)), size = shotText(52f), bold = true)
            }
        }
        Column(
            Modifier.weight(1f).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(top = shot(12f)),
            content = content,
        )
    }
}

@Composable
fun SettingRow(title: String, value: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = shot(192f), end = shot(54f), top = shot(40f), bottom = shot(40f)),
    ) {
        Label(title, size = shotText(42f), color = if (enabled) Color.White else Disabled, lines = 2)
        if (value != null) {
            Label(value, size = shotText(37f), color = if (enabled) Grey else Disabled, lines = 4)
        }
    }
}

/** A setting that is on or off, with the switch of the screenshot. */
@Composable
private fun SwitchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = shot(150f))
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(start = shot(192f), end = shot(54f), top = shot(24f), bottom = shot(24f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, Modifier.weight(1f).padding(end = shot(60f)), size = shotText(37f), color = Grey, lines = 4)
        Switch(on)
    }
}

/** The switch of the screenshot. */
@Composable
fun Switch(on: Boolean) {
    Box(Modifier.width(shot(80f)).height(shot(52f)), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(shot(37f)).background(if (on) TrackOn else TrackOff, CircleShape))
        Box(
            Modifier
                .offset(x = shot(if (on) 28f else 0f))
                .size(shot(52f))
                .background(if (on) Green else Grey, CircleShape),
        )
    }
}

/** One choice out of a few; picking one closes the box. */
@Composable
fun ChoiceBox(
    heading: String,
    choices: List<String>,
    chosen: Int,
    onPick: (Int) -> Unit,
    onReset: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    Popup(onClose) {
        Label(
            heading,
            Modifier.padding(start = shot(63f), top = shot(60f), bottom = shot(30f)),
            size = shotText(52f),
            bold = true,
        )
        // Scrolls where the screen is too low for every choice.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            choices.forEachIndexed { i, name ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = shot(125f))
                        .clickable {
                            onPick(i)
                            onClose()
                        }
                        .padding(start = shot(69f), end = shot(40f), top = shot(16f), bottom = shot(16f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(shot(54f)).border(shot(5f), if (i == chosen) Green else Grey, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (i == chosen) Box(Modifier.size(shot(28f)).background(Green, CircleShape))
                    }
                    Label(name, Modifier.padding(start = shot(69f)), size = shotText(46f), lines = 5)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(shot(150f)), contentAlignment = Alignment.CenterEnd) {
            if (onReset != null) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .clickable {
                            onReset()
                            onClose()
                        }
                        .padding(horizontal = shot(52f), vertical = shot(30f)),
                ) {
                    Label("RESET", color = Green, size = shotText(38f), bold = true)
                }
            }
            Box(Modifier.clickable(onClick = onClose).padding(horizontal = shot(52f), vertical = shot(30f))) {
                Label("CANCEL", color = Green, size = shotText(38f), bold = true)
            }
        }
    }
}
