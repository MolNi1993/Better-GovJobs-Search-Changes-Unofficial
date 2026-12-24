package lu.govjobs.monitor.data.export

import android.content.Context
import lu.govjobs.monitor.R
import lu.govjobs.monitor.i18n.AppLanguage
import lu.govjobs.monitor.i18n.TextSource
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lu.govjobs.monitor.data.repo.SettingsRepository
import java.io.File

sealed interface ExportResult {
    data class Success(val uri: Uri, val displayName: String, val location: String) : ExportResult
    data class Failure(val message: String) : ExportResult
}

/**
 * Writes exports either into the folder the user picked through the Storage Access Framework
 * (permission persisted) or, as a fallback, into the app's own files directory.
 */
class ExportManager(
    private val context: Context,
    private val settings: SettingsRepository,
    private val texts: TextSource
) {

    suspend fun writeText(fileName: String, content: String): ExportResult =
        write(fileName, "text/plain", content.toByteArray(Charsets.UTF_8))

    /** Copies an existing file (e.g. a debug log) into the output folder or the app folder. */
    suspend fun writeFile(fileName: String, mime: String, source: File): ExportResult =
        write(fileName, mime, withContext(Dispatchers.IO) { source.readBytes() })

    /** Share link for a file inside the app's own files (exports, debug logs). */
    fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    suspend fun writePdf(fileName: String, bytes: ByteArray): ExportResult =
        write(fileName, "application/pdf", bytes)

    private suspend fun write(fileName: String, mime: String, bytes: ByteArray): ExportResult =
        withContext(Dispatchers.IO) {
            val treeUri = settings.current.outputTreeUri
            if (treeUri != null) {
                val result = runCatching { writeToTree(Uri.parse(treeUri), fileName, mime, bytes) }
                result.getOrNull()?.let { return@withContext it }
            }
            runCatching { writeToAppFolder(fileName, bytes) }
                .getOrElse { ExportResult.Failure(texts.get(R.string.exp_write_failed, it.message ?: "")) }
        }

    private fun writeToTree(treeUri: Uri, fileName: String, mime: String, bytes: ByteArray): ExportResult {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: return ExportResult.Failure(texts.get(R.string.exp_folder_gone))
        if (!tree.canWrite()) {
            return ExportResult.Failure(texts.get(R.string.exp_no_write))
        }
        tree.findFile(fileName)?.delete()
        val file = tree.createFile(mime, fileName)
            ?: return ExportResult.Failure(texts.get(R.string.exp_create_failed))
        context.contentResolver.openOutputStream(file.uri)?.use { it.write(bytes) }
            ?: return ExportResult.Failure(texts.get(R.string.exp_open_failed))
        return ExportResult.Success(file.uri, fileName, tree.name ?: texts.get(R.string.exp_chosen_folder))
    }

    private fun writeToAppFolder(fileName: String, bytes: ByteArray): ExportResult {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return ExportResult.Success(uri, fileName, texts.get(R.string.exp_app_folder))
    }

    fun shareIntent(uri: Uri, mime: String, subject: String): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    fun openIntent(uri: Uri, mime: String): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    companion object {
        /** e.g. GovJobs_Neu_2026-09-30_0730.txt (German) or GovJobs_New_2026-09-30_0730.txt */
        fun fileName(kind: String, timestamp: Long, extension: String): String =
            "GovJobs_${kind}_${Dates.fileStamp(timestamp)}.$extension"

        private val KIND_DE = mapOf(
            "NEW" to "Neu", "CHANGED" to "Geaendert", "REAPPEARED" to "WiederErschienen",
            "REMOVED" to "Verschwunden", "ALL" to "Alle",
            "FAVORITES" to "Favoriten", "LOG" to "Protokoll"
        )
        private val KIND_EN = mapOf(
            "NEW" to "New", "CHANGED" to "Changed", "REAPPEARED" to "Reappeared",
            "REMOVED" to "Removed", "ALL" to "All",
            "FAVORITES" to "Favorites", "LOG" to "Log"
        )

        /** ASCII part of an export file name: German in German, English in all other languages. */
        fun fileKind(key: String, language: AppLanguage): String =
            (if (language == AppLanguage.DE) KIND_DE else KIND_EN)[key] ?: key
    }
}
