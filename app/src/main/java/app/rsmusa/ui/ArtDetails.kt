package app.rsmusa.ui

import android.content.Context
import android.text.format.Formatter
import app.rsmusa.data.ArtInfo

/** "JPEG · 1200 × 1200 · 245 kB". */
fun artFacts(context: Context, art: ArtInfo): String =
    "${art.type} \u00b7 ${art.width} \u00d7 ${art.height} \u00b7 ${Formatter.formatFileSize(context, art.bytes.toLong())}"

/** Where the picture comes from. */
fun artSource(art: ArtInfo): String = art.file?.let { "Folder image: $it" } ?: "Embedded in the file"
