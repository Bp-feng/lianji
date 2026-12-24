package com.gymlog.app.data.backup

import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.data.video.VideoLinks
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.DateTimeException
import java.time.Instant

object BackupCodec {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true // write every field so the file is self-describing
        ignoreUnknownKeys = true // additive fields from a newer app still import
    }

    fun encode(data: BackupData, exportedAt: Instant, appVersion: String): String =
        json.encodeToString(BackupFile.serializer(), data.toFile(exportedAt, appVersion))

    /** Parses and fully validates [text] before anything touches the database. */
    fun decode(text: String): BackupData {
        val root = try {
            // Some Windows editors prepend a byte order mark when re-saving.
            json.parseToJsonElement(text.removePrefix("\uFEFF"))
        } catch (_: SerializationException) {
            throw BackupException.NotABackup()
        }
        val version = ((root as? JsonObject)?.get("formatVersion") as? JsonPrimitive)?.intOrNull
            ?: throw BackupException.NotABackup()
        if (version < 1) throw BackupException.NotABackup()
        if (version > BACKUP_FORMAT_VERSION) throw BackupException.NewerVersion(version)

        val data = try {
            json.decodeFromJsonElement(BackupFile.serializer(), root).toData()
        } catch (e: SerializationException) {
            throw BackupException.Corrupt(e.message ?: "unreadable")
        } catch (e: IllegalArgumentException) {
            throw BackupException.Corrupt(e.message ?: "unreadable")
        } catch (e: DateTimeException) {
            throw BackupException.Corrupt(e.message ?: "bad date")
        }
        validate(data)
        return data
    }

    private fun validate(d: BackupData) {
        fun unique(table: String, ids: List<Long>) {
            if (ids.size != ids.toSet().size) throw BackupException.Corrupt("duplicate id in $table")
            // Room treats 0 as "generate an id", which would silently renumber rows.
            if (ids.any { it <= 0 }) throw BackupException.Corrupt("non-positive id in $table")
        }
        unique("exercises", d.exercises.map { it.id })
        unique("workouts", d.workouts.map { it.id })
        unique("workoutExercises", d.workoutExercises.map { it.id })
        unique("sessions", d.sessions.map { it.id })
        unique("sets", d.sets.map { it.id })
        d.warmups?.let { unique("warmups", it.map { w -> w.id }) }
        d.lianji?.let { l ->
            unique("meals", l.meals.map { it.id })
            unique("coachNotes", l.coachNotes.map { it.id })
            if (l.bodyLogs.size != l.bodyLogs.map { it.date }.toSet().size) throw BackupException.Corrupt("two body logs for one day")
        }

        val exercises = d.exercises.map { it.id }.toSet()
        val workouts = d.workouts.map { it.id }.toSet()
        val sessions = d.sessions.map { it.id }.toSet()
        fun require(ok: Boolean, what: String) {
            if (!ok) throw BackupException.Corrupt(what)
        }
        d.exercises.forEach {
            // Exercise.displayName() needs the fixed distance/time for fixed-dimension cardio.
            require(it.cardioFixedDimension == null || it.fixedValue != null, "exercise ${it.id} -> fixed cardio without a value")
        }
        d.videos?.let { videos ->
            val customOwners = d.exercises.filter { it.libraryId == null }.mapTo(mutableSetOf()) { ExerciseVideo.ownerOf(it) }
            videos.forEach { v ->
                val library = v.owner.startsWith("lib:") && v.owner.removePrefix("lib:").isNotBlank()
                require(library || v.owner in customOwners, "video -> missing custom exercise")
                require(VideoLinks.validId(v.platform, v.videoId), "invalid video id or platform")
                require(v.page >= 1 && v.startSec >= 0, "invalid video position")
                require(v.validLoop(), "invalid video loop")
            }
        }
        // The app assumes at most one workout in progress (getInProgressSession).
        require(d.sessions.count { it.status == SessionStatus.IN_PROGRESS } <= 1, "more than one workout in progress")
        d.workoutExercises.forEach {
            require(it.workoutId in workouts, "workout exercise ${it.id} -> missing workout ${it.workoutId}")
            require(it.exerciseId in exercises, "workout exercise ${it.id} -> missing exercise ${it.exerciseId}")
        }
        d.sessions.forEach {
            require(it.workoutId == null || it.workoutId in workouts, "session ${it.id} -> missing workout ${it.workoutId}")
        }
        d.sets.forEach {
            require(it.sessionId in sessions, "set ${it.id} -> missing session ${it.sessionId}")
            require(it.exerciseId in exercises, "set ${it.id} -> missing exercise ${it.exerciseId}")
        }
        d.progression?.forEach {
            require(it.exerciseId in exercises, "progression rule -> missing exercise ${it.exerciseId}")
        }
        d.warmups?.forEach {
            require(it.sessionId in sessions, "warm-up ${it.id} -> missing session ${it.sessionId}")
            require(it.exerciseId in exercises, "warm-up ${it.id} -> missing exercise ${it.exerciseId}")
        }
        d.progression?.let { rules ->
            require(rules.size == rules.map { it.exerciseId }.toSet().size, "two progression rules for one exercise")
        }
    }
}
