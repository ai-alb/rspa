package app.rsmusa.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import app.rsmusa.data.Song
import java.io.File

/**
 * Material Files cannot list a folder from the address Android's own Files takes. It reads this
 * extra first: the folder as a "file:" address.
 */
private const val MATERIAL_FILES_PATH = "me.zhanghai.android.files.extra.PATH_URI"

/**
 * Shows [folder] in the phone's file manager. No public request can mark one file there, so for a
 * song its folder opens and the file is named in a message.
 */
fun openInFileManager(context: Context, folder: String) {
    val phone = Environment.getExternalStorageDirectory().path
    val document = if (folder == phone || folder.startsWith("$phone/")) {
        "primary:" + folder.removePrefix(phone).removePrefix("/")
    } else {
        // "/storage/1234-5678/Music" is "1234-5678:Music".
        val below = folder.removePrefix("/storage/")
        below.substringBefore('/') + ":" + below.substringAfter('/', "")
    }
    val uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", document)
    // No permission flag: we hold none on this address, and asking to pass one on is refused.
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
        .putExtra(MATERIAL_FILES_PATH, Uri.fromFile(File(folder)).toString())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No file manager can open this folder", Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, "The file manager refused to open this folder", Toast.LENGTH_LONG).show()
    }
}

/** The folder of [song] in the file manager, with the name of the file to look for. */
fun openInFileManager(context: Context, song: Song) {
    Toast.makeText(context, song.path.substringAfterLast('/'), Toast.LENGTH_LONG).show()
    openInFileManager(context, song.path.substringBeforeLast('/'))
}
