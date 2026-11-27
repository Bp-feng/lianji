package com.gymlog.app.data.sync

import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SyncRowsTest {

    @Test
    fun `rows sent to the server keep within its checks`() {
        val set = ExerciseSet(
            id = 5, sessionId = 1, exerciseId = 1, setNumber = 0, weightKg = 140.0, repsCompleted = 3600,
            durationSec = 3600, status = SetStatus.HARD, speedKmh = 4.5, inclinePct = 13.0, avgHr = 300, kcal = 330,
        )
        val row = SyncRows.set(set, "u-set", "u-sess", "u-ex", 1000)
        assertEquals(JsonPrimitive(1), row["set_number"])
        assertEquals(JsonNull, row["reps"]) // a timed set's seconds don't fit as reps
        assertEquals(JsonNull, row["avg_hr"])
        assertEquals(JsonPrimitive("HARD"), row["status"])
        assertEquals(JsonPrimitive(4.5), row["speed_kmh"])
        assertEquals(JsonNull, row["rpe"]) // none given
        assertEquals(JsonPrimitive(8.5), SyncRows.set(set.copy(rpe = 8.5), "u-set", "u-sess", "u-ex", 1000)["rpe"])
        assertEquals(JsonNull, SyncRows.set(set.copy(rpe = 4.0), "u-set", "u-sess", "u-ex", 1000)["rpe"]) // below 5
    }

    @Test
    fun `a set from the web gets a status from its RPE, a set from Fit keeps its own`() {
        fun row(json: String) = Json.parseToJsonElement(json).jsonObject
        val web = SyncRows.toSet(row("""{"id":"s","set_number":1,"weight_kg":110,"reps":3,"rpe":9.5}"""), 0, 1, 1)
        assertEquals(SetStatus.HARD, web.status)
        assertEquals(9.5, web.rpe!!, 0.0)
        assertEquals(SetStatus.EASY, SyncRows.toSet(row("""{"id":"s","reps":5,"rpe":8}"""), 0, 1, 1).status)
        assertEquals(SetStatus.EASY, SyncRows.toSet(row("""{"id":"s","reps":5}"""), 0, 1, 1).status)
        val fit = SyncRows.toSet(row("""{"id":"s","reps":5,"rpe":9.5,"status":"EASY"}"""), 0, 1, 1)
        assertEquals(SetStatus.EASY, fit.status)
        assertNull(SyncRows.toSet(row("""{"id":"s","reps":5,"rpe":11}"""), 0, 1, 1).rpe)
    }

    @Test
    fun `a session's notes and RPE go both ways`() {
        val s = WorkoutSession(
            id = 1, workoutId = null, date = LocalDate.parse("2026-11-25"), status = SessionStatus.COMPLETED,
            startedAt = Instant.parse("2026-11-25T09:00:00Z"), completedAt = Instant.parse("2026-11-25T10:00:00Z"),
            notes = "  卧推状态好  ", rpe = 8.0,
        )
        val up = SyncRows.session(s, "u", null, 1)!!
        assertEquals(JsonPrimitive("卧推状态好"), up["notes"])
        assertEquals(JsonPrimitive(8.0), up["rpe"])
        assertEquals(JsonNull, SyncRows.session(s.copy(notes = " ", rpe = 0.0), "u", null, 1)!!["notes"])
        val down = SyncRows.toSession(
            Json.parseToJsonElement(
                """{"id":"u","date":"2026-11-25","status":"COMPLETED","started_at":"2026-11-25T09:00:00+00:00",
                   "notes":"腿有点酸","rpe":7.5}""",
            ).jsonObject, 0, null,
        )!!
        assertEquals("腿有点酸", down.notes)
        assertEquals(7.5, down.rpe!!, 0.0)
    }

    @Test
    fun `for body weight the newer side wins and a phone edit goes up once`() {
        val cloud = CloudWeight(80.0, "2026-11-24", modifiedAt = 1_000)
        assertEquals(WeightAction.PUSH, bodyWeightAction(81.0, localAt = 2_000, syncedAt = 0, remote = cloud))
        assertEquals(WeightAction.PUSH, bodyWeightAction(81.0, localAt = 2_000, syncedAt = 0, remote = null))
        assertEquals(WeightAction.NOTHING, bodyWeightAction(81.0, localAt = 2_000, syncedAt = 2_000, remote = cloud))
        assertEquals(WeightAction.PULL, bodyWeightAction(81.0, localAt = 500, syncedAt = 500, remote = cloud))
        // Never typed on this phone: the log's weight comes down.
        assertEquals(WeightAction.PULL, bodyWeightAction(null, localAt = 0, syncedAt = 0, remote = cloud))
        assertEquals(WeightAction.NOTHING, bodyWeightAction(null, localAt = 0, syncedAt = 0, remote = null))
        // A weight set long ago but never sent (before this version) does not override a newer log entry.
        assertEquals(WeightAction.PULL, bodyWeightAction(75.0, localAt = 0, syncedAt = 0, remote = cloud))
    }

    @Test
    fun `a workout in progress is not sent, a finished one carries its length`() {
        val s = WorkoutSession(
            id = 1, workoutId = 2, date = LocalDate.parse("2026-11-25"), status = SessionStatus.IN_PROGRESS,
            startedAt = Instant.parse("2026-11-25T09:00:00Z"),
        )
        assertNull(SyncRows.session(s, "u", null, 1))
        val done = SyncRows.session(
            s.copy(status = SessionStatus.COMPLETED, completedAt = Instant.parse("2026-11-25T11:30:00Z")), "u", "u-plan", 1,
        )!!
        assertEquals(JsonPrimitive(150), done["duration_min"])
        assertEquals(JsonPrimitive("u-plan"), done["plan_id"])
        assertEquals(JsonNull, done["notes"])
        // The title only 练迹 has is never sent, so it can't be blanked.
        assertNull(done["title"])
    }

    @Test
    fun `server rows become local rows`() {
        val row = Json.parseToJsonElement(
            """{"id":"u1","name":"跑步机坡度走","type":"CARDIO","cardio_fixed_dimension":"TIME","fixed_value":null,
               "level":13,"distance_display_km":false,"weight_increment_kg":2.5,"library_id":"treadmill-incline-walk",
               "client_modified_at":5,"server_updated_at":"2026-11-25T16:57:01.123456+00:00","deleted":false}""",
        ).jsonObject
        val e = SyncRows.toExercise(row, 7)!!
        assertEquals(7L, e.id)
        assertNull(e.cardioFixedDimension) // a fixed dimension needs its value
        assertEquals(5L, SyncRows.modifiedAt(row))

        val session = Json.parseToJsonElement(
            """{"id":"s1","plan_id":null,"date":"2026-11-25","status":"COMPLETED",
               "started_at":"2026-11-25T09:00:00+00:00","completed_at":"2026-11-25T10:30:00.5+00:00"}""",
        ).jsonObject
        val ws = SyncRows.toSession(session, 0, null)!!
        assertEquals(Instant.parse("2026-11-25T09:00:00Z"), ws.startedAt)
        assertEquals(Instant.parse("2026-11-25T10:30:00.5Z"), ws.completedAt)
        assertNull(SyncRows.toSession(Json.parseToJsonElement("""{"status":"IN_PROGRESS","date":"2026-11-25","started_at":"2026-11-25T09:00:00Z"}""").jsonObject, 0, null))

        val set = SyncRows.toSet(Json.parseToJsonElement("""{"set_number":2,"weight_kg":100,"reps":5,"rpe":8}""").jsonObject, 0, 1, 2)
        assertEquals(SetStatus.EASY, set.status) // logged on the web without a Fit status
        assertEquals(100.0, set.weightKg!!, 0.0)
    }

    @Test
    fun `last writer wins`() {
        val clean = SyncId("exercises", 1, "u", modifiedAt = 100, dirty = false, remote = true)
        val edited = clean.copy(dirty = true)
        assertEquals(PullAction.INSERT_LOCAL, pullAction(null, 100, false))
        assertEquals(PullAction.NOTHING, pullAction(null, 100, true))
        assertEquals(PullAction.NOTHING, pullAction(clean, 100, false)) // our own push coming back
        assertEquals(PullAction.UPDATE_LOCAL, pullAction(clean, 200, false))
        assertEquals(PullAction.DELETE_LOCAL, pullAction(clean, 200, true))
        assertEquals(PullAction.KEEP_LOCAL, pullAction(edited, 50, false))
        assertEquals(PullAction.KEEP_LOCAL, pullAction(edited, 50, true)) // edited after it was deleted elsewhere
        assertEquals(PullAction.UPDATE_LOCAL, pullAction(edited, 200, false))
    }

    @Test
    fun `the first sync merges the same exercise and plan instead of duplicating them`() {
        val squat = Exercise(id = 3, name = "我的深蹲", type = ExerciseType.WEIGHT, libraryId = "squat")
        val custom = Exercise(id = 4, name = "推雪橇", type = ExerciseType.WEIGHT)
        val walk = Exercise(id = 5, name = "坡度走", type = ExerciseType.CARDIO, cardioFixedDimension = CardioFixedDimension.TIME, fixedValue = 1800)
        val local = listOf(squat, custom, walk)
        assertEquals(squat, matchExercise(Exercise(name = "杠铃深蹲", type = ExerciseType.WEIGHT, libraryId = "squat"), local))
        assertEquals(custom, matchExercise(Exercise(name = " 推雪橇 ", type = ExerciseType.WEIGHT), local))
        assertNull(matchExercise(Exercise(name = "推雪橇", type = ExerciseType.TIMED), local))
        assertNull(matchExercise(walk.copy(id = 0, fixedValue = 2400), local))
        assertEquals(walk, matchExercise(walk.copy(id = 0), local))
        assertEquals(Workout(2, "腿日"), matchWorkout(Workout(0, "腿日"), listOf(Workout(1, "推日"), Workout(2, "腿日"))))
    }

    @Test
    fun `pull queries page on server time and id`() {
        val ts = "2026-11-25T16:57:01.123456+00:00"
        assertEquals(
            "select=*&server_updated_at=gt.2026-11-25T16%3A57%3A01.123456%2B00%3A00&order=server_updated_at.asc,id.asc&limit=500",
            SupabaseApi.changedSinceQuery(ts, null, 500),
        )
        // The same string the server accepted when checked by hand (supabase, 2026-11-25).
        assertEquals(
            "select=*&or=%28server_updated_at.gt.%222026-11-25T16%3A57%3A01.123456%2B00%3A00%22%2Cand%28server_updated_at.eq." +
                "%222026-11-25T16%3A57%3A01.123456%2B00%3A00%22%2Cid.gt.00000000-0000-4000-8000-00000000000a%29%29" +
                "&order=server_updated_at.asc,id.asc&limit=500",
            SupabaseApi.changedSinceQuery(ts, "00000000-0000-4000-8000-00000000000a", 500),
        )
    }
}
