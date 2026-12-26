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

/** Amaze File Manager, which unlike the others can mark one file of the folder it opens. */
private const val AMAZE = "com.amaze.filemanager"
private const val AMAZE_FILE_NAME = "com.amaze.fileutilities.AFM_LOCATE_FILE_NAME"

/** Amaze takes these out of a folder path it is given, so it cannot be sent to such a folder. */
private val AMAZE_CUTS = listOf(";", "|", "&&", "...")

/**
 * Shows [folder] in the phone's file manager. No public request can mark one file there.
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

/**
 * The folder of [song] in a file manager: in Amaze with the file marked, when it is installed;
 * else in the usual one, with the name of the file to look for.
 */
fun openInFileManager(context: Context, song: Song) {
    val folder = song.path.substringBeforeLast('/')
    val name = song.path.substringAfterLast('/')
    if (openInAmaze(context, folder, name)) return
    Toast.makeText(context, name, Toast.LENGTH_LONG).show()
    openInFileManager(context, folder)
}

/** False when Amaze did not take the request. */
private fun openInAmaze(context: Context, folder: String, name: String): Boolean {
    if (AMAZE_CUTS.any { it in folder }) return false
    // Amaze reads the path after "storage_root" and never opens the address itself.
    val uri = Uri.Builder().scheme("content").authority(context.packageName).path("/storage_root$folder").build()
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "resource/folder")
        .setPackage(AMAZE)
        .putExtra(AMAZE_FILE_NAME, name)
        // Amaze ignores the request when it is already open, so it is started afresh.
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
