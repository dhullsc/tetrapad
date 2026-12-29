package io.github.tetrapad.web

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import io.github.tetrapad.R
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/** Android's file dialogs for the page: replay and settings imports, and saving what it offers as a download. Create with the activity. */
class FileTransfers(private val activity: ComponentActivity) {
    private val mimeTypes get() = MimeTypeMap.getSingleton()

    /** WebView needs exactly one answer per request, a cancelled one included. */
    private var pendingPick: ValueCallback<Array<Uri>>? = null
    private val pickOne = activity.registerForActivityResult(OpenDocument()) { answerPick(listOfNotNull(it)) }
    private val pickMany = activity.registerForActivityResult(OpenMultipleDocuments()) { answerPick(it) }
    private val saveAs = activity.registerForActivityResult(StartActivityForResult()) { result ->
        finishSave(result.data?.data.takeIf { result.resultCode == Activity.RESULT_OK })
    }

    /** The download waits here while the user picks a place for it, so it survives this process being killed meanwhile. */
    private val stash by lazy { File(activity.cacheDir, "download") }

    fun pick(params: FileChooserParams, callback: ValueCallback<Array<Uri>>): Boolean {
        val picker = when (params.mode) {
            FileChooserParams.MODE_OPEN -> pickOne
            FileChooserParams.MODE_OPEN_MULTIPLE -> pickMany
            else -> return false
        }
        answerPick(emptyList())
        try {
            picker.launch(FileNames.pickerTypes(params.acceptTypes.orEmpty().toList(), mimeTypes::getMimeTypeFromExtension))
        } catch (_: ActivityNotFoundException) {
            activity.toast(R.string.no_file_picker)
            return false
        }
        pendingPick = callback
        return true
    }

    private fun answerPick(uris: List<Uri>) {
        pendingPick?.onReceiveValue(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
        pendingPick = null
    }

    fun save(file: PageMessage.File) {
        val extension = mimeTypes.getExtensionFromMimeType(file.mime.substringBefore(';').trim().lowercase())
        val name = FileNames.sanitize(file.name, fallback = "tetrio" + extension?.let { ".$it" }.orEmpty())
        // Android adds an extension of its own if the type doesn't belong to the one in the name.
        val type = mimeTypes.getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
        val dialog = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, name)
        try {
            stash.writeBytes(file.bytes)
            saveAs.launch(dialog)
        } catch (_: IOException) {
            activity.toast(R.string.file_not_saved)
        } catch (_: ActivityNotFoundException) {
            activity.toast(R.string.no_file_picker)
        }
    }

    private fun finishSave(target: Uri?) {
        thread {
            val result = if (target == null) null else try {
                // "t" for truncate: replacing a longer file would otherwise leave the old one's end in place.
                activity.contentResolver.openOutputStream(target, "wt")!!.use { out -> stash.inputStream().use { it.copyTo(out) } }
                R.string.file_saved
            } catch (_: Exception) { // whatever the storage provider behind the dialog throws
                R.string.file_not_saved
            }
            stash.delete()
            if (result != null) activity.runOnUiThread { activity.toast(result) }
        }
    }
}
