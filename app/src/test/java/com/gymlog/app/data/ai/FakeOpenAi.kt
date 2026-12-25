package com.gymlog.app.data.ai

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.Base64
import java.util.Collections
import java.util.concurrent.Executors

/**
 * OpenAI on this computer, as its documentation has it (https://developers.openai.com/siwc/token-sharing-open-source):
 * the sign-in for a user who says yes or no, tokens that run out, codes and refresh tokens that work once, the models and
 * the answers. What the app sends has to hold: anything it isn't meant to send fails here as it would there.
 */
internal class FakeOpenAi(port: Int = 0) : AutoCloseable {
    class Seen(val method: String, val path: String, val headers: Map<String, String>, val body: String) {
        val form: Map<String, String> get() = params(body)
        val json: JsonObject get() = Json.parseToJsonElement(body).jsonObject
    }

    /** One sign-in as the user left it in the browser. */
    private class Grant(val clientId: String, val redirect: String, val challenge: String, val nonce: String, val scopes: String, val user: String)

    val seen: MutableList<Seen> = Collections.synchronizedList(mutableListOf())
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0)
    val url = "http://127.0.0.1:${server.address.port}"

    /** Who is at the browser, and whether they let the app use their plan. */
    var user = "user-1"
    var allowsPlan = true

    /** The clock OpenAI goes by. */
    var now: Instant = Instant.now()

    /** The key the ID tokens are signed with; [known] are the ones it says are its own. */
    var signing: KeyPair = newKey()
    var known: Map<String, KeyPair> = mapOf("key-1" to signing)

    /** What to change in the next ID tokens' header and claims, to see them turned down. */
    var header = """{"alg":"RS256","kid":"key-1","typ":"JWT"}"""
    var claims: (Map<String, Any?>) -> Map<String, Any?> = { it }

    /** Answers instead of the usual, by path; null: as usual. */
    var instead: (Seen) -> Pair<Int, String>? = { null }

    /** The stream that answers a question. */
    var stream: String = answer("卧推", "110×3，", "很好。")
    var models = """{"models":[{"slug":"gpt-6.2-sol","display_name":"GPT-6.2 Sol","visibility":"list"},
        {"slug":"gpt-6.2-hidden","display_name":"Hidden","visibility":"hide"},
        {"slug":"gpt-6.2-luna","display_name":"GPT-6.2 Luna","visibility":"list"}]}"""

    private var made = 0
    private val clients = mutableMapOf<String, String>() // client ID → user
    private val codes = mutableMapOf<String, Grant>()
    private val access = mutableMapOf<String, Instant>() // → when it runs out
    private val refresh = mutableMapOf<String, Pair<String, String>>() // → client ID, scopes
    private val used = mutableSetOf<String>()

    init {
        server.createContext("/") { ex ->
            val s = Seen(
                ex.requestMethod, ex.requestURI.toString(),
                ex.requestHeaders.entries.associate { (k, v) -> k.lowercase() to v.joinToString(",") }, ex.requestBody.readBytes().toString(Charsets.UTF_8),
            )
            seen += s
            if (ex.requestURI.path != "/api/accounts/authorize") check(s.headers["user-agent"] == USER_AGENT) { "tells about the phone: ${s.headers["user-agent"]}" }
            synchronized(this) { reply(ex, s) }
        }
        server.executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        server.start()
    }

    override fun close() = server.stop(0)

    /** What was asked for so far, such as "POST /v1/responses". */
    fun paths(): List<String> = synchronized(seen) { seen.map { "${it.method} ${it.path}" } }

    /** Makes every token given out so far worth nothing, as when the user cuts the app off in ChatGPT. */
    fun disconnect() = synchronized(this) {
        access.clear()
        refresh.clear()
    }

    /** Only the access tokens: they have run out on OpenAI's side. */
    fun runOut() = synchronized(this) { access.clear() }

    fun hasRefresh(token: String?) = synchronized(this) { token in refresh }

    /** As if OpenAI had never given out any client ID. */
    fun forgetClients() = synchronized(this) { clients.clear() }

    /** The user signs in at [page] and agrees (or not): the address the browser is sent on to. */
    fun browse(page: String, agree: Boolean = true): String = synchronized(this) {
        check(page.startsWith("$url/api/accounts/authorize?")) { page }
        val q = params(page.substringAfter('?'))
        val first = q["client_id"] == "dynamic_agent_client"
        for ((k, v) in mapOf("response_type" to "code", "code_challenge_method" to "S256", "resource" to RESOURCE, "scope" to SCOPES)) check(q[k] == v) { "$k: ${q[k]}" }
        for (k in listOf("state", "nonce", "code_challenge", "ext_agent_host_id")) check(!q[k].isNullOrBlank()) { k }
        check(Regex("http://127\\.0\\.0\\.1:\\d+/auth/callback").matches(q.getValue("redirect_uri"))) { q["redirect_uri"]!! }
        check((q["agent_name_hint"] == "Lianji") == first) { "the name goes along the first time only" }
        if (!agree) return "${q["redirect_uri"]}?error=access_denied&error_description=no&state=${q["state"]}"
        val client = if (first) "oaiapp_${++made}".also { clients[it] = user } else q.getValue("client_id").also { check(it in clients) { "unknown client" } }
        val scopes = if (allowsPlan) SCOPES else "openid profile email offline_access"
        val code = "code-${++made}"
        codes[code] = Grant(client, q.getValue("redirect_uri"), q.getValue("code_challenge"), q.getValue("nonce"), scopes, user)
        "${q["redirect_uri"]}?code=$code&scope=${enc(scopes)}&state=${q["state"]}" + if (first) "&client_id=$client" else ""
    }

    private fun reply(ex: HttpExchange, s: Seen) {
        val (status, body) = instead(s) ?: when (s.path) {
            "/.well-known/jwks.json" -> 200 to """{"keys":[${known.entries.joinToString { (id, k) -> jwk(id, k) }}]}"""
            "/.well-known/openid-configuration" -> 200 to """{"issuer":"https://auth.openai.com","revocation_endpoint":"$url/api/accounts/oauth/revoke"}"""
            "/api/accounts/oauth/token" -> token(s.form)
            "/api/accounts/oauth/revoke" -> s.form.let {
                check(it["token_type_hint"] == "refresh_token" && it["client_id"] == (refresh[it["token"]]?.first ?: it["client_id"])) { "revoke: $it" }
                refresh.remove(it["token"])
                200 to ""
            }
            "/v1/models", "/v1/responses" -> when {
                (access[s.headers["authorization"]?.removePrefix("Bearer ")] ?: Instant.MIN) <= now -> 401 to """{"detail":"Unauthorized"}"""
                s.path == "/v1/models" -> 200 to models
                else -> 200 to stream
            }
            else -> 404 to "{}"
        }
        val streams = status == 200 && s.path == "/v1/responses"
        ex.responseHeaders.add("Content-Type", if (streams) "text/event-stream" else "application/json")
        if (status == 302) ex.responseHeaders.add("Location", body)
        val b = body.toByteArray()
        ex.sendResponseHeaders(status, if (b.isEmpty()) -1 else b.size.toLong())
        ex.responseBody.use { it.write(b) }
    }

    private fun token(f: Map<String, String>): Pair<Int, String> {
        if (f["resource"] != RESOURCE) return 400 to """{"error":"invalid_target"}"""
        if (f["client_id"] !in clients) return 401 to """{"error":"invalid_client"}"""
        val (client, scopes) = when (f["grant_type"]) {
            "authorization_code" -> {
                val g = codes.remove(f["code"]) ?: return 400 to """{"error":"invalid_grant"}""" // works once
                if (g.clientId != f["client_id"] || g.redirect != f["redirect_uri"] || g.challenge != ChatGptAuth.challenge(f["code_verifier"].orEmpty())) {
                    return 400 to """{"error":"invalid_grant"}"""
                }
                return 200 to tokens(g.clientId, g.scopes, idToken(g))
            }
            "refresh_token" -> {
                val old = f["refresh_token"].orEmpty()
                if (old in used) return 400 to """{"error":{"code":"refresh_token_reused","message":"used before"}}"""
                val r = refresh.remove(old)?.takeIf { it.first == f["client_id"] } ?: return 400 to """{"error":"invalid_grant"}"""
                used += old
                r
            }
            else -> return 400 to """{"error":"unsupported_grant_type"}"""
        }
        return 200 to tokens(client, scopes, null)
    }

    private fun tokens(client: String, scopes: String, id: String?): String {
        val a = "access-${++made}".also { access[it] = now.plusSeconds(3600) }
        val r = "refresh-$made".also { refresh[it] = client to scopes }
        return """{"access_token":"$a","refresh_token":"$r","token_type":"Bearer","expires_in":3600,"scope":"$scopes","earliest_refresh_at":${now.plusSeconds(3000).epochSecond}""" +
            (if (id != null) ""","id_token":"$id"""" else "") + "}"
    }

    private fun idToken(g: Grant): String {
        val all = claims(
            mapOf(
                "iss" to "https://auth.openai.com", "aud" to listOf(g.clientId), "azp" to null, "sub" to "sub-${g.user}", "email" to "${g.user}@example.com",
                "nonce" to g.nonce, "iat" to now.epochSecond, "exp" to now.plusSeconds(3600).epochSecond,
            ),
        )
        fun json(v: Any?): String = when (v) {
            is String -> "\"$v\""
            is List<*> -> v.joinToString(",", "[", "]") { json(it) }
            else -> v.toString()
        }
        val head = b64(header.toByteArray())
        val body = b64(all.filterValues { it != null }.entries.joinToString(",", "{", "}") { (k, v) -> "\"$k\":${json(v)}" }.toByteArray())
        val sig = Signature.getInstance("SHA256withRSA").run { initSign(signing.private); update("$head.$body".toByteArray()); sign() }
        return "$head.$body.${b64(sig)}"
    }

    companion object {
        private const val RESOURCE = "https://api.openai.com/v1"
        private const val SCOPES = "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"

        fun newKey(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

        private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        private fun jwk(id: String, k: KeyPair) = (k.public as RSAPublicKey).let {
            """{"kty":"RSA","use":"sig","alg":"RS256","kid":"$id","n":"${b64(it.modulus.toByteArray())}","e":"${b64(it.publicExponent.toByteArray())}"}"""
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        fun params(s: String): Map<String, String> =
            s.split('&').filter { it.isNotEmpty() }.associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

        fun event(json: String) = "event: x\ndata: $json\n\n"
        fun words(vararg w: String, output: Int = 1) = w.joinToString("") {
            event("""{"type":"response.output_text.delta","item_id":"msg_1","output_index":$output,"content_index":0,"delta":"$it","sequence_number":4}""")
        }

        /** A whole answer: the model thinks first, then says [w]. */
        fun answer(vararg w: String) = event("""{"type":"response.created","response":{"id":"resp_1","status":"in_progress","error":null}}""") +
            event("""{"type":"response.output_item.added","output_index":0,"item":{"type":"reasoning","summary":[]}}""") + words(*w) +
            event("""{"type":"response.output_text.done","output_index":1,"content_index":0,"text":"${w.joinToString("")}"}""") + COMPLETED

        val COMPLETED = event("""{"type":"response.completed","response":{"id":"resp_1","status":"completed","error":null,"incomplete_details":null}}""")
    }
}
