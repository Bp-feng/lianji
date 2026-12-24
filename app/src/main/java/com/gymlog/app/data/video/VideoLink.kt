package com.gymlog.app.data.video

/** A follow-along video: where it lives and the second to start at. */
sealed interface VideoRef {
    val startSec: Int

    data class YouTube(val id: String, override val startSec: Int = 0) : VideoRef

    /** [page] counts from 1, as in B站's `?p=`. */
    data class Bili(val bvid: String, val page: Int = 1, override val startSec: Int = 0) : VideoRef

    /** A b23.tv short link from B站's share button; [BiliApi.resolveShort] turns it into a [Bili]. */
    data class BiliShort(val url: String) : VideoRef {
        override val startSec: Int get() = 0
    }
}

/** Reads a video out of a link, or out of the text an app's share button sends (title plus link). */
object VideoLinks {
    private val URL = Regex("""https?://[^\s，。；、】）)"'<>]+""")
    private val YT_ID = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val BV = Regex("""BV1[0-9A-Za-z]{9}""")

    internal fun validId(platform: String, id: String): Boolean = when (platform) {
        ExerciseVideo.YOUTUBE -> YT_ID.matches(id)
        ExerciseVideo.BILI -> BV.matches(id)
        else -> false
    }

    fun parse(text: String): VideoRef? {
        for (m in URL.findAll(text)) parseUrl(m.value)?.let { return it }
        // A bare BV id, typed or pasted without the link.
        return BV.find(text)?.let { VideoRef.Bili(it.value) }
    }

    private fun parseUrl(url: String): VideoRef? {
        val noScheme = url.substringAfter("://")
        val host = noScheme.substringBefore('/').substringBefore('?').substringBefore(':').lowercase()
        val path = noScheme.substringAfter('/', "").substringBefore('?').substringBefore('#')
        val query = query(url)
        val start = (query["t"] ?: query["start"])?.let(::parseTime) ?: 0
        return when {
            host == "youtu.be" -> path.substringBefore('/').takeIf { YT_ID.matches(it) }?.let { VideoRef.YouTube(it, start) }
            host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtube-nocookie.com" ||
                host.endsWith(".youtube-nocookie.com") -> {
                val parts = path.split('/')
                val id = when (parts.firstOrNull()) {
                    "watch" -> query["v"]
                    "shorts", "embed", "live", "v" -> parts.getOrNull(1)
                    else -> null
                }
                id?.takeIf { YT_ID.matches(it) }?.let { VideoRef.YouTube(it, start) }
            }
            host == "b23.tv" || host == "bili2233.cn" || host.endsWith(".b23.tv") ->
                if (path.isNotBlank()) VideoRef.BiliShort(url.substringBefore('#')) else null
            host == "bilibili.com" || host.endsWith(".bilibili.com") ->
                BV.find(path)?.let { bv ->
                    VideoRef.Bili(bv.value, query["p"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1, start)
                }
            else -> null
        }
    }

    private fun query(url: String): Map<String, String> =
        url.substringAfter('?', "").substringBefore('#').split('&').mapNotNull { pair ->
            val k = pair.substringBefore('=')
            if (k.isEmpty() || !pair.contains('=')) null else k to pair.substringAfter('=')
        }.toMap()

    /** "90", "90.5", "1m30s", "1h2m3s" → seconds; anything else → 0. */
    fun parseTime(t: String): Int {
        t.toDoubleOrNull()?.let { return it.toInt().coerceAtLeast(0) }
        val m = Regex("""^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?$""").matchEntire(t) ?: return 0
        val (h, min, s) = m.destructured
        return (h.toIntOrNull() ?: 0) * 3600 + (min.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)
    }

    /** The page to open in the platform's own app or a browser. */
    fun webUrl(ref: VideoRef): String = when (ref) {
        is VideoRef.YouTube -> "https://www.youtube.com/watch?v=${ref.id}" + if (ref.startSec > 0) "&t=${ref.startSec}s" else ""
        is VideoRef.Bili -> "https://www.bilibili.com/video/${ref.bvid}" +
            listOfNotNull(
                if (ref.page > 1) "p=${ref.page}" else null,
                if (ref.startSec > 0) "t=${ref.startSec}" else null,
            ).joinToString("&").let { if (it.isEmpty()) "" else "?$it" }
        is VideoRef.BiliShort -> ref.url
    }
}
