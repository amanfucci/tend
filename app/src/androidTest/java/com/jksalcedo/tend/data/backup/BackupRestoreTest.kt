package com.jksalcedo.tend.data.backup

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jksalcedo.tend.data.local.AppDatabase
import com.jksalcedo.tend.data.local.entity.CheckInHistoryEntity
import com.jksalcedo.tend.data.local.entity.PersonEntity
import com.jksalcedo.tend.domain.usecase.ExportDataUseCase
import com.jksalcedo.tend.domain.usecase.ImportDataUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.StringWriter

@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun fullExportAndImportPreserveHistoryIncludingArchivedConnections() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val destination = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val archivedConnection = person(id = 15, archived = true)
            val history = listOf(
                CheckInHistoryEntity(91, archivedConnection.id, 100, "CALL", null),
                CheckInHistoryEntity(92, archivedConnection.id, 100, "MEETUP,MESSAGE", "Duplicate-day note")
            )
            source.checkInDao().insertPerson(archivedConnection)
            source.checkInHistoryDao().insertAll(history)
            destination.checkInDao().insertPerson(person(id = 12))
            destination.checkInHistoryDao().insertCheckIn(CheckInHistoryEntity(67, 12, 10))
            val output = ByteArrayOutputStream()

            ExportDataUseCase(RoomBackupRepository(source, context))(output)
            val importBackup = ImportDataUseCase(RoomBackupRepository(destination, context))
            repeat(2) { importBackup(output.toByteArray().inputStream()) }

            assertEquals(listOf(archivedConnection), destination.checkInDao().getAllPeopleList())
            assertEquals(history, destination.checkInHistoryDao().getAllHistory())
        } finally {
            source.close()
            destination.close()
        }
    }

    @Test
    fun failedHistoryInsertRollsBackConnectionAndHistoryReplacement() = runBlocking {
        val destination = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val existing = person(id = 12)
            val existingHistory = CheckInHistoryEntity(67, existing.id, 10, "MESSAGE", "Keep this")
            destination.checkInDao().insertPerson(existing)
            destination.checkInHistoryDao().insertCheckIn(existingHistory)
            destination.openHelper.writableDatabase.execSQL(
                """CREATE TRIGGER reject_test_history BEFORE INSERT ON check_in_history
                   BEGIN SELECT RAISE(ABORT, 'Test insertion failure'); END"""
            )
            val replacement = person(id = 13)
            val json = StringWriter().apply {
                BackupJson.write(BackupSnapshot(
                    listOf(replacement), listOf(CheckInHistoryEntity(68, replacement.id, 11))
                ), this)
            }

            val repository = RoomBackupRepository(destination, context)
            assertTrue(runCatching { repository.importBackup(json.toString().reader()) }.isFailure)
            assertEquals(listOf(existing), destination.checkInDao().getAllPeopleList())
            assertEquals(listOf(existingHistory), destination.checkInHistoryDao().getAllHistory())
        } finally {
            destination.close()
        }
    }

    private fun person(id: Long, archived: Boolean = false) = PersonEntity(
        id = id,
        name = "Connection $id",
        photoUri = null,
        frequencyDays = 7,
        lastContactedAt = 100,
        nextReminderAt = 200,
        isArchived = archived
    )
}
