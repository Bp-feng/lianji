package com.gymlog.app.data.video

import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ExerciseVideoTest {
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
