package com.gymlog.app.data.sync

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The cloud identity of one local row, kept beside the app's own tables so none of them change.
 * [uid] is the row's id on the server; [dirty] means changed since it was last pushed; [remote]
 * means the server knows the row (pushed or pulled), so deleting it needs a tombstone.
 * Rows here are written by SQLite triggers ([SyncSchema]), not by app code.
 */
@Entity(
    tableName = "sync_ids",
    primaryKeys = ["tbl", "localId"],
    indices = [Index(value = ["uid"], unique = true), Index(value = ["dirty"])],
)
data class SyncId(
    val tbl: String,
    val localId: Long,
    val uid: String,
    val modifiedAt: Long,
    val dirty: Boolean,
    val remote: Boolean,
)

/** A deleted row the server still has; pushed as a soft delete, then removed. */
@Entity(tableName = "sync_tombstones", primaryKeys = ["tbl", "uid"])
data class SyncTombstone(val tbl: String, val uid: String, val deletedAt: Long)

/** One row. [applying] is set while pulled rows are written, so the triggers don't record them as local edits. */
@Entity(tableName = "sync_state")
data class SyncState(@PrimaryKey val id: Int = 1, val applying: Boolean = false)

/** A synced local table and its server table, parents before children. */
enum class SyncTable(val local: String, val server: String) {
    EXERCISES("exercises", "exercises"),
    PLANS("workouts", "plans"),
    PLAN_ITEMS("workout_exercises", "plan_items"),
    SESSIONS("workout_sessions", "sessions"),
    SETS("exercise_sets", "sets"),

    // 练迹's food and weekly reviews, since database version 13.
    MEALS("meal_items", "meal_items"),
    COACH_NOTES("coach_notes", "coach_notes");

    companion object {
        fun ofLocal(name: String): SyncTable? = entries.firstOrNull { it.local == name }

        /** The tables database version 11 started tracking. Later ones get their triggers in their own migration. */
        val V11 = listOf(EXERCISES, PLANS, PLAN_ITEMS, SESSIONS, SETS)
    }
}

/**
 * The SQL behind change tracking: the sync tables (as Room creates them), seeding, the backfill
 * for rows that existed before sync, and the triggers. Plain statements so the same list runs in
 * the Room migration, on every open, and in the JVM tests against a real SQLite.
 */
object SyncSchema {
    private const val NOW_MS = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"
    private const val NEW_UUID =
        "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || substr(lower(hex(randomblob(2))), 2)" +
            " || '-' || substr('89ab', abs(random()) % 4 + 1, 1) || substr(lower(hex(randomblob(2))), 2)" +
            " || '-' || lower(hex(randomblob(6)))"
    private const val NOT_APPLYING = "COALESCE((SELECT applying FROM sync_state WHERE id = 1), 0) = 0"

    val createTables = listOf(
        "CREATE TABLE IF NOT EXISTS `sync_ids` (`tbl` TEXT NOT NULL, `localId` INTEGER NOT NULL, `uid` TEXT NOT NULL, " +
            "`modifiedAt` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, `remote` INTEGER NOT NULL, PRIMARY KEY(`tbl`, `localId`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_ids_uid` ON `sync_ids` (`uid`)",
        "CREATE INDEX IF NOT EXISTS `index_sync_ids_dirty` ON `sync_ids` (`dirty`)",
        "CREATE TABLE IF NOT EXISTS `sync_tombstones` (`tbl` TEXT NOT NULL, `uid` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, " +
            "PRIMARY KEY(`tbl`, `uid`))",
        "CREATE TABLE IF NOT EXISTS `sync_state` (`id` INTEGER NOT NULL, `applying` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    )

    /** The one state row, and never left "applying" by a crash. */
    val seedState = listOf(
        "INSERT OR IGNORE INTO sync_state (id, applying) VALUES (1, 0)",
        "UPDATE sync_state SET applying = 0 WHERE id = 1",
    )

    /** Every existing row gets an id and is due for upload. */
    fun backfillFor(tables: List<SyncTable>): List<String> = tables.map { t ->
        "INSERT OR IGNORE INTO sync_ids (tbl, localId, uid, modifiedAt, dirty, remote) " +
            "SELECT '${t.local}', id, $NEW_UUID, $NOW_MS, 1, 0 FROM `${t.local}`"
    }

    // No OR IGNORE / OR REPLACE in the bodies: when a trigger runs for a foreign key action
    // (ON DELETE SET NULL / CASCADE), SQLite applies the action's own conflict policy instead,
    // so those clauses don't hold there. Each body checks before it writes.
    fun triggersFor(tables: List<SyncTable>): List<String> = tables.flatMap { t ->
        val n = t.local
        val mine = "tbl = '$n' AND localId"
        listOf(
            // A new row: a fresh id, due for upload. Pulled rows (applying) get their mapping from the sync code.
            "CREATE TRIGGER IF NOT EXISTS `sync_${n}_insert` AFTER INSERT ON `$n` WHEN $NOT_APPLYING BEGIN " +
                "DELETE FROM sync_ids WHERE $mine = NEW.id; " +
                "INSERT INTO sync_ids (tbl, localId, uid, modifiedAt, dirty, remote) " +
                "VALUES ('$n', NEW.id, $NEW_UUID, $NOW_MS, 1, 0); END",
            // A changed row keeps its id and is due for upload again.
            "CREATE TRIGGER IF NOT EXISTS `sync_${n}_update` AFTER UPDATE ON `$n` WHEN $NOT_APPLYING BEGIN " +
                "INSERT INTO sync_ids (tbl, localId, uid, modifiedAt, dirty, remote) " +
                "SELECT '$n', NEW.id, $NEW_UUID, $NOW_MS, 1, 0 WHERE NOT EXISTS (SELECT 1 FROM sync_ids WHERE $mine = NEW.id); " +
                "UPDATE sync_ids SET modifiedAt = $NOW_MS, dirty = 1 WHERE $mine = NEW.id; END",
            // A deleted row (also by cascade): a tombstone if the server has it, and its mapping goes.
            "CREATE TRIGGER IF NOT EXISTS `sync_${n}_delete` AFTER DELETE ON `$n` BEGIN " +
                "DELETE FROM sync_tombstones WHERE tbl = '$n' AND uid IN (SELECT uid FROM sync_ids WHERE $mine = OLD.id); " +
                "INSERT INTO sync_tombstones (tbl, uid, deletedAt) " +
                "SELECT '$n', uid, $NOW_MS FROM sync_ids WHERE $mine = OLD.id AND remote = 1 AND $NOT_APPLYING; " +
                "DELETE FROM sync_ids WHERE $mine = OLD.id; END",
        )
    }

    val triggers: List<String> get() = triggersFor(SyncTable.entries)

    // Version 11's tables only: a phone upgrading from 10 runs this before the later tables exist.
    val migration10to11: List<String> get() = createTables + seedState + backfillFor(SyncTable.V11) + triggersFor(SyncTable.V11)

    /**
     * Sessions and sets pulled before this device kept their notes / RPE: forget which version it
     * holds, so the next pull (from the start, see [SyncStore.columnsVersion]) writes those fields in
     * instead of skipping the rows as already applied. Rows with unsent local changes keep theirs.
     */
    val refetchSessionsAndSets = listOf(
        "UPDATE sync_ids SET modifiedAt = 0 WHERE tbl IN ('${SyncTable.SESSIONS.local}', '${SyncTable.SETS.local}') " +
            "AND remote = 1 AND dirty = 0",
    )

    /** Sessions gain 练迹's title and source; pull them again so the ones already here get them too. */
    val migration13to14 = listOf(
        "ALTER TABLE workout_sessions ADD COLUMN title TEXT",
        "ALTER TABLE workout_sessions ADD COLUMN source TEXT",
        "UPDATE sync_ids SET modifiedAt = 0 WHERE tbl = '${SyncTable.SESSIONS.local}' AND remote = 1 AND dirty = 0",
    )

    /** Safe to run on every open: creates whatever is missing (triggers on a fresh install). */
    val onOpen: List<String> get() = seedState + triggers
}
