package com.gymlog.app.data.progression

import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.backup.BackupCodec
import com.gymlog.app.data.backup.BackupException
import com.gymlog.app.data.backup.sampleBackupData
import com.gymlog.app.data.progression.PrescriptionKind.DELOAD
import com.gymlog.app.data.progression.PrescriptionKind.FIRST
import com.gymlog.app.data.progression.PrescriptionKind.HOLD
import com.gymlog.app.data.progression.PrescriptionKind.UP
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

// Linear and double progression cases from openGym's progression.test.js (AGPL-3.0), read the way
// 练迹 logs a session: a set short of its reps is marked 没做完 (PARTIAL), one never ticked stays PENDING.
class ProgressionTest {
    private val today: LocalDate = LocalDate.parse("2026-12-14")

    /** A set of [reps]; a negative count is a set short (没做完) of that many, null one not ticked. */
    private fun set(w: Double, reps: Int?, n: Int) = when {
        reps == null -> ExerciseSet(sessionId = 0, exerciseId = 1, setNumber = n, weightKg = w, repsCompleted = 5, status = SetStatus.PENDING)
        reps < 0 -> ExerciseSet(sessionId = 0, exerciseId = 1, setNumber = n, weightKg = w, repsCompleted = -reps, status = SetStatus.PARTIAL)
        else -> ExerciseSet(sessionId = 0, exerciseId = 1, setNumber = n, weightKg = w, repsCompleted = reps, status = SetStatus.EASY)
    }

    /** Sessions three days apart, the last two days before [today]: each row is a weight then its sets' reps. */
    private fun hist(vararg rows: List<Number?>): List<SessionRead> = rows.mapIndexed { i, row ->
        val w = row[0]!!.toDouble()
        val date = today.minusDays(2L + 3L * (rows.size - 1 - i))
        readSession(date, row.drop(1).mapIndexed { k, r -> set(w, r?.toInt(), k + 1) })
    }

    private val linear = ProgressionConfig(ProgressionRule.LINEAR, planReps = 5)
    private val double = ProgressionConfig(ProgressionRule.DOUBLE, repsMin = 8, repsMax = 12)
    private fun next(cfg: ProgressionConfig, vararg rows: List<Number?>) = nextPrescription(cfg, hist(*rows), today)!!

    // --- reading a session and counting stalls ---------------------------------------------------

    @Test
    fun `a session is done when every set was done as planned`() {
        assertTrue(hist(listOf(60, 5, 5, 5)).single().ok)
        assertTrue(!hist(listOf(60, 5, 5, -3)).single().ok)
        assertTrue(!hist(listOf(60, 5, 5, null)).single().ok)
        val s = hist(listOf(40, 10, 9, -8)).single()
        assertEquals(40.0, s.weightKg, 0.0)
        assertEquals(8, s.low)
        assertEquals(10, s.high)
        // A set not ticked wasn't logged: it doesn't pull the reps down, but the session isn't done.
        val skipped = hist(listOf(100, 6, 5, null)).single()
        assertEquals(5, skipped.low)
        assertTrue(!skipped.ok)
    }

    @Test
    fun `double aims past the sets done when one was left unticked`() {
        val p = next(ProgressionConfig(ProgressionRule.DOUBLE, planReps = 5), listOf(100, 5, 5, 5), listOf(100, 6, 5, null))
        assertEquals(HOLD, p.kind)
        assertEquals(5, p.reps)
    }

    @Test
    fun `stalls count back from the most recent session`() {
        fun miss(w: Int, low: Int) = listOf(w, low, -low)
        assertEquals(0, stallCount(hist(listOf(60, 5), listOf(60, 5)), ProgressionRule.LINEAR))
        assertEquals(1, stallCount(hist(listOf(60, 5), listOf(60, -4)), ProgressionRule.LINEAR))
        assertEquals(3, stallCount(hist(listOf(60, -4), listOf(60, -4), listOf(60, -4)), ProgressionRule.LINEAR))
        assertEquals(1, stallCount(hist(listOf(60, -4), listOf(60, 5), listOf(60, -4)), ProgressionRule.LINEAR))
        // Double: lows 8, 9, 8, 9, 8 at one weight never beat the run's best, so the streak stands.
        assertEquals(3, stallCount(hist(miss(40, 8), miss(40, 9), miss(40, 8), miss(40, 9), miss(40, 8)), ProgressionRule.DOUBLE))
        // A best of the run is progress: nothing to count.
        assertEquals(0, stallCount(hist(miss(40, 9), miss(40, 9), miss(40, 9), miss(40, 10)), ProgressionRule.DOUBLE))
    }

    // --- linear ----------------------------------------------------------------------------------

    @Test
    fun `linear says nothing about the weight before there is any history`() {
        val p = nextPrescription(linear, emptyList(), today)!!
        assertEquals(FIRST, p.kind)
        assertNull(p.weightKg)
    }

    @Test
    fun `linear adds a step after a clean session and repeats after a miss`() {
        next(linear, listOf(60, 5, 5, 5)).let { assertEquals(UP, it.kind); assertEquals(62.5, it.weightKg!!, 0.0) }
        next(linear, listOf(60, 5, 5, -3)).let { assertEquals(HOLD, it.kind); assertEquals(60.0, it.weightKg!!, 0.0) }
        // A set never ticked was not done.
        next(linear, listOf(60, 5, 5, null)).let { assertEquals(HOLD, it.kind); assertEquals(60.0, it.weightKg!!, 0.0) }
        // The exercise's own step.
        assertEquals(61.0, next(linear.copy(incrementKg = 1.0), listOf(60, 5, 5, 5)).weightKg!!, 0.0)
    }

    @Test
    fun `linear deloads after three misses in a row, onto a loadable weight`() {
        val p = next(linear, listOf(60, 5, 5, -3), listOf(60, 5, -4, -4), listOf(60, 5, 5, -4))
        assertEquals(DELOAD, p.kind)
        assertEquals(55.0, p.weightKg!!, 0.0) // 60 × 5 → 1RM 70 × 0.9 = 63 → 54 kg for 5 → the nearer step, 55
        assertEquals(3, DELOAD_AFTER)
    }

    @Test
    fun `the deload aims at the planned reps, not the reps that were managed`() {
        val p = next(linear.copy(planReps = 8), listOf(60, -6, -6, -6), listOf(60, -6, -6, -6), listOf(60, -6, -6, -6))
        assertEquals(DELOAD, p.kind)
        assertEquals(selectDeloadCandidate(60.0, 8, 2.5)!!.weight, p.weightKg!!, 0.0)
        assertEquals(8, p.reps)
    }

    @Test
    fun `a load lighter than a step holds instead of deloading upward`() {
        val p = next(linear, listOf(1, -1, -1, -1), listOf(1, -1, -1, -1), listOf(1, -1, -1, -1))
        assertEquals(DELOAD, p.kind)
        assertEquals(1.0, p.weightKg!!, 0.0)
        assertTrue(p.why, p.why.contains("保持"))
    }

    @Test
    fun `a good session in between clears the stall, and a deload starts a new streak`() {
        assertEquals(HOLD, next(linear, listOf(60, 5, 5, -3), listOf(60, 5, 5, 5), listOf(60, 5, 5, -3)).kind)
        val stalled = arrayOf(listOf(60, -4, -4, -4), listOf(60, -4, -4, -4), listOf(60, -4, -4, -4))
        val deload = next(linear, *stalled)
        assertEquals(DELOAD, deload.kind)
        // A bad day at the lighter weight is the first miss of a new run, not the fourth of the old one.
        val after = next(linear, *stalled, listOf(deload.weightKg!!, -4, -4, -4))
        assertEquals(HOLD, after.kind)
        assertEquals(deload.weightKg!!, after.weightKg!!, 0.0)
    }

    @Test
    fun `a deload is never under one step and always lighter`() {
        val tiny = next(linear, listOf(2.5, -1, -1, -1), listOf(2.5, -1, -1, -1), listOf(2.5, -1, -1, -1))
        assertEquals(2.5, tiny.weightKg!!, 0.0)
        val small = next(linear, listOf(5, -1, -1, -1), listOf(5, -1, -1, -1), listOf(5, -1, -1, -1))
        assertTrue(small.weightKg!! < 5.0)
    }

    // --- double ----------------------------------------------------------------------------------

    @Test
    fun `double adds weight and goes back to the bottom at the top of the range`() {
        val p = next(double, listOf(40, 12, 12, 12))
        assertEquals(UP, p.kind)
        assertEquals(42.5, p.weightKg!!, 0.0)
        assertEquals(8, p.reps)
        assertEquals("上次每组都做到 12 次 → 加 2.5 kg，回到 8 次", p.why)
    }

    @Test
    fun `double holds the weight for a session done as planned short of the top`() {
        val p = next(double, listOf(40, 8, 8, 8))
        assertEquals(HOLD, p.kind)
        assertEquals(40.0, p.weightKg!!, 0.0)
        assertEquals(9, p.reps)
    }

    @Test
    fun `double asks for one more rep than the weakest set, never past the top`() {
        assertEquals(10, next(double, listOf(40, 10, -9, -9)).reps)
        assertEquals(12, next(double, listOf(40, 12, 12, -11)).reps)
    }

    @Test
    fun `double deloads after a run of stalls and restarts at the bottom of the range`() {
        val p = next(double, listOf(40, -9, -9, -9), listOf(40, -9, -9, -9), listOf(40, -9, -9, -9))
        assertEquals(DELOAD, p.kind)
        assertEquals(8, p.reps)
        assertEquals(40.0, p.weightKg!!, 0.0) // 40 × 8 is the closest Epley candidate
    }

    @Test
    fun `double does not deload again when the deload was done as prescribed`() {
        val stalled = arrayOf(listOf(40, -9, -9, -9), listOf(40, -9, -9, -9), listOf(40, -9, -9, -9))
        val deload = next(double, *stalled)
        val after = next(double, *stalled, listOf(deload.weightKg!!, deload.reps, deload.reps, deload.reps))
        assertNotEquals(DELOAD, after.kind)
        assertTrue(after.weightKg!! >= deload.weightKg!!)
    }

    @Test
    fun `double climbs a range wider than the deload budget instead of cutting on the way up`() {
        val rows = mutableListOf<List<Number?>>()
        var p = Prescription(ProgressionRule.DOUBLE, FIRST, 40.0, 8, "")
        repeat(5) {
            rows += listOf(p.weightKg!!, p.reps, p.reps, p.reps)
            p = next(double, *rows.toTypedArray())
            assertNotEquals(DELOAD, p.kind)
        }
        assertEquals(UP, p.kind)
        assertEquals(42.5, p.weightKg!!, 0.0)
        assertEquals(8, p.reps)
    }

    @Test
    fun `the range defaults to the plan's reps at the top`() {
        assertEquals(RepRange(8, 12), repRange(null, null, 12))
        assertEquals(RepRange(6, 8), repRange(null, null, 8))
        assertEquals(RepRange(8, 12), repRange(null, null, null))
        assertEquals(RepRange(10, 11), repRange(10, 10, null))
        val p = nextPrescription(ProgressionConfig(ProgressionRule.DOUBLE, planReps = 10), emptyList(), today)!!
        assertEquals(6, p.reps)
    }

    // --- every rule --------------------------------------------------------------------------------

    @Test
    fun `after more than two weeks off the weight holds`() {
        val old = readSession(today.minusDays(20), listOf(set(60.0, 5, 1), set(60.0, 5, 2)))
        val p = nextPrescription(linear, listOf(old), today)!!
        assertEquals(HOLD, p.kind)
        assertEquals(60.0, p.weightKg!!, 0.0)
        assertTrue(p.why, p.why.startsWith("隔了 20 天"))
    }

    @Test
    fun `bodyweight work climbs reps instead of load`() {
        next(linear, listOf(0, 12, 12, 12)).let { assertEquals(UP, it.kind); assertEquals(0.0, it.weightKg!!, 0.0); assertEquals(13, it.reps) }
        next(linear, listOf(0, 12, 12, -10)).let { assertEquals(HOLD, it.kind); assertEquals(10, it.reps) }
        // At the top of a double range: time for load or a harder variation.
        next(double, listOf(0, 12, 12, 12)).let { assertEquals(HOLD, it.kind); assertEquals(12, it.reps); assertTrue(it.why.contains("加负重")) }
    }

    @Test
    fun `off says nothing`() {
        assertNull(nextPrescription(ProgressionConfig(ProgressionRule.OFF), hist(listOf(60, 5)), today))
    }

    @Test
    fun `by feel is the old rule with its reason`() {
        val feel = ProgressionConfig(ProgressionRule.FEEL)
        next(feel, listOf(60, 5, 5, 5)).let { assertEquals(UP, it.kind); assertEquals(62.5, it.weightKg!!, 0.0); assertEquals("上次都做完、不吃力 → 加约 5%", it.why) }
        next(feel, listOf(60, 5, 5, -3)).let { assertEquals(HOLD, it.kind); assertEquals(60.0, it.weightKg!!, 0.0) }
        // Bodyweight: nothing to add (the old rule offered 2.5 kg).
        assertNull(nextPrescription(feel, hist(listOf(0, 12, 12)), today))
        val failed = readSession(today.minusDays(2), listOf(set(100.0, 5, 1), set(100.0, 2, 2).copy(status = SetStatus.FAILED)))
        nextPrescription(feel, listOf(failed), today)!!.let { assertEquals(DELOAD, it.kind); assertEquals(95.0, it.weightKg!!, 0.0) }
    }

    // --- the Epley deload ------------------------------------------------------------------------

    @Test
    fun `the deload candidate comes closest to the cut 1RM on the grid`() {
        val c = selectDeloadCandidate(60.0, 5, 2.5)!!
        assertEquals(63.0, c.target1RM, 0.0)
        assertEquals(55.0, c.weight, 0.0)
        assertEquals(5, c.reps)
        // With a range, a lighter rep target at the same weight is a candidate too.
        val r = selectDeloadCandidate(40.0, 12, 2.5, repsMin = 8)!!
        assertEquals(40.0, r.weight, 0.0)
        assertEquals(8, r.reps)
    }

    // --- history, storage, backups ---------------------------------------------------------------

    @Test
    fun `sessions are read in order, and a workout with nothing done is not one`() {
        fun row(session: Long, date: String, start: Long, w: Double, status: SetStatus) = DatedSet(
            ExerciseSet(sessionId = session, exerciseId = 1, setNumber = 1, weightKg = w, repsCompleted = 5, status = status),
            LocalDate.parse(date),
            Instant.ofEpochMilli(start),
        )
        val sessions = sessionsOf(
            listOf(
                row(3, "2026-12-10", 2, 70.0, SetStatus.EASY),
                row(9, "2026-12-10", 1, 65.0, SetStatus.EASY),
                row(5, "2026-12-01", 0, 60.0, SetStatus.EASY),
                row(7, "2026-12-12", 0, 80.0, SetStatus.PENDING),
            )
        )
        assertEquals(listOf(60.0, 65.0, 70.0), sessions.map { it.weightKg })
    }

    @Test
    fun `backups carry the rules, and an older file has none`() {
        val at = Instant.parse("2026-12-14T10:00:00Z")
        val exercise = sampleBackupData().exercises.first().id
        val data = sampleBackupData().copy(progression = listOf(ExerciseProgression(exercise, "DOUBLE", 8, 12)))
        val json = BackupCodec.encode(data, at, "2.0")
        assertEquals(data, BackupCodec.decode(json))
        val older = JsonObject(Json.parseToJsonElement(json).jsonObject.filterKeys { it != "progression" })
        assertNull(BackupCodec.decode(older.toString()).progression)
        // A rule for an exercise the file doesn't have is a broken file.
        val broken = BackupCodec.encode(data.copy(progression = listOf(ExerciseProgression(999_999, "LINEAR"))), at, "2.0")
        assertThrows(BackupException.Corrupt::class.java) { BackupCodec.decode(broken) }
    }

    /** The migration must create the table exactly as Room expects it, or the app crashes on upgrade. */
    @Test
    fun `the migration matches room's schema for version 17`() {
        val schema = File("schemas/com.gymlog.app.data.GymLogDatabase/17.json")
        val db = Json.parseToJsonElement(schema.readText()).jsonObject["database"]!!.jsonObject
        assertEquals(17, db["version"]!!.jsonPrimitive.content.toInt())
        val table = db["entities"]!!.jsonArray.map { it.jsonObject }.first { it["tableName"]!!.jsonPrimitive.content == "exercise_progression" }
        val create = table["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "exercise_progression")
        assertEquals(create, ExerciseProgression.migration16to17.single())
    }
}
