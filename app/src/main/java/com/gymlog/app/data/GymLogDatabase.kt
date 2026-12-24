package com.gymlog.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gymlog.app.data.backup.BackupDao
import com.gymlog.app.data.food.MyFood
import com.gymlog.app.data.food.MyFoodDao
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.LianjiDao
import com.gymlog.app.data.lianji.LianjiSchema
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.lianji.Profile
import com.gymlog.app.data.progression.ExerciseProgression
import com.gymlog.app.data.progression.ExerciseProgressionDao
import com.gymlog.app.data.sync.DataSpace
import com.gymlog.app.data.sync.dataSpace
import com.gymlog.app.data.sync.SyncDao
import com.gymlog.app.data.sync.SyncId
import com.gymlog.app.data.sync.SyncSchema
import com.gymlog.app.data.sync.SyncState
import com.gymlog.app.data.sync.SyncTombstone
import com.gymlog.app.data.warmup.WarmupDao
import com.gymlog.app.data.warmup.WarmupSet
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.data.video.ExerciseVideoDao

/** Bump together with a new entry in [GymLogDatabase.ALL_MIGRATIONS]. */
const val DATABASE_VERSION = 18

@Database(
    entities = [
        Exercise::class,
        Workout::class,
        WorkoutExercise::class,
        WorkoutSession::class,
        ExerciseSet::class,
        SyncId::class,
        SyncTombstone::class,
        SyncState::class,
        MealItem::class,
        CoachNote::class,
        BodyLog::class,
        Profile::class,
        ExerciseVideo::class,
        MyFood::class,
        ExerciseProgression::class,
        WarmupSet::class,
    ],
    version = DATABASE_VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class GymLogDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun backupDao(): BackupDao
    abstract fun syncDao(): SyncDao
    abstract fun lianjiDao(): LianjiDao
    abstract fun videoDao(): ExerciseVideoDao
    abstract fun myFoodDao(): MyFoodDao
    abstract fun progressionDao(): ExerciseProgressionDao
    abstract fun warmupDao(): WarmupDao

    internal lateinit var storageName: String
        private set
    internal var isRestore: Boolean = false
        private set

    companion object {
        // Old screens and background work keep their original DAO until disposed.
        private val databases = mutableMapOf<String, GymLogDatabase>()

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE exercise_sets SET status = 'EASY' WHERE status = 'COMPLETED'")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN cardioFixedDimension TEXT")
                db.execSQL("ALTER TABLE exercises ADD COLUMN fixedValue INTEGER")
                db.execSQL("ALTER TABLE exercises ADD COLUMN level INTEGER")
                db.execSQL("ALTER TABLE exercises ADD COLUMN distanceDisplayKm INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN weightIncrementKg REAL NOT NULL DEFAULT 2.5")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN restSeconds INTEGER")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN libraryId TEXT")
            }
        }

        // Cardio details per set, and cardio targets in plans.
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercise_sets ADD COLUMN speedKmh REAL")
                db.execSQL("ALTER TABLE exercise_sets ADD COLUMN inclinePct REAL")
                db.execSQL("ALTER TABLE exercise_sets ADD COLUMN avgHr INTEGER")
                db.execSQL("ALTER TABLE exercise_sets ADD COLUMN kcal INTEGER")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN targetSpeedKmh REAL")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN targetInclinePct REAL")
            }
        }

        // Cloud sync: ids and change tracking beside the existing tables (see SyncSchema).
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                SyncSchema.migration10to11.forEach(db::execSQL)
            }
        }

        // Per-set RPE and a session's notes and RPE, all shared with 练迹.
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercise_sets ADD COLUMN rpe REAL")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN notes TEXT")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN rpe REAL")
                SyncSchema.refetchSessionsAndSets.forEach(db::execSQL)
            }
        }

        // 练迹's food, body log, profile and weekly reviews, synced to the phone (see LianjiSchema).
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                LianjiSchema.migration12to13.forEach(db::execSQL)
            }
        }

        // A session's 练迹 title and where it was logged (app or web), pulled again from the cloud.
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                SyncSchema.migration13to14.forEach(db::execSQL)
            }
        }

        // Follow-along videos for exercises (YouTube, B站); on this phone only.
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ExerciseVideo.migration14to15.forEach(db::execSQL)
            }
        }

        // The user's own foods in the food library; on this phone and in the backup file.
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MyFood.migration15to16.forEach(db::execSQL)
            }
        }

        // Each exercise's own progression rule (Progression.kt); on this phone and in the backup file.
        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ExerciseProgression.migration16to17.forEach(db::execSQL)
            }
        }

        // Warm-up sets, kept apart from the sets so nothing counts them (Warmups.kt); on this phone and in the backup file.
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                WarmupSet.migration17to18.forEach(db::execSQL)
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rename tables
                db.execSQL("ALTER TABLE workout_templates RENAME TO workouts")
                db.execSQL("ALTER TABLE workout_template_exercises RENAME TO workout_exercises")

                // Rename columns
                db.execSQL("ALTER TABLE workout_exercises RENAME COLUMN templateId TO workoutId")
                db.execSQL("ALTER TABLE workout_sessions RENAME COLUMN templateId TO workoutId")

                // Recreate indices with new names (SQLite doesn't support ALTER INDEX)
                db.execSQL("DROP INDEX IF EXISTS index_workout_template_exercises_templateId")
                db.execSQL("DROP INDEX IF EXISTS index_workout_template_exercises_exerciseId")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_exercises_workoutId ON workout_exercises(workoutId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_exercises_exerciseId ON workout_exercises(exerciseId)")
                db.execSQL("DROP INDEX IF EXISTS index_workout_sessions_templateId")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_sessions_workoutId ON workout_sessions(workoutId)")
            }
        }

        // Every version bump needs its own Migration here. There is deliberately no
        // fallbackToDestructiveMigration: a missing migration must crash (and be fixed in an
        // update) rather than silently wipe the user's whole training history.
        internal val ALL_MIGRATIONS = arrayOf(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18)

        fun getDatabase(context: Context) = forSpace(context, context.dataSpace())

        internal fun forSpace(context: Context, space: DataSpace): GymLogDatabase = synchronized(this) {
            databases.getOrPut(space.databaseName) {
                Room.databaseBuilder(
                    context.applicationContext,
                    GymLogDatabase::class.java,
                    space.databaseName
                ).addMigrations(*ALL_MIGRATIONS)
                    // Room doesn't create triggers: make sure the change-tracking ones exist (fresh installs too).
                    .addCallback(object : Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            SyncSchema.onOpen.forEach(db::execSQL)
                            db.execSQL(ExerciseVideo.DELETE_LINKS)
                        }
                    })
                    .build().also {
                        it.storageName = space.databaseName
                        it.isRestore = space.restored
                    }
            }
        }
    }
}
