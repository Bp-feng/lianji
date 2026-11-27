package com.gymlog.app.data.lianji

import com.gymlog.app.data.sync.SyncSchema
import com.gymlog.app.data.sync.SyncTable

/**
 * Database version 13: 练迹's food, body log, profile and weekly reviews. Plain statements so the
 * same list runs in the Room migration and in the JVM tests against a real SQLite. The CREATE
 * statements are exactly the ones Room generates for the entities (schemas/…/13.json, checked by
 * LianjiSchemaTest), or Room would reject the migrated database.
 */
object LianjiSchema {
    val createTables = listOf(
        "CREATE TABLE IF NOT EXISTS `meal_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, " +
            "`meal` TEXT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT, `qty` REAL NOT NULL, `kcal` REAL NOT NULL, `proteinG` REAL, " +
            "`carbsG` REAL, `fatG` REAL, `src` TEXT)",
        "CREATE INDEX IF NOT EXISTS `index_meal_items_date` ON `meal_items` (`date`)",
        "CREATE TABLE IF NOT EXISTS `coach_notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
            "`createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `body_logs` (`date` TEXT NOT NULL, `weightKg` REAL, `bodyFatPct` REAL, `waistCm` REAL, " +
            "`steps` INTEGER, `notes` TEXT, `modifiedAt` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, " +
            "PRIMARY KEY(`date`))",
        "CREATE TABLE IF NOT EXISTS `profile` (`id` INTEGER NOT NULL, `sex` TEXT, `age` INTEGER, `heightCm` REAL, `goal` TEXT, " +
            "`level` TEXT, `daysPerWeek` INTEGER, `activity` TEXT, `equipment` TEXT, `injuries` TEXT, `notes` TEXT, " +
            "`modifiedAt` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    )

    /** The tables, and change tracking for the two that sync through sync_ids. They start empty: the first sync fills them. */
    val migration12to13: List<String>
        get() = createTables + SyncSchema.triggersFor(listOf(SyncTable.MEALS, SyncTable.COACH_NOTES))
}
