package app.rsmusa.data

import android.graphics.BitmapFactory

/**
 * What a cover picture is: its type, pixels and bytes. [file] is the name of the picture file lying
 * beside the song, null for a picture that is inside the song.
 */
class ArtInfo(val type: String, val width: Int, val height: Int, val bytes: Int, val file: String?) {
    companion object {
        /** Reads the picture's header only. Null if [picture] is not one Android knows. */
        fun of(picture: ByteArray, file: String? = null): ArtInfo? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(picture, 0, picture.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val type = bounds.outMimeType?.substringAfter('/')?.uppercase() ?: "Unknown type"
            return ArtInfo(type, bounds.outWidth, bounds.outHeight, picture.size, file)
        }
    }
}
