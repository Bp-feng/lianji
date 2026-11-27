package com.gymlog.app.data.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * The migration and triggers against a real SQLite: a version 10 database built from Room's
 * exported schema, with some data, migrated with [SyncSchema.migration10to11].
 */
class SyncSchemaTest {
    private lateinit var conn: Connection

    private fun exec(sql: String) {
        conn.createStatement().use { it.execute(sql) }
    }

    private fun long(sql: String): Long = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getLong(1) }
    }

    private fun strings(sql: String): List<String> = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
    }

    private fun schema(version: Int) =
        Json.parseToJsonElement(File("schemas/com.gymlog.app.data.GymLogDatabase/$version.json").readText())
            .jsonObject.getValue("database").jsonObject

    @Before
    fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        exec("PRAGMA foreign_keys = ON") // as Room does
        schema(10).getValue("entities").jsonArray.forEach { e ->
            val o = e.jsonObject
            val table = o.getValue("tableName").jsonPrimitive.content
            exec(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            o["indices"]?.jsonArray?.forEach { i ->
                exec(i.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
        }
        exec("INSERT INTO exercises (id, name, type, distanceDisplayKm, weightIncrementKg) VALUES (1, '杠铃深蹲', 'WEIGHT', 0, 2.5)")
        exec("INSERT INTO workouts (id, name) VALUES (1, '腿日')")
        exec("INSERT INTO workout_exercises (id, workoutId, exerciseId, targetSets, sortOrder) VALUES (1, 1, 1, 4, 0)")
        exec("INSERT INTO workout_sessions (id, workoutId, date, status, startedAt) VALUES (1, 1, '2026-11-25', 'COMPLETED', 0)")
        exec("INSERT INTO exercise_sets (id, sessionId, exerciseId, setNumber, status) VALUES (1, 1, 1, 1, 'EASY'), (2, 1, 1, 2, 'HARD')")
        SyncSchema.migration10to11.forEach(::exec)
    }

    @After
    fun tearDown() = conn.close()

    @Test
    fun `existing rows get unique ids and are due for upload`() {
        assertEquals(6, long("SELECT COUNT(*) FROM sync_ids WHERE dirty = 1 AND remote = 0"))
        val uids = strings("SELECT uid FROM sync_ids")
        assertEquals(uids.size, uids.toSet().size)
        val uuid4 = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
        uids.forEach { assertTrue("not a UUID v4: $it", uuid4.matches(it)) }
        val now = System.currentTimeMillis()
        assertTrue(kotlin.math.abs(long("SELECT MIN(modifiedAt) FROM sync_ids") - now) < 60_000)
    }

    @Test
    fun `inserts and updates are tracked, and an update keeps the id`() {
        exec("INSERT INTO exercises (id, name, type, distanceDisplayKm, weightIncrementKg) VALUES (2, '卧推', 'WEIGHT', 0, 2.5)")
        assertEquals(1, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'exercises' AND localId = 2 AND dirty = 1"))

        exec("UPDATE sync_ids SET dirty = 0, remote = 1, modifiedAt = 1 WHERE tbl = 'workouts'")
        val before = strings("SELECT uid FROM sync_ids WHERE tbl = 'workouts'")
        exec("UPDATE workouts SET name = '腿日（重）' WHERE id = 1")
        assertEquals(before, strings("SELECT uid FROM sync_ids WHERE tbl = 'workouts'"))
        assertEquals(1, long("SELECT dirty FROM sync_ids WHERE tbl = 'workouts'"))
        assertTrue(long("SELECT modifiedAt FROM sync_ids WHERE tbl = 'workouts'") > 1)
    }

    @Test
    fun `deleting leaves tombstones only for rows the server has, including cascaded children`() {
        exec("UPDATE sync_ids SET remote = 1 WHERE tbl IN ('workout_sessions', 'exercise_sets')")
        exec("UPDATE sync_ids SET remote = 0 WHERE tbl = 'exercise_sets' AND localId = 2")
        exec("DELETE FROM workout_sessions WHERE id = 1") // its sets go by cascade
        assertEquals(0, long("SELECT COUNT(*) FROM sync_ids WHERE tbl IN ('workout_sessions', 'exercise_sets')"))
        assertEquals(listOf("exercise_sets", "workout_sessions"), strings("SELECT tbl FROM sync_tombstones ORDER BY tbl"))
    }

    @Test
    fun `deleting a plan clears it from its workouts, which then need uploading`() {
        exec("UPDATE sync_ids SET dirty = 0, remote = 1")
        exec("DELETE FROM workouts WHERE id = 1") // workout_sessions.workoutId: SET NULL; workout_exercises: CASCADE
        assertEquals(1, long("SELECT dirty FROM sync_ids WHERE tbl = 'workout_sessions' AND localId = 1"))
        assertEquals(listOf("workout_exercises", "workouts"), strings("SELECT tbl FROM sync_tombstones ORDER BY tbl"))
    }

    @Test
    fun `version 12 forgets which synced sessions and sets it holds, but keeps unsent edits`() {
        exec("UPDATE sync_ids SET dirty = 0, remote = 1, modifiedAt = 5")
        exec("UPDATE sync_ids SET dirty = 1, modifiedAt = 9 WHERE tbl = 'exercise_sets' AND localId = 2")
        SyncSchema.refetchSessionsAndSets.forEach(::exec)
        assertEquals(0, long("SELECT modifiedAt FROM sync_ids WHERE tbl = 'workout_sessions' AND localId = 1"))
        assertEquals(0, long("SELECT modifiedAt FROM sync_ids WHERE tbl = 'exercise_sets' AND localId = 1"))
        assertEquals(9, long("SELECT modifiedAt FROM sync_ids WHERE tbl = 'exercise_sets' AND localId = 2"))
        assertEquals(5, long("SELECT modifiedAt FROM sync_ids WHERE tbl = 'exercises' AND localId = 1"))
        // A version of 0 is never "already applied": the next pull writes notes and RPE in.
        assertEquals(PullAction.UPDATE_LOCAL, pullAction(SyncId("workout_sessions", 1, "u", 0, dirty = false, remote = true), 5, false))
    }

    @Test
    fun `nothing is recorded while pulled rows are applied`() {
        exec("UPDATE sync_ids SET dirty = 0, remote = 1")
        exec("UPDATE sync_state SET applying = 1")
        exec("INSERT INTO workouts (id, name) VALUES (2, '推日')")
        exec("UPDATE exercises SET name = '杠铃深蹲（高杠）' WHERE id = 1")
        exec("DELETE FROM exercise_sets WHERE id = 2")
        assertEquals(0, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'workouts' AND localId = 2"))
        assertEquals(0, long("SELECT COUNT(*) FROM sync_ids WHERE dirty = 1"))
        assertEquals(0, long("SELECT COUNT(*) FROM sync_tombstones"))
        // The deleted row's mapping goes anyway, so its id can't linger.
        assertEquals(0, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'exercise_sets' AND localId = 2"))
        exec("UPDATE sync_state SET applying = 0")
        exec("INSERT INTO workouts (id, name) VALUES (3, '拉日')")
        assertEquals(1, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'workouts' AND localId = 3"))
    }

    @Test
    fun `the open hook can run every time and clears a stuck applying flag`() {
        exec("UPDATE sync_state SET applying = 1")
        // The hook runs on the current schema: by then the later migrations have added their tables.
        com.gymlog.app.data.lianji.LianjiSchema.createTables.forEach(::exec)
        repeat(2) { SyncSchema.onOpen.forEach(::exec) }
        assertEquals(0, long("SELECT applying FROM sync_state WHERE id = 1"))
        assertEquals(3L * SyncTable.entries.size, long("SELECT COUNT(*) FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'sync_%'"))
    }

    @Test
    fun `migration creates the sync tables exactly as Room expects`() {
        val file = File("schemas/com.gymlog.app.data.GymLogDatabase/11.json")
        if (!file.exists()) return // written by the first build after the version bump
        val expected = schema(11).getValue("entities").jsonArray.map { it.jsonObject }
            .filter { it.getValue("tableName").jsonPrimitive.content.startsWith("sync_") }
            .flatMap { o ->
                val table = o.getValue("tableName").jsonPrimitive.content
                listOf(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)) +
                    (o["indices"]?.jsonArray?.map {
                        it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)
                    } ?: emptyList())
            }
        assertEquals(expected.toSet(), SyncSchema.createTables.toSet())
        assertNotEquals(0, expected.size)
    }
}
