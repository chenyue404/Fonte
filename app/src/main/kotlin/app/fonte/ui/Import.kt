package app.fonte.ui

import android.content.Context
import android.net.Uri
import app.fonte.FonteApp
import app.fonte.Library
import app.fonte.R
import app.fonte.Text
import app.fonte.UserError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The file types that the import picker shows: an Obtainium export can have any of them. */
internal val IMPORT_TYPES = arrayOf("application/json", "text/*", "application/octet-stream")

/**
 * Reads an Obtainium or Fonte export (at most [MAX_IMPORT] bytes), adds its apps and starts a check of the apps that
 * have no check yet. Returns the snackbar text. The home and settings screens share it.
 */
internal suspend fun importFile(context: Context, uri: Uri, app: FonteApp): String = try {
    val text = withContext(Dispatchers.IO) {
        // One byte more shows a file that is too large: a cut file would read as "not an export".
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_IMPORT + 1) } ?: ByteArray(0)
        if (bytes.size > MAX_IMPORT) throw UserError(R.string.err_import_too_large)
        bytes.decodeToString()
    }
    val r = app.library.import(text)
    // Reads the releases of the new entries, after a check that runs; on in the app scope when the screen goes. No
    // other app: a file with no new app sends no request (review T-M13).
    if (r.added > 0) app.scope.launch { app.library.checkAll(skip = { it.checkedAt != 0L }, wait = true) }
    buildString {
        append(Text.plural(R.plurals.import_done, r.added))
        if (r.known > 0) append(" · ").append(Text.get(R.string.import_known, r.known))
        if (r.skipped.isNotEmpty()) append(" · ").append(Text.get(R.string.import_skipped, r.skipped.size))
        if (r.manual > 0) append(" · ").append(Text.get(R.string.import_manual, r.manual))
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Library.userText(e, R.string.err_import_failed)
}

private const val MAX_IMPORT = 2 shl 20
