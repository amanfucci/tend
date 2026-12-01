package com.jksalcedo.tend.data.backup

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.jksalcedo.tend.data.local.entity.CheckInHistoryEntity
import com.jksalcedo.tend.data.local.entity.PersonEntity
import com.jksalcedo.tend.domain.model.EventType
import com.jksalcedo.tend.domain.model.Note
import com.jksalcedo.tend.domain.model.PersonEvent
import com.jksalcedo.tend.domain.model.SocialLink
import java.io.Reader
import java.io.Writer

internal data class BackupSnapshot(
    val people: List<PersonEntity>,
    val interactionHistory: List<CheckInHistoryEntity>
)

internal object BackupJson {
    private const val VERSION = 1
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).create()

    fun write(snapshot: BackupSnapshot, writer: Writer) {
        val root = JsonObject().apply {
            addProperty("version", VERSION)
            add("people", snapshot.people.toJsonArray { it.toJson() })
            add("interactionHistory", snapshot.interactionHistory.toJsonArray { it.toJson() })
        }
        gson.toJson(root, writer)
    }

    fun read(reader: Reader): BackupSnapshot {
        val root = try {
            gson.fromJson(reader, JsonElement::class.java)
        } catch (e: JsonParseException) {
            throw IllegalArgumentException("Invalid backup JSON", e)
        }
        return when (root) {
            is JsonArray -> BackupSnapshot(root.map { it.record("people").toPerson() }, emptyList())
                .also { validate(it, legacy = true) }
            is JsonObject -> {
                require(root.int("version") == VERSION) { "Unsupported backup version" }
                BackupSnapshot(
                    root.array("people", required = true).map { it.record("people").toPerson() },
                    root.array("interactionHistory", required = true).map {
                        it.record("interactionHistory").toInteraction()
                    }
                ).also { validate(it, legacy = false) }
            }
            else -> throw IllegalArgumentException("A Tend backup must contain a JSON object or array")
        }
    }

    private fun validate(snapshot: BackupSnapshot, legacy: Boolean) {
        val personIds = mutableSetOf<Long>()
        for (person in snapshot.people) {
            if (legacy && person.id == 0L) continue
            require(person.id != 0L && personIds.add(person.id)) { "Missing or duplicate connection ID" }
        }
        val interactionIds = mutableSetOf<Long>()
        for (record in snapshot.interactionHistory) {
            require(record.id != 0L && interactionIds.add(record.id)) { "Missing or duplicate interaction ID" }
            require(record.personId in personIds) { "An interaction refers to a missing connection" }
        }
    }

    // Backup field names are independent of R8 and the JSON used inside Room's converters.
    private fun PersonEntity.toJson() = JsonObject().apply {
        addProperty("id", id)
        addProperty("name", name)
        addProperty("photoUri", photoUri)
        addProperty("phoneNumber", phoneNumber)
        addProperty("email", email)
        add("events", events.toJsonArray { event ->
            JsonObject().apply {
                addProperty("id", event.id)
                addProperty("label", event.label)
                addProperty("date", event.date)
                addProperty("type", event.type.name)
                addProperty("leadTimeDays", event.leadTimeDays)
            }
        })
        add("notes", notes.toJsonArray { note ->
            JsonObject().apply {
                addProperty("id", note.id)
                addProperty("content", note.content)
                addProperty("createdAt", note.createdAt)
            }
        })
        add("socialLinks", socialLinks.toJsonArray { link ->
            JsonObject().apply {
                addProperty("platform", link.platform)
                addProperty("handle", link.handle)
            }
        })
        addProperty("frequencyDays", frequencyDays)
        addProperty("lastContactedAt", lastContactedAt)
        addProperty("nextReminderAt", nextReminderAt)
        addProperty("isArchived", isArchived)
        addProperty("nativeLookupKey", nativeLookupKey)
        addProperty("nativeContactId", nativeContactId)
        addProperty("isDeviceLinkBroken", isDeviceLinkBroken)
        addProperty("localPhotoPath", localPhotoPath)
        add("tags", JsonArray().apply { tags.forEach { add(it) } })
        addProperty("reminderWindowDays", reminderWindowDays)
    }

    private fun JsonObject.toPerson() = PersonEntity(
        id = long("id") ?: 0L,
        name = requiredString("name"),
        photoUri = string("photoUri"),
        phoneNumber = string("phoneNumber"),
        email = string("email"),
        events = array("events").map { item ->
            val event = item.record("events")
            val type = event.string("type") ?: EventType.OTHER.name
            PersonEvent(
                id = event.requiredString("id"),
                label = event.requiredString("label"),
                date = event.requiredLong("date"),
                type = requireNotNull(EventType.entries.firstOrNull { it.name == type }) { "Unknown event type" },
                leadTimeDays = event.int("leadTimeDays") ?: 0
            )
        },
        notes = array("notes").map { item ->
            val note = item.record("notes")
            Note(note.requiredString("id"), note.requiredString("content"), note.requiredLong("createdAt"))
        },
        socialLinks = array("socialLinks").map { item ->
            val link = item.record("socialLinks")
            SocialLink(link.requiredString("platform"), link.requiredString("handle"))
        },
        frequencyDays = requireNotNull(int("frequencyDays")) { "Missing frequencyDays" },
        lastContactedAt = requiredLong("lastContactedAt"),
        nextReminderAt = requiredLong("nextReminderAt"),
        isArchived = boolean("isArchived") ?: false,
        nativeLookupKey = string("nativeLookupKey"),
        nativeContactId = long("nativeContactId"),
        isDeviceLinkBroken = boolean("isDeviceLinkBroken") ?: false,
        localPhotoPath = string("localPhotoPath"),
        tags = array("tags").map { it.text("tags") },
        reminderWindowDays = int("reminderWindowDays") ?: 0
    )

    private fun CheckInHistoryEntity.toJson() = JsonObject().apply {
        addProperty("id", id)
        addProperty("personId", personId)
        addProperty("timestamp", timestamp)
        addProperty("interactionType", interactionType)
        addProperty("note", note)
    }

    private fun JsonObject.toInteraction() = CheckInHistoryEntity(
        id = requiredLong("id"),
        personId = requiredLong("personId"),
        timestamp = requiredLong("timestamp"),
        interactionType = string("interactionType"),
        note = string("note")
    )

    private fun <T> List<T>.toJsonArray(transform: (T) -> JsonElement) =
        JsonArray(size).apply { this@toJsonArray.forEach { add(transform(it)) } }

    private fun JsonObject.field(name: String): JsonElement? = get(name)?.takeUnless { it.isJsonNull }

    private fun JsonElement.record(field: String): JsonObject {
        require(isJsonObject) { "Expected a JSON object in $field" }
        return asJsonObject
    }

    private fun JsonObject.array(name: String, required: Boolean = false): JsonArray {
        val value = field(name)
        if (value == null && !required) return JsonArray()
        require(value is JsonArray) { "Expected a JSON array in $name" }
        return value
    }

    private fun JsonElement.text(name: String): String {
        require(isJsonPrimitive && asJsonPrimitive.isString) { "Expected a string in $name" }
        return asString
    }

    private fun JsonObject.string(name: String): String? = field(name)?.text(name)
    private fun JsonObject.requiredString(name: String): String =
        requireNotNull(string(name)) { "Missing $name" }

    private fun JsonObject.long(name: String): Long? = field(name)?.let {
        require(it.isJsonPrimitive && it.asJsonPrimitive.isNumber) { "Expected a whole number in $name" }
        requireNotNull(it.asString.toLongOrNull()) { "Invalid whole number in $name" }
    }

    private fun JsonObject.int(name: String): Int? = long(name)?.let {
        require(it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) { "$name is outside the supported range" }
        it.toInt()
    }

    private fun JsonObject.requiredLong(name: String): Long =
        requireNotNull(long(name)) { "Missing $name" }

    private fun JsonObject.boolean(name: String): Boolean? = field(name)?.let {
        require(it.isJsonPrimitive && it.asJsonPrimitive.isBoolean) { "Expected a boolean in $name" }
        it.asBoolean
    }
}
