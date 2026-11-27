package com.gymlog.app.data.lianji

import com.gymlog.app.data.sync.SyncSchema
import com.gymlog.app.data.sync.SyncTable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Database version 12 -> 13 against a real SQLite: a version 12 database built from Room's exported
 * schema, with data, migrated with [LianjiSchema.migration12to13]. The result must match what Room
 * expects for version 13 (its exported schema), or Room refuses to open the upgraded database.
 */
class LianjiSchemaTest {
    private lateinit var conn: Connection

    private fun exec(sql: String, c: Connection = conn) {
        c.createStatement().use { it.execute(sql) }
    }

    private fun long(sql: String): Long = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getLong(1) }
    }

    private fun rows(c: Connection, sql: String): List<String> = c.createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            val n = rs.metaData.columnCount
            buildList { while (rs.next()) add((1..n).joinToString("|") { rs.getString(it) ?: "null" }) }
        }
    }

    private fun schema(version: Int) =
        Json.parseToJsonElement(File("schemas/com.gymlog.app.data.GymLogDatabase/$version.json").readText())
            .jsonObject.getValue("database").jsonObject

    private fun entities(version: Int): List<JsonObject> = schema(version).getValue("entities").jsonArray.map { it.jsonObject }
    private fun JsonObject.str(k: String) = getValue(k).jsonPrimitive.content
    private fun JsonObject.createSql() = str("createSql").replace("\${TABLE_NAME}", str("tableName"))

    private fun build(version: Int, c: Connection) {
        exec("PRAGMA foreign_keys = ON", c) // as Room does
        entities(version).forEach { e ->
            exec(e.createSql(), c)
            e["indices"]?.jsonArray?.forEach { i -> exec(i.jsonObject.str("createSql").replace("\${TABLE_NAME}", e.str("tableName")), c) }
        }
    }

    /** Columns as SQLite reports them: name, type, not null, default, primary key position. */
    private fun columns(c: Connection, table: String) = rows(c, "SELECT name, type, \"notnull\", dflt_value, pk FROM pragma_table_info('$table')")

    private fun indices(c: Connection, table: String) = rows(
        c,
        "SELECT il.name, il.\"unique\", group_concat(ii.name) FROM pragma_index_list('$table') il, pragma_index_info(il.name) ii " +
            "WHERE il.origin = 'c' GROUP BY il.name ORDER BY il.name",
    )

    private fun tables(c: Connection) = rows(
        c, "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
    )

    @Before
    fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        build(12, conn)
        // A version 12 phone: change tracking on its tables, and some history.
        (SyncSchema.seedState + SyncSchema.triggersFor(SyncTable.V11)).forEach(::exec)
        exec("INSERT INTO exercises (id, name, type, distanceDisplayKm, weightIncrementKg) VALUES (1, '杠铃深蹲', 'WEIGHT', 0, 2.5)")
        exec("INSERT INTO workouts (id, name) VALUES (1, '腿日')")
        exec("INSERT INTO workout_exercises (id, workoutId, exerciseId, targetSets, sortOrder) VALUES (1, 1, 1, 4, 0)")
        exec("INSERT INTO workout_sessions (id, workoutId, date, status, startedAt, notes, rpe) VALUES (1, 1, '2026-11-25', 'COMPLETED', 0, '好', 8)")
        exec("INSERT INTO exercise_sets (id, sessionId, exerciseId, setNumber, status, rpe) VALUES (1, 1, 1, 1, 'EASY', 8), (2, 1, 1, 2, 'HARD', 9)")
        LianjiSchema.migration12to13.forEach(::exec)
        SyncSchema.onOpen.forEach(::exec) // what Room's open callback runs afterwards
    }

    @After
    fun tearDown() = conn.close()

    @Test
    fun `the new tables are created exactly as Room generates them`() {
        val want = entities(13).filter { it.str("tableName") in setOf("meal_items", "coach_notes", "body_logs", "profile") }
        assertEquals(4, want.size)
        val created = LianjiSchema.createTables.filter { it.startsWith("CREATE TABLE") }
        want.forEach { e -> assertTrue("${e.str("tableName")}: ${e.createSql()}", e.createSql() in created) }
    }

    @Test
    fun `the migrated database is the version 13 schema`() {
        val fresh = DriverManager.getConnection("jdbc:sqlite::memory:")
        fresh.use {
            build(13, it)
            assertEquals(tables(it), tables(conn))
            for (t in tables(it)) {
                assertEquals("columns of $t", columns(it, t), columns(conn, t))
                assertEquals("indices of $t", indices(it, t), indices(conn, t))
            }
        }
    }

    @Test
    fun `existing data survives the migration`() {
        assertEquals(1, long("SELECT COUNT(*) FROM workout_sessions WHERE notes = '好' AND rpe = 8"))
        assertEquals(2, long("SELECT COUNT(*) FROM exercise_sets"))
        assertEquals(6, long("SELECT COUNT(*) FROM sync_ids")) // one per row, nothing new
        listOf("meal_items", "coach_notes", "body_logs", "profile").forEach { assertEquals(it, 0, long("SELECT COUNT(*) FROM $it")) }
    }

    @Test
    fun `food and reviews are tracked like workouts`() {
        exec("INSERT INTO meal_items (id, date, meal, name, qty, kcal) VALUES (1, '2026-11-27', '午餐', '牛肉面', 1, 550)")
        exec("INSERT INTO coach_notes (id, text, createdAt) VALUES (1, '点评', 0)")
        assertEquals(1, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'meal_items' AND localId = 1 AND dirty = 1 AND remote = 0"))
        assertEquals(1, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'coach_notes' AND localId = 1 AND dirty = 1"))

        exec("UPDATE sync_ids SET dirty = 0, remote = 1, modifiedAt = 1 WHERE tbl = 'meal_items'")
        exec("UPDATE meal_items SET qty = 2 WHERE id = 1")
        assertEquals(1, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'meal_items' AND dirty = 1 AND modifiedAt > 1"))

        exec("DELETE FROM meal_items WHERE id = 1")
        assertEquals(1, long("SELECT COUNT(*) FROM sync_tombstones WHERE tbl = 'meal_items'"))
        assertEquals(0, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'meal_items'"))

        // Rows written by a pull (applying) are not recorded as local edits.
        exec("UPDATE sync_state SET applying = 1")
        exec("INSERT INTO meal_items (id, date, meal, name, qty, kcal) VALUES (2, '2026-11-27', '晚餐', '米饭', 1, 174)")
        exec("UPDATE sync_state SET applying = 0")
        assertEquals(0, long("SELECT COUNT(*) FROM sync_ids WHERE tbl = 'meal_items' AND localId = 2"))
    }

    @Test
    fun `body logs and the profile carry their own state, without sync_ids`() {
        exec("INSERT INTO body_logs (date, weightKg, modifiedAt, dirty, deleted) VALUES ('2026-11-27', 81.2, 5, 1, 0)")
        exec("INSERT INTO profile (id, sex, age, modifiedAt, dirty) VALUES (1, '男', 27, 5, 0)")
        assertEquals(6, long("SELECT COUNT(*) FROM sync_ids"))
    }

    @Test
    fun `a phone upgrading from version 10 tracks only the tables that exist then`() {
        val sql = SyncSchema.migration10to11.joinToString("\n")
        assertFalse(sql.contains("meal_items"))
        assertFalse(sql.contains("coach_notes"))
        val fresh = DriverManager.getConnection("jdbc:sqlite::memory:")
        fresh.use {
            build(10, it)
            SyncSchema.migration10to11.forEach { s -> exec(s, it) }
        }
    }

    @Test
    fun `a fresh install gets its triggers on open`() {
        val fresh = DriverManager.getConnection("jdbc:sqlite::memory:")
        fresh.use {
            build(13, it)
            SyncSchema.onOpen.forEach { s -> exec(s, it) }
            exec("INSERT INTO meal_items (date, meal, name, qty, kcal) VALUES ('2026-11-27', '早餐', '燕麦', 1, 150)", it)
            assertEquals(listOf("meal_items|1"), rows(it, "SELECT tbl, dirty FROM sync_ids"))
        }
    }
}
