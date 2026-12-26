package app.rsmusa.ui

import androidx.compose.runtime.Composable
import app.rsmusa.data.TagRules

/** The `Advanced` page of the library settings. */
@Composable
fun LibraryMoreSettings(title: String, onClose: () -> Unit) {
    SettingsPage(title, onClose) {
        Check(TagRules.artistFills, "If AlbumArtist tag is not present, then use Artist tag", lines = 3) {
            TagRules.useArtistFills(!TagRules.artistFills)
        }
    }
}
