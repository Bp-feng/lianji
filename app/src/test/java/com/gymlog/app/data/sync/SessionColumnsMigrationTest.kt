package com.gymlog.app.data.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Database version 13 -> 14 against a real SQLite: a version 13 database built from Room's exported
 * schema, with sessions, migrated with [SyncSchema.migration13to14]. The sessions table must then be
 * what Room expects for version 14, the old rows kept, and the synced ones marked to be pulled again.
 */
class SessionColumnsMigrationTest {
    private lateinit var conn: Connection

    private fun exec(sql: String, c: Connection = conn) {
        c.createStatement().use { it.execute(sql) }
    }

    private fun rows(c: Connection, sql: String): List<String> = c.createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            val n = rs.metaData.columnCount
            buildList { while (rs.next()) add((1..n).joinToString("|") { rs.getString(it) ?: "null" }) }
        }
    }

    private fun entities(version: Int): List<JsonObject> =
        Json.parseToJsonElement(File("schemas/com.gymlog.app.data.GymLogDatabase/$version.json").readText())
            .jsonObject.getValue("database").jsonObject.getValue("entities").jsonArray.map { it.jsonObject }

    private fun JsonObject.str(k: String) = getValue(k).jsonPrimitive.content

    private fun build(version: Int, c: Connection) {
        entities(version).forEach { e ->
            exec(e.str("createSql").replace("\${TABLE_NAME}", e.str("tableName")), c)
            e["indices"]?.jsonArray?.forEach { i -> exec(i.jsonObject.str("createSql").replace("\${TABLE_NAME}", e.str("tableName")), c) }
        }
    }

    private fun columns(c: Connection, table: String) = rows(c, "SELECT name, type, \"notnull\", dflt_value, pk FROM pragma_table_info('$table')")

    @Before
    fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        build(13, conn)
        (SyncSchema.seedState + SyncSchema.triggersFor(SyncTable.entries)).forEach(::exec)
        exec("INSERT INTO workout_sessions (id, workoutId, date, status, startedAt, completedAt, notes, rpe) VALUES (1, NULL, '2026-11-26', 'COMPLETED', 1, 2, '腿', 8)")
        exec("INSERT INTO workout_sessions (id, workoutId, date, status, startedAt) VALUES (2, NULL, '2026-11-27', 'COMPLETED', 3)")
        exec("INSERT INTO workout_sessions (id, workoutId, date, status, startedAt) VALUES (3, NULL, '2026-11-28', 'COMPLETED', 4)")
        // 1 came from the cloud and is unchanged, 2 came from the cloud and was edited here, 3 is new here.
        exec("UPDATE sync_ids SET remote = 1, dirty = 0, modifiedAt = 50 WHERE tbl = 'workout_sessions' AND localId = 1")
        exec("UPDATE sync_ids SET remote = 1, dirty = 1, modifiedAt = 60 WHERE tbl = 'workout_sessions' AND localId = 2")
        exec("UPDATE sync_ids SET modifiedAt = 70 WHERE tbl = 'workout_sessions' AND localId = 3")
    }

    @After
    fun tearDown() = conn.close()

    @Test
    fun `sessions get title and source, as Room expects for version 14`() {
        SyncSchema.migration13to14.forEach(::exec)
        val expected = DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            build(14, c)
            columns(c, "workout_sessions")
        }
        assertEquals(expected, columns(conn, "workout_sessions"))
        assertEquals(
            listOf("1|2026-11-26|腿|8.0|null|null", "2|2026-11-27|null|null|null|null", "3|2026-11-28|null|null|null|null"),
            rows(conn, "SELECT id, date, notes, rpe, title, source FROM workout_sessions ORDER BY id"),
        )
    }

    @Test
    fun `only the unchanged synced sessions are pulled again`() {
        SyncSchema.migration13to14.forEach(::exec)
        // modifiedAt 0 makes the next pull overwrite the row with the cloud's, now with title and source.
        assertEquals(
            listOf("1|0|0", "2|60|1", "3|70|1"),
            rows(conn, "SELECT localId, modifiedAt, dirty FROM sync_ids WHERE tbl = 'workout_sessions' ORDER BY localId"),
        )
    }
}
