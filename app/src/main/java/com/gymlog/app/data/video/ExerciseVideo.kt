package com.gymlog.app.data.video

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.gymlog.app.data.Exercise
import kotlinx.coroutines.flow.Flow

/**
 * A follow-along video for an exercise. [owner] is "lib:<libraryId>" for an exercise from the
 * library, so the video shows wherever that exercise appears, or "ex:<exercise id>" for one the user
 * made. Only an explicit JSON export includes links and playback settings. Never cloud-synced.
 */
@Entity(tableName = "exercise_videos", indices = [Index("owner")])
data class ExerciseVideo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val owner: String,
    /** [YOUTUBE] or [BILI]. */
    val platform: String,
    /** The YouTube video id, or the BV id. */
    val videoId: String,
    /** B站's part number, from 1. */
    @ColumnInfo(defaultValue = "1") val page: Int = 1,
    /** Where playing starts. */
    @ColumnInfo(defaultValue = "0") val startSec: Int = 0,
    /** A part to play over and over, if set. */
    val loopStartSec: Int? = null,
    val loopEndSec: Int? = null,
    @ColumnInfo(defaultValue = "''") val title: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun ref(): VideoRef = if (platform == YOUTUBE) VideoRef.YouTube(videoId, startSec) else VideoRef.Bili(videoId, page, startSec)

    companion object {
        const val YOUTUBE = "youtube"
        const val BILI = "bili"

        fun ownerOf(exercise: Exercise): String = exercise.libraryId?.let(::libraryOwner) ?: "ex:${exercise.id}"
        fun libraryOwner(libraryId: String) = "lib:$libraryId"

        // Covers both the UI and a deletion pulled from another device. Library videos belong
        // to the library entry, never to the local row. Installing the trigger changes no rows.
        const val DELETE_LINKS = "CREATE TRIGGER IF NOT EXISTS exercise_video_delete " +
            "AFTER DELETE ON exercises BEGIN DELETE FROM exercise_videos WHERE owner = 'ex:' || OLD.id; END"

        /** A record for [ref], which must be a YouTube or a resolved B站 link. */
        fun from(owner: String, ref: VideoRef, title: String): ExerciseVideo = when (ref) {
            is VideoRef.YouTube -> ExerciseVideo(owner = owner, platform = YOUTUBE, videoId = ref.id, startSec = ref.startSec, title = title)
            is VideoRef.Bili -> ExerciseVideo(owner = owner, platform = BILI, videoId = ref.bvid, page = ref.page, startSec = ref.startSec, title = title)
            is VideoRef.BiliShort -> error("resolve the short link first")
        }

        /** The table as Room creates it, for the 14 → 15 migration. */
        val migration14to15 = listOf(
            "CREATE TABLE IF NOT EXISTS `exercise_videos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `owner` TEXT NOT NULL, " +
                "`platform` TEXT NOT NULL, `videoId` TEXT NOT NULL, `page` INTEGER NOT NULL DEFAULT 1, " +
                "`startSec` INTEGER NOT NULL DEFAULT 0, `loopStartSec` INTEGER, `loopEndSec` INTEGER, " +
                "`title` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_exercise_videos_owner` ON `exercise_videos` (`owner`)",
        )
    }
}

/** A numeric exercise id may be reused on import. The row uid changes even if the name is identical. */
data class VideoTarget(@Embedded val exercise: Exercise, val uid: String)

@Dao
abstract class ExerciseVideoDao {
    @Query("SELECT * FROM exercise_videos WHERE owner = :owner ORDER BY createdAt")
    abstract fun forOwner(owner: String): Flow<List<ExerciseVideo>>

    /** Owners that have at least one video, for the video icons on the workout cards. */
    @Query("SELECT DISTINCT owner FROM exercise_videos")
    abstract fun owners(): Flow<List<String>>

    @Query("SELECT e.*, s.uid FROM exercises e JOIN sync_ids s ON s.tbl = 'exercises' AND s.localId = e.id ORDER BY e.name")
    abstract fun targets(): Flow<List<VideoTarget>>

    @Query("SELECT s.uid FROM exercises e JOIN sync_ids s ON s.tbl = 'exercises' AND s.localId = e.id " +
        "WHERE e.libraryId IS NULL AND 'ex:' || e.id = :owner")
    abstract suspend fun customUid(owner: String): String?

    @Insert protected abstract suspend fun insert(video: ExerciseVideo): Long
    @Update abstract suspend fun update(video: ExerciseVideo)
    @Delete abstract suspend fun delete(video: ExerciseVideo)

    /** A link can take time to resolve. Recheck its owner in the transaction that writes it. */
    @Transaction
    open suspend fun add(video: ExerciseVideo, expectedUid: String?): Long? {
        if (!video.owner.startsWith("lib:") && (expectedUid == null || customUid(video.owner) != expectedUid)) return null
        return insert(video)
    }
}
