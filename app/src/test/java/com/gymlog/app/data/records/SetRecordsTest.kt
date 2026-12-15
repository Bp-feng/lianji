package com.gymlog.app.data.records

import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.core.e1rm
import com.gymlog.app.data.records.RecordKind.E1RM
import com.gymlog.app.data.records.RecordKind.REPS
import com.gymlog.app.data.records.RecordKind.VOLUME
import com.gymlog.app.data.records.RecordKind.WEIGHT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

// Cases from openGym's set-records.test.js (AGPL-3.0), for what 练迹 logs.
class SetRecordsTest {

    private fun set(w: Double, r: Int, status: SetStatus = SetStatus.EASY) =
        ExerciseSet(sessionId = 1, exerciseId = 1, setNumber = 1, weightKg = w, repsCompleted = r, status = status)

    @Test
    fun `the baseline reads the best load, estimate and set volume`() {
        val b = recordBaseline(listOf(set(80.0, 5), set(70.0, 8)))
        assertTrue(b.any)
        assertEquals(80.0, b.weightKg, 0.0)
        assertEquals(e1rm(80.0, 5.0), b.e1rm, 1e-9)
        assertEquals(560.0, b.volume, 0.0)
        assertEquals(listOf(LiftPoint(80.0, 5), LiftPoint(70.0, 8)), b.points)
    }

    @Test
    fun `sets not done, failed or without reps are left out`() {
        val b = recordBaseline(
            listOf(set(100.0, 5, SetStatus.PENDING), set(100.0, 3, SetStatus.FAILED), set(90.0, 0), set(60.0, 5, SetStatus.PARTIAL))
        )
        assertEquals(listOf(LiftPoint(60.0, 5)), b.points)
    }

    @Test
    fun `an exercise never logged sets no records`() {
        val b = recordBaseline(emptyList())
        assertFalse(b.any)
        assertEquals(emptyList<RecordKind>(), recordKindsOf(100.0, 5, b))
        assertEquals(listOf(emptyList<RecordKind>()), entryRecords(listOf(set(100.0, 5)), b))
    }

    @Test
    fun `the four kinds are kept apart`() {
        val b = recordBaseline(listOf(set(80.0, 5), set(70.0, 8)))
        assertEquals(listOf(WEIGHT), recordKindsOf(82.5, 3, b))
        assertEquals(listOf(REPS, E1RM), recordKindsOf(80.0, 6, b))
        assertEquals(listOf(REPS, VOLUME), recordKindsOf(70.0, 9, b))
        // 75 × 8: at 75 or heavier the record is 5 reps (80 × 5), so 8 is one, and so is 600 kg.
        assertEquals(listOf(REPS, E1RM, VOLUME), recordKindsOf(75.0, 8, b))
        assertEquals(emptyList<RecordKind>(), recordKindsOf(60.0, 8, b))
    }

    @Test
    fun `reps are read at this weight or heavier`() {
        val b = recordBaseline(listOf(set(80.0, 5), set(70.0, 8)))
        assertEquals(5, repsRecordAt(b, 75.0))
        assertEquals(8, repsRecordAt(b, 70.0))
        assertNull(repsRecordAt(b, 85.0))
        // A load never lifted before is a weight record, not a rep record.
        assertEquals(listOf(WEIGHT), recordKindsOf(90.0, 1, b))
    }

    @Test
    fun `a bodyweight set has rep records only, against other bodyweight sets`() {
        val b = recordBaseline(listOf(set(0.0, 10)))
        assertEquals(listOf(REPS), recordKindsOf(0.0, 11, b))
        assertEquals(emptyList<RecordKind>(), recordKindsOf(0.0, 10, b))
        // 5 kg on a belt is not held against the bodyweight sets.
        val loaded = recordBaseline(listOf(set(0.0, 12), set(5.0, 6)))
        assertEquals(6, repsRecordAt(loaded, 5.0))
        assertEquals(12, repsRecordAt(loaded, 0.0))
    }

    @Test
    fun `each set is held against the history and the done sets above it`() {
        val b = recordBaseline(listOf(set(80.0, 5)))
        val rec = entryRecords(listOf(set(82.5, 5), set(85.0, 5), set(85.0, 4), set(90.0, 5, SetStatus.PENDING)), b)
        assertEquals(listOf(WEIGHT, E1RM, VOLUME), rec[0])
        assertEquals(listOf(WEIGHT, E1RM, VOLUME), rec[1])
        assertEquals(emptyList<RecordKind>(), rec[2])
        assertEquals(emptyList<RecordKind>(), rec[3])
    }

    @Test
    fun `the hint says the share of the best estimate and the reps to a rep record`() {
        val b = recordBaseline(listOf(set(100.0, 5), set(80.0, 8)))
        val h = recordHint(80.0, 6, b)!!
        assertEquals((e1rm(80.0, 6.0) / e1rm(100.0, 5.0) * 100).roundToInt(), h.pct)
        assertEquals(3, h.moreReps)
        assertEquals(emptyList<RecordKind>(), h.record)
        assertEquals("这个重量再多 3 次就破纪录 · 最好预估 1RM 的 82%", recordHintText(h))
    }

    @Test
    fun `the hint says nothing about reps when the plan already beats them`() {
        val b = recordBaseline(listOf(set(100.0, 5), set(80.0, 8)))
        val h = recordHint(100.0, 6, b)!!
        assertNull(h.moreReps)
        assertTrue(REPS in h.record)
        assertTrue(h.pct!! > 100)
        assertEquals("做到这些次数就是纪录 · 超过最好的预估 1RM", recordHintText(h))
        assertEquals("比以往都重，量力而行 · 超过最好的预估 1RM", recordHintText(recordHint(102.5, 5, b)))
    }

    @Test
    fun `no hint the first time or without reps, and none of the 1RM past 12 reps`() {
        assertNull(recordHint(80.0, 6, recordBaseline(emptyList())))
        val b = recordBaseline(listOf(set(100.0, 5)))
        assertNull(recordHint(80.0, 0, b))
        // 15 reps has no estimated 1RM (so no share of it), and nothing was done at 110 kg or more.
        val h = recordHint(110.0, 15, b)!!
        assertEquals(listOf(WEIGHT, VOLUME), h.record)
        assertNull(h.pct)
        assertNull(h.moreReps)
    }

    @Test
    fun `plus folds a workout's done sets into the baseline`() {
        val b = recordBaseline(listOf(set(80.0, 5))).plus(listOf(set(85.0, 5), set(90.0, 5, SetStatus.PENDING)))
        assertEquals(85.0, b.weightKg, 0.0)
        assertEquals(2, b.points.size)
    }

    @Test
    fun `the line names the records`() {
        assertEquals("新纪录：最大重量 · 预估 1RM", recordsLine(listOf(WEIGHT, E1RM)))
    }
}
