package app.rsmusa.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import app.rsmusa.data.Art
import app.rsmusa.data.SortRules
import app.rsmusa.data.TagRules
import app.rsmusa.play.Behaviour
import app.rsmusa.play.IdleClose
import app.rsmusa.play.PlayState
import app.rsmusa.play.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The pages of the settings. */
enum class SettingsAt(val title: String) {
    TOP("Settings"),
    INTERFACE("Interface"),
    AUDIO("Audio"),
    LIBRARY("Song library and tags"),
    HEADSET("Headset, Bluetooth and speakers"),
    ADVANCED("Advanced"),
    AUTOPLAY("Prevent unwanted autoplay"),
    HIDE_EXTRA("Hide extra things from tags"),
    LIBRARY_MORE("Advanced"),
    MENUS("Options and menus"),
    QUEUES_TAB("Queues"),
    NOW_PLAYING("Now playing"),
    FOLDERS_TAB("Folders"),
    ALBUMS_TAB("Albums"),
    ARTISTS_TAB("Artists"),
    GENRES_TAB("Genres"),
    PLAYLISTS_TAB("Playlists"),
    TO_SCAN("Folders to scan"),
    EXCLUDED("Excluded folders"),
    SHUFFLE("Advanced shuffle"),
    IGNORE_WORDS("Ignore certain words at beginning while sorting"),
}

/** The box open over the Advanced page. */
private enum class AdvancedBox { PREVIOUS, BACK, SHUFFLE, RANDOMIZE, SAME_NAME, NUMBERS, PLAY_PERCENT, IDLE_CLOSE, SEEK_BUTTONS, FORWARD, REWIND, ENGINE, ART_QUERY, LYRICS_QUERY, BACKGROUND, POSITIONS }

private const val PREVIOUS_TITLE = "Previous-song button behaviour"
private const val PREVIOUS_ABOUT =
    "Decides what to do when you tap on previous song button either from player, notification, lockscreen or headset"
private val PREVIOUS_CHOICES = listOf(
    "Always play previous song",
    "If current song is played for more than 10 seconds then Replay the song, else Play previous song",
)

private const val BACK_TITLE = "When I press the back button in main screen..."
private val BACK_CHOICES = listOf(
    "Remember history of tab switching and Always go to previous tabs",
    "If not in 'Now playing' tab then go there, otherwise exit the app",
)

private const val PERCENT_TITLE = "Minimum duration for considering a playback"
private const val PERCENT_ABOUT = "Minimum duration of playback required before a song is considered as played"
private val PERCENTS = listOf(10, 30, 50, 90)
private val PERCENT_CHOICES = PERCENTS.map { "$it% of its duration" }

private const val IDLE_TITLE = "Close app automatically if not playing music"
private const val IDLE_ABOUT = "Close the app after specific time if the app is not visible and not playing music"
private const val FORWARD_TITLE = "Fast-Forward duration"
private const val REWIND_TITLE = "Rewind duration"
private val IDLE_MINUTES = listOf(2, 5, 10, 30, 60, 120, 0)
private val IDLE_CHOICES = listOf("2 minutes", "5 minutes", "10 minutes", "30 minutes", "1 hour", "2 hours", "Never")

private const val ENGINE_TITLE = "Default search engine"
private const val ART_QUERY_TITLE = "Query to search Album Art"
private const val LYRICS_QUERY_TITLE = "Query to search Lyrics"
private const val QUERY_NOTE = "<t>=Title, <al>=Album, <ar>=Artist"
private val ENGINE_CHOICES = listOf("Ask every time") + SearchEngine.entries.map { it.words }

private const val SHUFFLE_TITLE = "When I turn on the 'Shuffle mode'..."
private val SHUFFLE_CHOICES = listOf("Shuffle all songs in each queue", "Only shuffle songs below the currently playing song")

private const val RANDOMIZE_TITLE = "When I select 'Randomize' sort-option for a queue..."
private val RANDOMIZE_CHOICES = listOf("Shuffle all songs in that queue", "Only shuffle songs below the currently playing song")

private const val SAME_NAME_TITLE =
    "When a queue with the same name as the source (playlist/album/artist/folder/genre) already exists..."
private val SAME_NAME_CHOICES = listOf("Replace existing queue with the source", "Merge existing queue with the source")

private const val PICTURES_TITLE = "Use folder.jpg, cover.jpg etc files when a song has no cover of its own"
private val PICTURES_CHOICES = listOf("Never", "If folder contains songs of only 1 album", "Always")

private val LYRICS_CHOICES = listOf("Embedded lyrics", ".LRC file")

private const val ALPHANUMERIC_ABOUT =
    "While using this feature, app may take slightly more time while opening and sorting big lists. " +
        "Apply this setting only where it is needed."

/** Where Back leads from [at], or null out of the settings. */
private fun above(at: SettingsAt): SettingsAt? = when (at) {
    SettingsAt.TOP -> null
    SettingsAt.INTERFACE, SettingsAt.AUDIO, SettingsAt.LIBRARY, SettingsAt.HEADSET, SettingsAt.ADVANCED -> SettingsAt.TOP
    SettingsAt.QUEUES_TAB, SettingsAt.NOW_PLAYING, SettingsAt.FOLDERS_TAB, SettingsAt.ALBUMS_TAB, SettingsAt.ARTISTS_TAB, SettingsAt.GENRES_TAB,
    SettingsAt.PLAYLISTS_TAB, SettingsAt.MENUS,
    -> SettingsAt.INTERFACE
    SettingsAt.TO_SCAN, SettingsAt.EXCLUDED, SettingsAt.HIDE_EXTRA, SettingsAt.LIBRARY_MORE -> SettingsAt.LIBRARY
    SettingsAt.SHUFFLE, SettingsAt.IGNORE_WORDS -> SettingsAt.ADVANCED
    SettingsAt.AUTOPLAY -> SettingsAt.HEADSET
}

/** The app's settings, laid out as the reference app's. */
@Composable
fun MainSettings(state: PlayState, start: SettingsAt, onClose: () -> Unit) {
    var at by rememberSaveable { mutableStateOf(start) }
    // Holds each page's scroll position while a page under it is shown.
    val pages = rememberSaveableStateHolder()
    val back: () -> Unit = {
        val up = above(at)
        // Opened on a page further down: Back leaves from there.
        if (up != null && at != start) {
            // A page left by Back starts at its top next time.
            pages.removeState(at)
            at = up
        } else {
            onClose()
        }
    }
    pages.SaveableStateProvider(at) {
        when (at) {
            SettingsAt.TOP -> SettingsPage(at.title, back) {
                val context = LocalContext.current
                MenuRow(Icons.Palette, "Interface") { at = SettingsAt.INTERFACE }
                MenuRow(Icons.VolumeUp, "Audio") { at = SettingsAt.AUDIO }
                MenuRow(Icons.Genre, "Song library and tags") { at = SettingsAt.LIBRARY }
                MenuRow(Icons.Headphones, "Headset, Bluetooth and speakers") { at = SettingsAt.HEADSET }
                // Android's own page: the only one that can give back a permission refused at the start.
                MenuRow(Icons.Notifications, "Notifications") {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }
                MenuRow(Icons.AppSettings, "Advanced") { at = SettingsAt.ADVANCED }
            }
            SettingsAt.INTERFACE -> {
                var position by remember { mutableStateOf(false) }
                var arrange by remember { mutableStateOf(false) }
                SettingsPage(at.title, back) {
                    SettingRow("Tab-bar position", if (TabBarSettings.top) "Top" else "Bottom") { position = true }
                    SettingRow("Arrange tabs", "Arrange tabs, or enable/disable them") { arrange = true }
                    SettingsLine()
                    Section("Individual tab\u2019s settings")
                    SettingRow("Queues") { at = SettingsAt.QUEUES_TAB }
                    SettingRow("Now playing") { at = SettingsAt.NOW_PLAYING }
                    SettingRow("Folders") { at = SettingsAt.FOLDERS_TAB }
                    SettingRow("Albums") { at = SettingsAt.ALBUMS_TAB }
                    SettingRow("Artists") { at = SettingsAt.ARTISTS_TAB }
                    SettingRow("Genres") { at = SettingsAt.GENRES_TAB }
                    SettingRow("Playlists") { at = SettingsAt.PLAYLISTS_TAB }
                    SettingsLine()
                    Section("Options and menus")
                    SettingRow(SettingsAt.MENUS.title, "Show/hide options in various menus and lists") { at = SettingsAt.MENUS }
                }
                if (position) {
                    ChoiceBox("Tab-bar position", listOf("Top", "Bottom"), if (TabBarSettings.top) 0 else 1, {
                        TabBarSettings.useTop(it == 0)
                    }, onClose = { position = false })
                }
                if (arrange) ArrangeTabsBox { arrange = false }
            }
            SettingsAt.AUDIO -> {
                var focus by remember { mutableStateOf(false) }
                SettingsPage(at.title, back) {
                    val level = Behaviour.focusLevel
                    SettingRow("Audio focus", if (level == 0) "Level 0 (Not recommended)" else "Level $level") {
                        focus = true
                    }
                    OptionRow("Audio offload", "Saves battery while the screen is off", state.offload, Playback::setOffload)
                    SettingsLine()
                    Section("Volume")
                    OptionRow(
                        "Do not allow playback if audio volume is 0",
                        null,
                        Behaviour.noPlayAtZero,
                        Behaviour::useNoPlayAtZero,
                    )
                    OptionRow("Pause when audio is muted", null, Behaviour.pauseOnMute, Behaviour::usePauseOnMute)
                    CheckRow("Resume when audio is un-muted", Behaviour.resumeOnUnmute, Behaviour::useResumeOnUnmute)
                }
                if (focus) FocusBox { focus = false }
            }
            SettingsAt.LIBRARY -> {
                // Boxes go beside the page: inside its scrolling column they get no height.
                var short by remember { mutableStateOf(false) }
                var scan by remember { mutableStateOf(false) }
                var lyrics by remember { mutableStateOf(false) }
                var types by remember { mutableStateOf(false) }
                var devices by remember { mutableStateOf(false) }
                var pictures by remember { mutableStateOf(false) }
                var merge by remember { mutableStateOf(false) }
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val lyricsChosen = if (TagRules.embeddedFirst) 0 else 1
                SettingsPage(at.title, back) {
                    Section("Song library")
                    SettingRow("Folders to scan") { at = SettingsAt.TO_SCAN }
                    SettingRow("Excluded folders") { at = SettingsAt.EXCLUDED }
                    SettingRow("Exclude small duration files") { short = true }
                    SettingRow(SettingsAt.LIBRARY_MORE.title) { at = SettingsAt.LIBRARY_MORE }
                    SettingsLine()
                    Section("Scan")
                    SettingRow("Scan") { scan = true }
                    CheckRow("Scan automatically when app starts", TagRules.autoScan, TagRules::useAutoScan)
                    SettingsLine()
                    Section("Tags, AlbumArt, Lyrics")
                    SettingRow(MERGE_TITLE, mergeValue()) { merge = true }
                    SettingRow(PICTURES_TITLE, PICTURES_CHOICES[TagRules.folderPictures]) { pictures = true }
                    SettingRow("Preferred source of lyrics", LYRICS_CHOICES[lyricsChosen]) { lyrics = true }
                    SettingRow(SettingsAt.HIDE_EXTRA.title) { at = SettingsAt.HIDE_EXTRA }
                    SettingsLine()
                    Section("Information")
                    SettingRow("Supported file types") { types = true }
                    SettingRow("Storage Devices") { devices = true }
                }
                if (pictures) {
                    ChoiceBox(PICTURES_TITLE, PICTURES_CHOICES, TagRules.folderPictures, {
                        if (it != TagRules.folderPictures) {
                            TagRules.useFolderPictures(it)
                            scope.launch(Dispatchers.IO) { Art.forget(context) }
                        }
                    }, onClose = { pictures = false })
                }
                if (lyrics) {
                    ChoiceBox("Preferred source of lyrics", LYRICS_CHOICES, lyricsChosen, {
                        TagRules.useEmbeddedFirst(it == 0)
                    }, onClose = { lyrics = false })
                }
                if (merge) AlbumMergeBox { merge = false }
                if (types) FileTypesBox { types = false }
                if (devices) StoragesBox { devices = false }
                if (short) ShortSongsBox { short = false }
                if (scan) {
                    ScanBox(
                        onSettings = { scan = false },
                        onFolders = { at = SettingsAt.TO_SCAN },
                        onExcluded = { at = SettingsAt.EXCLUDED },
                        onClose = { scan = false },
                    )
                }
            }
            SettingsAt.HEADSET -> HeadsetSettings(at.title, back) { at = SettingsAt.AUTOPLAY }
            SettingsAt.AUTOPLAY -> AutoplaySettings(at.title, back)
            SettingsAt.ADVANCED -> {
                var box by remember { mutableStateOf<AdvancedBox?>(null) }
                val previousChosen = if (Behaviour.previousAlways) 0 else 1
                val backChosen = if (Behaviour.backThroughTabs) 0 else 1
                val shuffleChosen = if (Behaviour.shuffleBelow) 1 else 0
                val randomizeChosen = if (Behaviour.randomizeBelow) 1 else 0
                val sameNameChosen = if (Behaviour.mergeQueues) 1 else 0
                val engineChosen = SearchElsewhere.engine?.let { it.ordinal + 1 } ?: 0
                val idleChosen = IDLE_MINUTES.indexOf(Behaviour.idleCloseMinutes)
                SettingsPage(at.title, back) {
                    val context = LocalContext.current
                    CheckRow(
                        "Stop playing music and close the app when the app is swiped and removed from recent apps",
                        Behaviour.stopOnSwipe,
                        Behaviour::useStopOnSwipe,
                    )
                    CheckRow("Instead of showing title of the songs, Show their file-names everywhere", SongNames.files) {
                        SongNames.show(context, it)
                    }
                    SettingRow(BACKGROUND_TITLE, BACKGROUND_ABOUT) {
                        if (!askBackgroundPlayback(context)) box = AdvancedBox.BACKGROUND
                    }
                    SettingRow(SEEK_TITLE, SEEK_ABOUT) { box = AdvancedBox.SEEK_BUTTONS }
                    SettingRow(POSITIONS_TITLE, POSITIONS_ABOUT) { box = AdvancedBox.POSITIONS }
                    SettingRow(PERCENT_TITLE, PERCENT_ABOUT) { box = AdvancedBox.PLAY_PERCENT }
                    SettingRow(IDLE_TITLE, IDLE_ABOUT) { box = AdvancedBox.IDLE_CLOSE }
                    SettingRow(PREVIOUS_TITLE, PREVIOUS_ABOUT) { box = AdvancedBox.PREVIOUS }
                    SettingRow(BACK_TITLE, BACK_CHOICES[backChosen]) { box = AdvancedBox.BACK }
                    CheckRow(
                        "Confirm before exit when pressing back button",
                        Behaviour.confirmExit,
                        Behaviour::useConfirmExit,
                    )
                    SettingRow(SHUFFLE_TITLE, SHUFFLE_CHOICES[shuffleChosen]) { box = AdvancedBox.SHUFFLE }
                    SettingRow(RANDOMIZE_TITLE, RANDOMIZE_CHOICES[randomizeChosen]) { box = AdvancedBox.RANDOMIZE }
                    SettingRow(SAME_NAME_TITLE, SAME_NAME_CHOICES[sameNameChosen]) { box = AdvancedBox.SAME_NAME }
                    OptionRow("Start playback when app is started", null, Behaviour.playOnStart, Behaviour::usePlayOnStart)
                    OptionRow(
                        "Load album arts",
                        "If disabled, Album art will not be loaded anywhere in the app.",
                        Behaviour.loadArt,
                        Behaviour::useLoadArt,
                    )
                    OptionRow(
                        "Advanced external control",
                        "Allow other apps and devices to control: Repeat options, Shuffle mode, Favorites",
                        Behaviour.externalControl,
                        Behaviour::useExternalControl,
                    )
                    SettingRow(FORWARD_TITLE, "${Behaviour.forwardSeconds} seconds") { box = AdvancedBox.FORWARD }
                    SettingRow(REWIND_TITLE, "${Behaviour.rewindSeconds} seconds") { box = AdvancedBox.REWIND }
                    SettingsLine()
                    Section("Search using other apps")
                    SettingRow(ENGINE_TITLE, "For searching album arts and lyrics") { box = AdvancedBox.ENGINE }
                    SettingRow(ART_QUERY_TITLE, SearchElsewhere.artQuery) { box = AdvancedBox.ART_QUERY }
                    SettingRow(LYRICS_QUERY_TITLE, SearchElsewhere.lyricsQuery) { box = AdvancedBox.LYRICS_QUERY }
                    SettingsLine()
                    Section("Sort")
                    SettingRow("Advanced shuffle") { at = SettingsAt.SHUFFLE }
                    SettingRow(
                        SettingsAt.IGNORE_WORDS.title,
                        "Useful to ignore 'A', 'An', 'The' etc. from various tags while sorting.",
                    ) { at = SettingsAt.IGNORE_WORDS }
                    SettingRow("Alphanumeric sorting", tagList(SortRules.numberTags)) { box = AdvancedBox.NUMBERS }
                }
                val close = { box = null }
                when (box) {
                    null -> Unit
                    AdvancedBox.PREVIOUS -> ChoiceBox(PREVIOUS_TITLE, PREVIOUS_CHOICES, previousChosen, {
                        Behaviour.usePreviousAlways(it == 0)
                    }, onClose = close)
                    AdvancedBox.BACK -> ChoiceBox(BACK_TITLE, BACK_CHOICES, backChosen, {
                        Behaviour.useBackThroughTabs(it == 0)
                    }, onClose = close)
                    AdvancedBox.SHUFFLE -> ChoiceBox(SHUFFLE_TITLE, SHUFFLE_CHOICES, shuffleChosen, {
                        Behaviour.useShuffleBelow(it == 1)
                    }, onClose = close)
                    AdvancedBox.RANDOMIZE -> ChoiceBox(RANDOMIZE_TITLE, RANDOMIZE_CHOICES, randomizeChosen, {
                        Behaviour.useRandomizeBelow(it == 1)
                    }, onClose = close)
                    AdvancedBox.SAME_NAME -> ChoiceBox(SAME_NAME_TITLE, SAME_NAME_CHOICES, sameNameChosen, {
                        Behaviour.useMergeQueues(it == 1)
                    }, onClose = close)
                    AdvancedBox.PLAY_PERCENT -> ChoiceBox(
                        PERCENT_TITLE,
                        PERCENT_CHOICES,
                        PERCENTS.indexOf(Behaviour.playPercent),
                        { Behaviour.usePlayPercent(PERCENTS[it]) },
                        onClose = close,
                    )
                    AdvancedBox.IDLE_CLOSE -> ChoiceBox(IDLE_TITLE, IDLE_CHOICES, idleChosen, {
                        Behaviour.useIdleCloseMinutes(IDLE_MINUTES[it])
                        IdleClose.restart()
                    }, onClose = close)
                    AdvancedBox.SEEK_BUTTONS -> SeekButtonsBox(close)
                    AdvancedBox.FORWARD ->
                        SecondsBox(FORWARD_TITLE, Behaviour.forwardSeconds, Behaviour::useForwardSeconds, close)
                    AdvancedBox.REWIND ->
                        SecondsBox(REWIND_TITLE, Behaviour.rewindSeconds, Behaviour::useRewindSeconds, close)
                    AdvancedBox.ENGINE -> ChoiceBox(ENGINE_TITLE, ENGINE_CHOICES, engineChosen, {
                        SearchElsewhere.useEngine(SearchEngine.entries.getOrNull(it - 1))
                    }, onClose = close)
                    AdvancedBox.ART_QUERY -> NameBox(
                        onName = {
                            SearchElsewhere.useArtQuery(it)
                            close()
                        },
                        title = ART_QUERY_TITLE,
                        start = SearchElsewhere.artQuery,
                        hint = SearchElsewhere.DEFAULT_ART,
                        note = QUERY_NOTE,
                        onClose = close,
                    )
                    AdvancedBox.LYRICS_QUERY -> NameBox(
                        onName = {
                            SearchElsewhere.useLyricsQuery(it)
                            close()
                        },
                        title = LYRICS_QUERY_TITLE,
                        start = SearchElsewhere.lyricsQuery,
                        hint = SearchElsewhere.DEFAULT_LYRICS,
                        note = QUERY_NOTE,
                        onClose = close,
                    )
                    AdvancedBox.BACKGROUND -> BackgroundAllowedBox(close)
                    AdvancedBox.POSITIONS -> PositionsBox(close)
                    AdvancedBox.NUMBERS -> TagsBox(
                        "Alphanumeric sorting",
                        ALPHANUMERIC_ABOUT,
                        SortRules.numberTags,
                        SortRules::useNumberTags,
                        close,
                    )
                }
            }
            SettingsAt.NOW_PLAYING -> SettingsPage(at.title, back) {
                for (option in NowPlayingLook.behaviour) OptionRow(option.title, null, option.on, option::use)
                BlurRow()
                for (option in NowPlayingLook.screen) OptionRow(option.title, null, option.on, option::use)
                SettingsLine()
                Section("Show/hide/customize")
                for (option in NowPlayingLook.options) OptionRow(option.title, null, option.on, option::use)
            }
            SettingsAt.QUEUES_TAB -> QueueTabSettings(back)
            SettingsAt.FOLDERS_TAB -> FolderSettings(back)
            SettingsAt.ALBUMS_TAB -> AlbumSettings(back)
            SettingsAt.ARTISTS_TAB -> ArtistSettings(back)
            SettingsAt.GENRES_TAB -> GenreSettings(back)
            SettingsAt.PLAYLISTS_TAB -> PlaylistSettings(back)
            SettingsAt.TO_SCAN -> FolderPicker(onClose = back)
            SettingsAt.EXCLUDED -> FolderPicker(excluded = true, onClose = back)
            SettingsAt.SHUFFLE -> ShuffleSettings(back)
            SettingsAt.HIDE_EXTRA -> HideExtraSettings(at.title, back)
            SettingsAt.LIBRARY_MORE -> LibraryMoreSettings(at.title, back)
            SettingsAt.MENUS -> MenuChoicesSettings(at.title, back)
            SettingsAt.IGNORE_WORDS -> IgnoreWordsSettings(at.title, back)
        }
    }
}

/** A row of the first page: icon and name. */
@Composable
private fun MenuRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(shot(141f)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(icon, null, Modifier.padding(start = shot(40f)).size(shot(66f)), colorFilter = ColorFilter.tint(Grey))
        Label(title, Modifier.padding(start = shot(86f)), size = shotText(42f))
    }
}

@Composable
internal fun Section(name: String) {
    Label(
        name,
        Modifier.padding(start = shot(192f), top = shot(40f), bottom = shot(20f)),
        size = shotText(34f),
        color = Green,
        bold = true,
    )
}

@Composable
internal fun SettingsLine() {
    Box(Modifier.fillMaxWidth().padding(top = shot(24f)).height(shot(2f)).background(Color(0xFF2A2A2A)))
}

/** A setting that is on or off: name, what it does, switch. */
@Composable
internal fun OptionRow(title: String, about: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(start = shot(192f), end = shot(54f), top = shot(30f), bottom = shot(30f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TitleAndAbout(title, about, Modifier.weight(1f).padding(end = shot(60f)))
        Switch(on)
    }
}

/** A setting that is on or off, with a box to tick. */
@Composable
internal fun CheckRow(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Checkbox, onValueChange = onChange)
            .padding(start = shot(192f), end = shot(70f), top = shot(40f), bottom = shot(40f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, Modifier.weight(1f).padding(end = shot(60f)), size = shotText(37f), color = Grey, lines = 5)
        CheckMark(on)
    }
}

@Composable
private fun TitleAndAbout(title: String, about: String?, modifier: Modifier) {
    Column(modifier) {
        Label(title, size = shotText(42f), lines = 3)
        if (about != null) Label(about, size = shotText(34f), color = Grey, lines = 4)
    }
}
