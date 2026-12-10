package com.gymlog.app.data.video

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/** A link turned into a video to save: B站 short links followed, and a title to list it by. */
object VideoTitles {
    data class Found(val ref: VideoRef, val title: String)

    /** Blocking: call from Dispatchers.IO. Null when the text holds no YouTube or B站 video. */
    fun resolve(text: String, bili: BiliApi): Found? {
        val parsed = VideoLinks.parse(text) ?: return null
        val ref = if (parsed is VideoRef.BiliShort) bili.resolveShort(parsed.url) ?: return null else parsed
        val title = try {
            when (ref) {
                is VideoRef.YouTube -> youTubeTitle(ref.id)
                is VideoRef.Bili -> {
                    val info = bili.info(ref.bvid)
                    val part = info.pages.getOrNull(ref.page - 1)
                    info.title + if (info.pages.size > 1 && part != null) " · P${ref.page} ${part.title}" else ""
                }
                is VideoRef.BiliShort -> ""
            }
        } catch (_: Exception) {
            ""
        }
        return Found(ref, title)
    }

    /** From YouTube's oEmbed endpoint, which needs no key. */
    private fun youTubeTitle(id: String): String {
        val url = "https://www.youtube.com/oembed?format=json&url=" + BiliWbi.encode("https://www.youtube.com/watch?v=$id")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        return try {
            if (conn.responseCode != 200) return ""
            val obj = Json.parseToJsonElement(conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }).jsonObject
            val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
            val author = obj["author_name"]?.jsonPrimitive?.content.orEmpty()
            if (author.isNotEmpty()) "$title — $author" else title
        } finally {
            conn.disconnect()
        }
    }
}
