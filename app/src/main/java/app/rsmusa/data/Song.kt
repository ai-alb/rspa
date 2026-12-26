package app.rsmusa.data

import android.content.ContentUris
import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import android.net.Uri
import android.provider.MediaStore

data class Song(
    val id: Long,
    val path: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val modified: Long,
    val size: Long,
    /** True once the tags are filled in. Old saved rows can still be false; a scan replaces them. */
    val tagged: Boolean,
    val albumArtist: String = "",
    val composer: String = "",
    val genre: String = "",
    /** The disc number times 1000, plus the track number. */
    val track: Int = 0,
    val year: Int = 0,
    /** When the phone first listed the file, in seconds. */
    val added: Long = 0,
    /** The file's own text, kept while the three above are shown with extra things hidden. */
    val fileTitle: String? = null,
    val fileArtist: String? = null,
    val fileAlbum: String? = null,
) {
    val uri: Uri
        get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

/** The phone language's order for names, with numbers compared by value: "2" before "10". */
fun nameOrder(): Collator = Collator.getInstance().also { (it as? RuleBasedCollator)?.numericCollation = true }
