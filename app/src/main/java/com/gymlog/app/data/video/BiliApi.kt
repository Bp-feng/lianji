package com.gymlog.app.data.video

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * B站's web API, the way its own web player calls it: video info, the DASH stream URLs (signed with
 * [BiliWbi]), and QR sign-in. Unofficial and undocumented by B站; the community's notes are in
 * bilibili-API-collect. Blocking: call from Dispatchers.IO.
 */
class BiliApi(private val store: BiliStore) {

    class BiliError(val code: Int, message: String) : Exception(message)

    data class Account(val loggedIn: Boolean, val name: String = "", val vip: Boolean = false)
    data class Page(val cid: Long, val title: String, val durationSec: Int)
    data class Info(val bvid: String, val title: String, val owner: String, val pages: List<Page>)

    /** One video or audio stream; [urls] is the main URL then the backups. */
    data class Track(val id: Int, val codecId: Int, val width: Int, val height: Int, val bandwidth: Long, val urls: List<String>)

    /** [available]: this account may play it (the others need signing in or 大会员). */
    data class Quality(val qn: Int, val label: String, val available: Boolean)

    data class Streams(val qualities: List<Quality>, val video: List<Track>, val audio: List<Track>) {
        /** The stream for [qn], AVC first since every phone decodes it in hardware, then HEVC, then AV1. */
        fun videoFor(qn: Int): Track? = video.filter { it.id == qn }.minByOrNull { CODEC_ORDER.indexOf(it.codecId).let { i -> if (i < 0) 9 else i } }
        fun bestAudio(): Track? = audio.maxByOrNull { it.bandwidth }

        /** The best quality up to 1080P that this account can play, else the best there is. */
        fun defaultQn(): Int? {
            val ids = video.map { it.id }.distinct()
            return ids.filter { it <= 80 }.maxOrNull() ?: ids.maxOrNull()
        }
    }

    data class QrCode(val url: String, val key: String)

    sealed interface QrState {
        data object Waiting : QrState
        data object Scanned : QrState
        data object Expired : QrState
        data object Done : QrState
        data class Failed(val message: String) : QrState
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile private var mixinKey: String? = null
    @Volatile private var mixinDay: LocalDate? = null

    // ---- account ----

    /** Who is signed in; also refreshes the signing keys, which nav hands out signed in or not. */
    fun account(): Account {
        val data = get("https://api.bilibili.com/x/web-interface/nav", allowCodes = setOf(-101))
        data["wbi_img"]?.jsonObject?.let { img ->
            mixinKey = BiliWbi.mixinKey(
                BiliWbi.keyOf(img.str("img_url")),
                BiliWbi.keyOf(img.str("sub_url")),
            )
            mixinDay = LocalDate.now()
        }
        val loggedIn = data["isLogin"]?.jsonPrimitive?.contentOrNull == "true"
        if (!loggedIn) return Account(false)
        return Account(true, data.str("uname"), (data["vipStatus"]?.jsonPrimitive?.intOrNull ?: 0) == 1)
    }

    fun qrCode(): QrCode {
        val data = get("https://passport.bilibili.com/x/passport-login/web/qrcode/generate")
        return QrCode(data.str("url"), data.str("qrcode_key"))
    }

    fun pollQr(key: String): QrState {
        val r = request("https://passport.bilibili.com/x/passport-login/web/qrcode/poll?qrcode_key=" + BiliWbi.encode(key))
        val data = envelope(r.body)
        return when (val code = data["code"]?.jsonPrimitive?.intOrNull) {
            86101 -> QrState.Waiting
            86090 -> QrState.Scanned
            86038 -> QrState.Expired
            0 -> {
                val cookies = r.cookies.toMutableMap()
                // The same cookies come back in data.url's query, in case a proxy dropped Set-Cookie.
                data.str("url").substringAfter('?', "").split('&').forEach { pair ->
                    val k = pair.substringBefore('=')
                    if (k in BiliStore.ACCOUNT_COOKIES && k !in cookies) cookies[k] = pair.substringAfter('=')
                }
                if (cookies["SESSDATA"].isNullOrEmpty()) return QrState.Failed("no SESSDATA")
                store.update { map ->
                    cookies.filterKeys { it in BiliStore.ACCOUNT_COOKIES }.forEach { (k, v) -> map[k] = v }
                    data.str("refresh_token").takeIf { it.isNotEmpty() }?.let { map[REFRESH_TOKEN] = it }
                }
                QrState.Done
            }
            else -> QrState.Failed(data.str("message").ifEmpty { "code $code" })
        }
    }

    /** Ends the session at B站 too (so the cookies stop working anywhere), then forgets them. */
    fun signOut() {
        val csrf = store.cookies()["bili_jct"]
        try {
            if (csrf != null) request("https://passport.bilibili.com/login/exit/v2", form = "biliCSRF=" + BiliWbi.encode(csrf))
        } finally {
            store.forgetAccount()
            store.update { it.remove(REFRESH_TOKEN) }
        }
    }

    // ---- videos ----

    fun info(bvid: String): Info {
        val data = get("https://api.bilibili.com/x/web-interface/view?bvid=" + BiliWbi.encode(bvid))
        val pages = data["pages"]?.jsonArray.orEmpty().map { p ->
            val o = p.jsonObject
            Page(o.long("cid"), o.str("part"), o.int("duration"))
        }
        return Info(data.str("bvid").ifEmpty { bvid }, data.str("title"), data["owner"]?.jsonObject?.str("name").orEmpty(), pages)
    }

    /** Every DASH stream this account may play, up to 8K (qn 127 asks for the best). */
    fun streams(bvid: String, cid: Long): Streams {
        val data = wbiGet(
            "https://api.bilibili.com/x/player/wbi/playurl",
            linkedMapOf("bvid" to bvid, "cid" to cid.toString(), "qn" to "127", "fnval" to "4048", "fnver" to "0", "fourk" to "1"),
        )
        val dash = data["dash"]?.jsonObject ?: throw BiliError(-1, "no DASH streams")
        val video = dash["video"]?.jsonArray.orEmpty().map { track(it.jsonObject) }
        val audio = dash["audio"]?.jsonArray.orEmpty().map { track(it.jsonObject) }
        val ids = video.map { it.id }.toSet()
        val accept = data["accept_quality"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.intOrNull }
        val labels = data["accept_description"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
        val qualities = accept.mapIndexed { i, qn -> Quality(qn, labels.getOrElse(i) { qn.toString() }, qn in ids) }
        return Streams(qualities, video, audio)
    }

    /** A b23.tv link's target, following at most a few redirects. */
    fun resolveShort(url: String): VideoRef? {
        var current = url
        repeat(4) {
            val conn = open(current).apply { instanceFollowRedirects = false }
            try {
                val location = conn.getHeaderField("Location")
                if (conn.responseCode !in 300..399 || location == null) return VideoLinks.parse(current)
                current = URL(URL(current), location).toString()
                VideoLinks.parse(current)?.let { if (it !is VideoRef.BiliShort) return it }
            } finally {
                conn.disconnect()
            }
        }
        return VideoLinks.parse(current)?.takeIf { it !is VideoRef.BiliShort }
    }

    // ---- plumbing ----

    private fun track(o: JsonObject) = Track(
        id = o.int("id"),
        codecId = o.int("codecid"),
        width = o.int("width"),
        height = o.int("height"),
        bandwidth = o.long("bandwidth"),
        urls = listOf(o.str("base_url").ifEmpty { o.str("baseUrl") }) +
            (o["backup_url"] ?: o["backupUrl"])?.let { it as? JsonArray }.orEmpty().map { it.jsonPrimitive.content },
    )

    private fun wbiGet(url: String, params: Map<String, String>): JsonObject {
        if (mixinKey == null || mixinDay != LocalDate.now()) account()
        repeat(2) { attempt ->
            val key = mixinKey ?: throw BiliError(-1, "no signing key")
            val data = try {
                get(url + "?" + BiliWbi.sign(params, key, System.currentTimeMillis() / 1000))
            } catch (e: BiliError) {
                // -352: risk control, usually stale keys. Fetch them again once.
                if (e.code == -352 && attempt == 0) { account(); return@repeat }
                throw e
            }
            if (data.containsKey("v_voucher") && attempt == 0) { account(); return@repeat }
            return data
        }
        throw BiliError(-352, "B站 refused the request (risk control)")
    }

    /** The `data` of a JSON reply whose `code` is 0 (or in [allowCodes]). */
    private fun get(url: String, allowCodes: Set<Int> = emptySet()): JsonObject = envelope(request(url).body, allowCodes)

    private fun envelope(body: String, allowCodes: Set<Int> = emptySet()): JsonObject {
        val root = try {
            json.parseToJsonElement(body).jsonObject
        } catch (e: Exception) {
            throw BiliError(-1, "not JSON: ${body.take(120)}")
        }
        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
        if (code != 0 && code !in allowCodes) throw BiliError(code, root.str("message").ifEmpty { "code $code" })
        return (root["data"] as? JsonObject) ?: JsonObject(emptyMap())
    }

    private class Reply(val body: String, val cookies: Map<String, String>)

    private fun request(url: String, form: String? = null): Reply {
        ensureDeviceCookies()
        val conn = open(url)
        try {
            if (form != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val cookies = conn.headerFields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value }
                .associate { c -> c.substringBefore('=').trim() to c.substringAfter('=').substringBefore(';').trim() }
            if (code >= 400) throw BiliError(-code, "HTTP $code")
            return Reply(body, cookies)
        } catch (e: IOException) {
            throw BiliError(-1, "network: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", REFERER)
            setRequestProperty("Accept", "application/json, text/plain, */*")
            val cookies = store.cookies().filterKeys { it != REFRESH_TOKEN }
            if (cookies.isNotEmpty()) setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
        }

    /** B站 wants the browser cookies buvid3/buvid4 before it hands out streams; it issues them itself. */
    private fun ensureDeviceCookies() {
        if (store.cookies().containsKey("buvid3")) return
        val conn = open("https://api.bilibili.com/x/frontend/finger/spi")
        try {
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject ?: return
            store.update { map ->
                data.str("b_3").takeIf { it.isNotEmpty() }?.let { map["buvid3"] = it }
                data.str("b_4").takeIf { it.isNotEmpty() }?.let { map["buvid4"] = it }
            }
        } catch (_: Exception) {
            // Without them some requests still work; try again next time.
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        @Volatile private var shared: BiliApi? = null

        /** One for the whole app, so the signing keys are fetched once a day rather than per screen. */
        fun shared(context: android.content.Context): BiliApi =
            shared ?: synchronized(this) { shared ?: BiliApi(BiliStore(context.applicationContext)).also { shared = it } }

        /** A desktop browser's, since this is the web API; the stream CDN checks it with [REFERER]. */
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val REFERER = "https://www.bilibili.com/"
        private const val REFRESH_TOKEN = "refresh_token"
        private val CODEC_ORDER = listOf(7, 12, 13)

        fun codecName(id: Int) = when (id) { 7 -> "AVC"; 12 -> "HEVC"; 13 -> "AV1"; else -> "codec $id" }

        private fun JsonObject.str(k: String) = (this[k] as? JsonElement)?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }.orEmpty()
        private fun JsonObject.int(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull ?: 0
        private fun JsonObject.long(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.longOrNull ?: 0L
    }
}
