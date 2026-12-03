package com.jksalcedo.tend.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import com.jksalcedo.tend.domain.usecase.ExportDataUseCase
import com.jksalcedo.tend.worker.DailyBackupWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class DailyBackupSettings(
    val enabled: Boolean,
    val folder: Uri?,
    val folderName: String?,
    val keepCount: Int,
    val lastRunFailed: Boolean
)

class DailyBackupManager(
    private val context: Context,
    private val dataStore: DataStore<Preferences>,
    private val exportData: ExportDataUseCase
) {
    private val resolver = context.contentResolver

    // Serialize folder changes and backup rotation. A worker reads settings only after it gets the lock.
    private val mutex = Mutex()
    val settings = dataStore.data.map { it.backupSettings() }

    suspend fun saveSettings(enabled: Boolean, folder: Uri?, keepCount: Int) = withContext(Dispatchers.IO + NonCancellable) {
        require(keepCount > 0)
        require(!enabled || folder != null)
        mutex.withLock {
            val previous = dataStore.data.first().backupSettings()
            val needsFolderAccess = folder != null && (enabled || folder != previous.folder)
            val needsNewGrant = needsFolderAccess && folder != null && resolver.persistedUriPermissions.none {
                it.uri == folder && it.isReadPermission && it.isWritePermission
            }

            if (folder != null && needsNewGrant) {
                resolver.takePersistableUriPermission(folder, URI_ACCESS_FLAGS)
            }

            try {
                val folderName = if (folder != null && needsFolderAccess) {
                    writableFolderName(folder)
                } else {
                    previous.folderName
                }

                val workManager = WorkManager.getInstance(context)
                if (enabled) {
                    // Enqueue before saving. The worker waits for the settings write under the mutex.
                    val request = PeriodicWorkRequestBuilder<DailyBackupWorker>(1, TimeUnit.DAYS).build()
                    workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request).await()
                }

                dataStore.edit { preferences ->
                    preferences[ENABLED] = enabled
                    preferences[KEEP_COUNT] = keepCount
                    if (folder != null && folderName != null) {
                        preferences[FOLDER_URI] = folder.toString()
                        preferences[FOLDER_NAME] = folderName
                    }
                    if (folder != previous.folder || !enabled) {
                        preferences.remove(LAST_RUN_FAILED)
                    }
                    if (preferences[BACKUP_ID] == null) {
                        preferences[BACKUP_ID] = UUID.randomUUID().toString()
                    }
                }

                if (!enabled) workManager.cancelUniqueWork(WORK_NAME)
            } catch (e: Exception) {
                if (folder != null && folder != previous.folder && needsNewGrant) releaseFolder(folder)
                throw e
            }

            if (previous.folder != null && previous.folder != folder) {
                releaseFolder(previous.folder)
            }
        }
    }

    suspend fun runDailyBackup() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val preferences = dataStore.data.first()
            val settings = preferences.backupSettings()
            if (!settings.enabled) return@withLock

            try {
                writeAndRotate(
                    settings.folder ?: throw IOException("Backup folder is missing"),
                    preferences[BACKUP_ID] ?: throw IOException("Backup ID is missing"),
                    settings.keepCount
                )
            } catch (e: Exception) {
                coroutineContext.ensureActive()
                dataStore.edit { it[LAST_RUN_FAILED] = true }
                throw e
            }
            dataStore.edit { it.remove(LAST_RUN_FAILED) }
        }
    }

    private suspend fun writeAndRotate(folder: Uri, backupId: String, keepCount: Int) {
        val pendingName = "tend_auto_backup_${backupId}_pending.json"
        val todayName = "tend_auto_backup_${LocalDate.now()}_${backupId}.json"
        var files = listFiles(folder)

        // A previous process may have stopped while writing the staging file.
        files.filter { it.name == pendingName }.forEach { deleteFile(it.uri) }
        if (files.none { it.name == todayName }) {
            val pending = DocumentsContract.createDocument(
                resolver, folderDocument(folder), "application/json", pendingName
            ) ?: throw IOException("Could not create the backup document")
            var published = false
            try {
                val output = resolver.openOutputStream(pending, "wt")
                    ?: throw IOException("Could not open the backup document")
                exportData(output)
                coroutineContext.ensureActive()
                DocumentsContract.renameDocument(resolver, pending, todayName)
                    ?: throw IOException("Could not publish the backup")
                published = true
            } finally {
                if (!published) {
                    runCatching { deleteFile(pending) }
                        .onFailure { Log.w(TAG, "Could not remove the unfinished backup", it) }
                }
            }
            files = listFiles(folder)
            if (files.none { it.name == todayName }) {
                throw IOException("Could not find the completed backup")
            }
        }

        val backupName = Regex("""tend_auto_backup_(\d{4}-\d{2}-\d{2})_${Regex.escape(backupId)}\.json""")
        val backups = files.mapNotNull { file ->
            backupName.matchEntire(file.name)?.let { match -> match.groupValues[1] to file.uri }
        }
        backups.sortedBy { it.first }.take((backups.size - keepCount).coerceAtLeast(0)).forEach { (_, uri) ->
            coroutineContext.ensureActive()
            deleteFile(uri)
        }
    }

    private fun listFiles(folder: Uri): List<BackupDocument> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        return resolver.query(children, columns, null, null, null)?.use { cursor ->
            if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) {
                throw IOException("Backup folder is still loading")
            }
            buildList {
                while (cursor.moveToNext()) {
                    if (cursor.getString(2) != Document.MIME_TYPE_DIR) {
                        add(BackupDocument(cursor.getString(1), DocumentsContract.buildDocumentUriUsingTree(folder, cursor.getString(0))))
                    }
                }
            }
        } ?: throw IOException("Could not list the backup folder")
    }

    private fun writableFolderName(folder: Uri): String {
        val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_FLAGS)
        return resolver.query(folderDocument(folder), columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst() || cursor.getInt(1) and Document.FLAG_DIR_SUPPORTS_CREATE == 0) {
                throw IOException("Backup folder does not support creating files")
            }
            cursor.getString(0)
        } ?: throw IOException("Could not open the backup folder")
    }

    private fun folderDocument(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))

    private fun deleteFile(uri: Uri) {
        if (!DocumentsContract.deleteDocument(resolver, uri)) {
            throw IOException("Could not delete an automatic backup")
        }
    }

    private fun releaseFolder(folder: Uri) {
        runCatching { resolver.releasePersistableUriPermission(folder, URI_ACCESS_FLAGS) }
            .onFailure { Log.w(TAG, "Could not release the previous backup folder", it) }
    }

    private fun Preferences.backupSettings() = DailyBackupSettings(
        enabled = this[ENABLED] ?: false,
        folder = this[FOLDER_URI]?.let(Uri::parse),
        folderName = this[FOLDER_NAME],
        keepCount = this[KEEP_COUNT]?.takeIf { it > 0 } ?: DEFAULT_KEEP_COUNT,
        lastRunFailed = this[LAST_RUN_FAILED] ?: false
    )

    private data class BackupDocument(val name: String, val uri: Uri)

    private companion object {
        const val TAG = "DailyBackupManager"
        const val WORK_NAME = "tend_daily_backup"
        const val DEFAULT_KEEP_COUNT = 7
        const val URI_ACCESS_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val ENABLED = booleanPreferencesKey("daily_backup_enabled")
        val FOLDER_URI = stringPreferencesKey("daily_backup_folder")
        val FOLDER_NAME = stringPreferencesKey("daily_backup_folder_name")
        val KEEP_COUNT = intPreferencesKey("daily_backup_keep_count")
        val BACKUP_ID = stringPreferencesKey("daily_backup_id")
        val LAST_RUN_FAILED = booleanPreferencesKey("daily_backup_last_run_failed")
    }
}
