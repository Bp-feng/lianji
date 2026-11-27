package com.gymlog.app.data.backup

import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Backups since format version 2 carry 练迹's data too; version 1 files still import and leave it alone. */
class LianjiBackupTest {
    private val exportedAt = Instant.parse("2026-11-27T10:00:00Z")
    private val day = LocalDate.parse("2026-11-27")

    private val lianji = LianjiBackup(
        meals = listOf(
            MealItem(1, day, "早餐", "水煮蛋", "1 个", 2.0, 72.0, 6.3, 0.4, 4.8, "manual"),
            MealItem(2, day, "午餐", "牛肉面", null, 1.0, 550.0, null, null, null, null),
        ),
        bodyLogs = listOf(
            BodyLog(day.minusDays(1), weightKg = 81.2, bodyFatPct = 15.0, waistCm = 80.0, steps = 9000, notes = "空腹", modifiedAt = 0, dirty = true),
            BodyLog(day, steps = 12000, modifiedAt = 0, dirty = true),
        ),
        profile = Profile(sex = "男", age = 27, heightCm = 172.0, goal = "增肌", level = "高水平", daysPerWeek = 5, modifiedAt = 0, dirty = true),
        coachNotes = listOf(CoachNote(1, "多练背。", Instant.parse("2026-11-24T08:00:00Z"))),
    )
    private val data = sampleBackupData().copy(lianji = lianji)

    @Test
    fun `version 2 round-trips 练迹's data`() {
        val json = BackupCodec.encode(data, exportedAt, "2.0")
        assertTrue(json.contains("\"formatVersion\": 2"))
        assertEquals(data, BackupCodec.decode(json))
    }

    @Test
    fun `a file without a profile keeps that part empty`() {
        val noProfile = data.copy(lianji = lianji.copy(profile = null))
        assertEquals(noProfile, BackupCodec.decode(BackupCodec.encode(noProfile, exportedAt, "2.0")))
    }

    @Test
    fun `a version 1 file imports with no 练迹 data`() {
        val v2 = Json.parseToJsonElement(BackupCodec.encode(data, exportedAt, "2.0")).jsonObject
        val v1 = JsonObject(v2.filterKeys { it !in setOf("meals", "bodyLogs", "profile", "coachNotes") } + ("formatVersion" to JsonPrimitive(1)))
        val back = BackupCodec.decode(v1.toString())
        assertNull(back.lianji)
        assertEquals(sampleBackupData(), back)
    }

    @Test
    fun `two entries for one day or duplicate ids are refused`() {
        fun refused(bad: LianjiBackup) = runCatching { BackupCodec.decode(BackupCodec.encode(data.copy(lianji = bad), exportedAt, "2.0")) }
            .exceptionOrNull() is BackupException.Corrupt
        assertTrue(refused(lianji.copy(bodyLogs = lianji.bodyLogs + lianji.bodyLogs.first())))
        assertTrue(refused(lianji.copy(meals = lianji.meals + lianji.meals.first())))
        assertTrue(refused(lianji.copy(coachNotes = lianji.coachNotes + lianji.coachNotes.first())))
    }
}
