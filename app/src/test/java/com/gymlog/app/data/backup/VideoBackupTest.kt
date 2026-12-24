package com.gymlog.app.data.backup

import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.data.video.VideoRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class VideoBackupTest {
    private val custom = VideoDto(
        "ex:2", ExerciseVideo.BILI, "BV14z42187Vd", page = 2, startSec = 12,
        loopStartSec = 17, loopEndSec = 30, title = "跟练", createdAt = 123,
    )
    private val library = VideoDto("lib:plank", ExerciseVideo.YOUTUBE, "UBMk30rjy0o", createdAt = 456)
    private val local = sampleBackupData().copy(videos = listOf(custom, library))

    private fun roundTrip(data: BackupData) = BackupCodec.decode(BackupCodec.encode(data, Instant.EPOCH, "test"))

    @Test
    fun `backup keeps the linked exercise page start and loop without restoring local video row ids`() {
        val restored = roundTrip(local)
        assertEquals(local.videos, restored.videos)
        val video = restored.videos!!.first().toVideo()
        assertEquals(0L, video.id)
        assertEquals(VideoRef.Bili("BV14z42187Vd", 2, 12), video.ref())
        assertEquals(17 to 30, video.loopStartSec to video.loopEndSec)
    }

    @Test
    fun `a legacy loop rounded to zero seconds cannot break a backup or modify the original`() {
        val legacy = custom.copy(loopEndSec = custom.loopStartSec)
        val restored = roundTrip(local.copy(videos = listOf(legacy.forExport(), custom.forExport())))
        assertEquals(listOf(custom.copy(loopStartSec = null, loopEndSec = null), custom), restored.videos)
        assertEquals(17, legacy.loopEndSec)
    }

    @Test
    fun `old files can borrow library links but never custom links even for the same number and name`() {
        val old = roundTrip(local.copy(videos = null))
        assertEquals(listOf(library), old.withLocalDefaults(local).videos)
        val v1 = BackupCodec.decode(javaClass.getResource("/backup-v1.json")!!.readText())
        assertEquals(listOf(library), v1.withLocalDefaults(local).videos)
        assertEquals(emptyList<VideoDto>(), roundTrip(local.copy(videos = emptyList())).withLocalDefaults(local).videos)
    }

    @Test
    fun `an imported link always belongs to the file even when a local id is reused`() {
        val replacement = custom.copy(title = "Other", videoId = "BV14z42187Ve")
        val file = local.copy(
            exercises = local.exercises.map { if (it.id == 2L) it.copy(name = "Different") else it },
            videos = listOf(replacement),
        )
        assertEquals(listOf(replacement), roundTrip(file).withLocalDefaults(local).videos)
        assertEquals(listOf(custom, library), local.videos)
    }

    @Test
    fun `invalid links and links to missing or noncustom rows are rejected before restore`() {
        for (invalid in listOf(
            custom.copy(owner = "ex:1"), custom.copy(owner = "ex:999"), custom.copy(owner = "ex:02"),
            custom.copy(owner = "lib:"), custom.copy(owner = "bad:2"), custom.copy(videoId = "not-a-BV"),
            custom.copy(platform = "other"), custom.copy(page = 0), custom.copy(startSec = -1),
            custom.copy(loopStartSec = null), custom.copy(loopEndSec = 17),
        )) {
            assertThrows(BackupException.Corrupt::class.java) { roundTrip(local.copy(videos = listOf(invalid))) }
        }
    }
}
