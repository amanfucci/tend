package com.jksalcedo.tend.data.backup

import com.jksalcedo.tend.data.local.entity.CheckInHistoryEntity
import com.jksalcedo.tend.data.local.entity.PersonEntity
import com.jksalcedo.tend.domain.model.EventType
import com.jksalcedo.tend.domain.model.Note
import com.jksalcedo.tend.domain.model.PersonEvent
import com.jksalcedo.tend.domain.model.SocialLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class BackupJsonTest {
    @Test
    fun `versioned JSON round trips connections and every recorded interaction`() {
        val timestamp = 1_795_975_200_000L
        val archived = PersonEntity(
            id = 42, name = "闵", photoUri = "content://photos/7",
            phoneNumber = "+123", email = "test@example.com",
            events = listOf(PersonEvent("e1", "Birthday", timestamp, EventType.BIRTHDAY, 3)),
            notes = listOf(Note("n1", "Connection note", timestamp)),
            socialLinks = listOf(SocialLink("Other", "test")),
            frequencyDays = 30, lastContactedAt = timestamp, nextReminderAt = timestamp + 86_400_000,
            isArchived = true, nativeLookupKey = "lookup", nativeContactId = 2,
            isDeviceLinkBroken = true, localPhotoPath = "/test/photo", tags = listOf("Friend"),
            reminderWindowDays = 4
        )
        val active = archived.copy(id = 43, name = "Active", isArchived = false)
        val snapshot = BackupSnapshot(
            listOf(archived, active),
            listOf(
                CheckInHistoryEntity(1, archived.id, timestamp, "CALL,MESSAGE", "First\nSecond"),
                CheckInHistoryEntity(2, archived.id, timestamp, "OTHER", ""),
                CheckInHistoryEntity(3, active.id, timestamp, "UNRECOGNIZED", null),
                CheckInHistoryEntity(4, active.id, timestamp + 1, null, null)
            )
        )
        val writer = StringWriter()
        BackupJson.write(snapshot, writer)
        val json = writer.toString()

        assertTrue(json.contains("\"version\":1"))
        assertTrue(json.contains("\"interactionHistory\""))
        assertEquals(snapshot, BackupJson.read(json.reader()))
    }

    @Test
    fun `legacy array supplies connections without interaction history`() {
        val json = """[{"id":1,"name":"Old backup","frequencyDays":7,"lastContactedAt":0,"nextReminderAt":100}]"""
        val snapshot = BackupJson.read(json.reader())

        assertEquals(listOf(PersonEntity(1, "Old backup", null, frequencyDays = 7,
            lastContactedAt = 0, nextReminderAt = 100)), snapshot.people)
        assertTrue(snapshot.interactionHistory.isEmpty())
    }

    @Test
    fun `invalid versions malformed fields and orphaned interactions are rejected`() {
        val invalidBackups = listOf(
            """{"version":2,"people":[],"interactionHistory":[]}""",
            """{"version":1,"people":[]}""",
            """{"version":1,"people":[],"interactionHistory":[{"id":1,"personId":12,"timestamp":0}]}""",
            """[{"name":"Broken","frequencyDays":1.5,"lastContactedAt":0,"nextReminderAt":0}]""",
            """[{"name":"Broken","frequencyDays":7,"lastContactedAt":0,"nextReminderAt":0,"notes":[null]}]""",
            """[{"id":1,"name":"Broken","frequencyDays":7,"lastContactedAt":0,"nextReminderAt":0},
               {"id":1,"name":"Duplicate","frequencyDays":7,"lastContactedAt":0,"nextReminderAt":0}]""",
            """{"version":1,"people":[],"interactionHistory":["""
        )

        for (json in invalidBackups) {
            assertThrows(IllegalArgumentException::class.java) { BackupJson.read(json.reader()) }
        }
    }
}
