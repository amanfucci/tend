package com.jksalcedo.tend.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.jksalcedo.tend.data.local.AppDatabase
import com.jksalcedo.tend.domain.repository.BackupRepository
import com.jksalcedo.tend.widget.TendWidgetProvider
import java.io.Reader
import java.io.Writer

internal class RoomBackupRepository(
    private val database: AppDatabase,
    private val context: Context
) : BackupRepository {
    private val peopleDao = database.checkInDao()
    private val historyDao = database.checkInHistoryDao()

    override suspend fun exportBackup(writer: Writer) {
        val snapshot = database.withTransaction {
            BackupSnapshot(peopleDao.getAllPeopleList(), historyDao.getAllHistory())
        }
        BackupJson.write(snapshot, writer)
    }

    override suspend fun importBackup(reader: Reader) {
        val snapshot = BackupJson.read(reader)
        if (snapshot.people.isEmpty()) return

        database.withTransaction {
            peopleDao.deleteAllPeople()
            // Older backups may contain people without IDs. Insert explicit IDs first.
            peopleDao.insertAll(snapshot.people.sortedBy { it.id == 0L })
            // Insert the original rows. Logging them again would merge days and change reminders.
            historyDao.insertAll(snapshot.interactionHistory)
        }
        TendWidgetProvider.triggerUpdate(context)
    }
}
