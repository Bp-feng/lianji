package com.gymlog.app.data.video

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import com.gymlog.app.data.Exercise
import kotlinx.coroutines.flow.Flow

/**
 * A follow-along video for an exercise. [owner] is "lib:<libraryId>" for an exercise from the
 * library, so the video shows wherever that exercise appears, or "ex:<exercise id>" for one the user
 * made. Kept on this phone only: not synced, not in the backup file (yet).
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

@Dao
interface ExerciseVideoDao {
    @Query("SELECT * FROM exercise_videos WHERE owner = :owner ORDER BY createdAt")
    fun forOwner(owner: String): Flow<List<ExerciseVideo>>

    /** Owners that have at least one video, for the video icons on the workout cards. */
    @Query("SELECT DISTINCT owner FROM exercise_videos")
    fun owners(): Flow<List<String>>

    @Insert suspend fun insert(video: ExerciseVideo): Long
    @Update suspend fun update(video: ExerciseVideo)
    @Delete suspend fun delete(video: ExerciseVideo)

    @Query("DELETE FROM exercise_videos WHERE owner = :owner")
    suspend fun deleteOwner(owner: String)
}
