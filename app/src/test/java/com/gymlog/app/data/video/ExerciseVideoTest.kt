package com.gymlog.app.data.video

import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.sync.SyncSchema
import com.gymlog.app.data.sync.SyncTable
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.sql.DriverManager

class ExerciseVideoTest {
    @Test
    fun `a pending save cannot follow a deleted or reused local id`() = runBlocking {
        var current: String? = "original"
        var writes = 0L
        val dao = object : ExerciseVideoDao() {
            override suspend fun customUid(owner: String) = current
            override suspend fun insert(video: ExerciseVideo): Long = ++writes
            override fun targets() = error("unused")
            override fun owners() = error("unused")
            override fun forOwner(owner: String) = error("unused")
            override suspend fun update(video: ExerciseVideo) = error("unused")
            override suspend fun delete(video: ExerciseVideo) = error("unused")
        }
        val video = ExerciseVideo.from("ex:7", VideoRef.YouTube("UBMk30rjy0o"), "title")
        assertEquals(1L, dao.add(video, "original"))
        current = null
        assertNull(dao.add(video, "original"))
        assertNull(dao.add(video, null))
        current = "replacement"
        assertNull(dao.add(video, "original"))
        assertEquals(2L, dao.add(video.copy(owner = "lib:squat"), null))
        assertEquals(3L, dao.add(video, "replacement"))
    }

    @Test
    fun `local and pulled deletions remove only the affected videos in the same transaction`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { st ->
                fun rows() = st.executeQuery("SELECT owner FROM exercise_videos ORDER BY id").use { rs ->
                    buildList { while (rs.next()) add(rs.getString(1)) }
                }
                st.execute("CREATE TABLE exercises(id INTEGER PRIMARY KEY)")
                val schema = SyncSchema.createTables + SyncSchema.seedState + SyncSchema.triggersFor(listOf(SyncTable.EXERCISES))
                (schema + ExerciseVideo.migration14to15).forEach { st.execute(it) }
                st.execute("INSERT INTO exercises VALUES (1), (10)")
                for (owner in listOf("ex:1", "ex:10", "lib:squat")) {
                    st.execute("INSERT INTO exercise_videos(owner,platform,videoId,createdAt) VALUES ('$owner','youtube','UBMk30rjy0o',0)")
                }
                repeat(2) { st.execute(ExerciseVideo.DELETE_LINKS) }
                val original = listOf("ex:1", "ex:10", "lib:squat")
                assertEquals(original, rows())
                db.autoCommit = false
                st.execute("DELETE FROM exercises WHERE id=1")
                assertEquals(original.drop(1), rows())
                db.rollback()
                assertEquals(original, rows())
                st.execute("UPDATE sync_ids SET remote=1")
                st.execute("UPDATE sync_state SET applying=1")
                st.execute("DELETE FROM exercises WHERE id=1")
                st.execute("UPDATE sync_state SET applying=0")
                st.execute("INSERT INTO exercises VALUES (1)")
                assertEquals(original.drop(1), rows())
                assertEquals(0, st.executeQuery("SELECT count(*) FROM sync_tombstones").use { it.next(); it.getInt(1) })
                db.rollback()
            }
        }
    }

    @Test
    fun `library exercises share their videos, own exercises keep theirs`() {
        assertEquals("lib:barbell-squat", ExerciseVideo.ownerOf(Exercise(id = 7, name = "杠铃深蹲", type = ExerciseType.WEIGHT, libraryId = "barbell-squat")))
        assertEquals("ex:7", ExerciseVideo.ownerOf(Exercise(id = 7, name = "我的动作", type = ExerciseType.WEIGHT)))
    }

    @Test
    fun `a saved video plays from where it was saved`() {
        val bili = ExerciseVideo.from("ex:1", VideoRef.Bili("BV14z42187Vd", 2, 30), "t")
        assertEquals(ExerciseVideo.BILI, bili.platform)
        assertEquals(VideoRef.Bili("BV14z42187Vd", 2, 30), bili.ref())
        val yt = ExerciseVideo.from("ex:1", VideoRef.YouTube("UBMk30rjy0o", 5), "t")
        assertEquals(VideoRef.YouTube("UBMk30rjy0o", 5), yt.ref())
    }

    /** The migration must create the table exactly as Room expects it, or the app crashes on upgrade. */
    @Test
    fun `the migration matches room's schema for version 15`() {
        val schema = File("schemas/com.gymlog.app.data.GymLogDatabase/15.json").takeIf { it.exists() }
            ?: File("app/schemas/com.gymlog.app.data.GymLogDatabase/15.json")
        val db = Json.parseToJsonElement(schema.readText()).jsonObject["database"]!!.jsonObject
        val table = db["entities"]!!.jsonArray.map { it.jsonObject }.first { it["tableName"]!!.jsonPrimitive.content == "exercise_videos" }
        val create = table["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "exercise_videos")
        assertEquals(create.replace("CREATE TABLE IF NOT EXISTS", "CREATE TABLE IF NOT EXISTS"), ExerciseVideo.migration14to15[0])
        val index = table["indices"]!!.jsonArray.first().jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "exercise_videos")
        assertEquals(index, ExerciseVideo.migration14to15[1])
    }
}
