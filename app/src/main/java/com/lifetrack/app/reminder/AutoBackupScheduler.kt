package com.lifetrack.app.reminder

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lifetrack.app.widget.backgroundRepository
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local-only automatic SAF folder snapshot store.
 * Persists only the user-selected local tree URI and operational timestamps in device-local
 * SharedPreferences — zero cloud, zero INTERNET permission, excluded from JSON backups.
 */
object AutoBackupStore {
    private const val PREFS = "lifetrack_auto_backup_prefs"
    private const val KEY_TREE_URI = "tree_uri"
    private const val KEY_LAST_SNAPSHOT_AT = "last_snapshot_at"
    private const val KEY_LAST_ERROR = "last_error"
    const val MAX_KEEP = 7

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun folderUri(context: Context): Uri? =
        prefs(context).getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() }?.let(Uri::parse)

    fun lastSnapshotAt(context: Context): Long? =
        prefs(context).getLong(KEY_LAST_SNAPSHOT_AT, 0L).takeIf { it > 0L }

    fun lastError(context: Context): String? = prefs(context).getString(KEY_LAST_ERROR, null)

    fun saveFolder(context: Context, treeUri: Uri) {
        prefs(context).edit()
            .putString(KEY_TREE_URI, treeUri.toString())
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun clearFolder(context: Context) {
        prefs(context).edit()
            .remove(KEY_TREE_URI)
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun recordSuccess(context: Context, timestamp: Long) {
        prefs(context).edit()
            .putLong(KEY_LAST_SNAPSHOT_AT, timestamp)
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun recordError(context: Context, message: String) {
        prefs(context).edit().putString(KEY_LAST_ERROR, message).apply()
    }
}

/** Pure helper: determines which timestamped auto-backup files to prune to retain [maxKeep]. */
internal fun selectAutoBackupsToPrune(namesAndIds: List<Pair<String, String>>, maxKeep: Int = AutoBackupStore.MAX_KEEP): List<String> {
    val autoFiles = namesAndIds
        .filter { (name, _) -> name.startsWith("lifetrack-auto-") && name.endsWith(".json") }
        .sortedByDescending { it.first }
    return if (autoFiles.size <= maxKeep) emptyList()
    else autoFiles.drop(maxKeep).map { it.second }
}

/**
 * Daily offline WorkManager snapshot worker writing a JSON backup to the user's chosen SAF folder
 * and pruning older `lifetrack-auto-*.json` copies beyond [AutoBackupStore.MAX_KEEP].
 */
class AutoBackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        val treeUri = AutoBackupStore.folderUri(applicationContext) ?: return Result.success()
        val ok = runSnapshotNow(applicationContext, treeUri)
        if (ok) Result.success() else Result.retry()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        AutoBackupStore.recordError(applicationContext, error.message ?: "Auto-backup could not run.")
        Result.retry()
    }

    companion object {
        suspend fun runSnapshotNow(context: Context, treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val fileName = "lifetrack-auto-${LocalDate.now()}-${System.currentTimeMillis()}.json"
            val createdUri = DocumentsContract.createDocument(resolver, parentDocUri, "application/json", fileName)
                ?: run {
                    AutoBackupStore.recordError(context, "Could not create backup file in the selected folder.")
                    return@withContext false
                }
            try {
                backgroundRepository(context).exportTo(createdUri, password = null)
                AutoBackupStore.recordSuccess(context, System.currentTimeMillis())
                pruneOldSnapshots(context, treeUri, treeDocId)
                true
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
                AutoBackupStore.recordError(context, error.message ?: "Could not write backup snapshot.")
                false
            }
        }

        private fun pruneOldSnapshots(context: Context, treeUri: Uri, treeDocId: String) {
            runCatching {
                val resolver = context.contentResolver
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID
                )
                val found = mutableListOf<Pair<String, String>>()
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    while (cursor.moveToNext()) {
                        found += cursor.getString(nameIdx) to cursor.getString(idIdx)
                    }
                }
                selectAutoBackupsToPrune(found).forEach { docId ->
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    runCatching { DocumentsContract.deleteDocument(resolver, docUri) }
                }
            }
        }
    }
}

object AutoBackupScheduler {
    private const val WORK_NAME = "lifetrack-auto-local-backup"

    fun sync(context: Context) {
        val manager = WorkManager.getInstance(context)
        val uri = AutoBackupStore.folderUri(context)
        if (uri == null) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
