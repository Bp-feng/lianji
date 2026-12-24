package com.gymlog.app.data.ai

import com.gymlog.app.data.ai.CoachApi.CoachError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.time.Instant
import java.util.Base64

/**
 * What lets the app ask on the user's ChatGPT plan: [access] goes with each question and runs out at [expiresAt] (after
 * an hour); [refresh] then gets the next pair, once each, from [renewFrom] on. [scopes]: what the user allowed.
 */
internal data class ChatGptTokens(
    val access: String,
    val refresh: String?,
    val expiresAt: Instant,
    val renewFrom: Instant? = null,
    val scopes: Set<String> = emptySet(),
) {
    /** Whether the user let the app use their plan, and didn't only say who they are. */
    val planUse: Boolean get() = ChatGptAuth.PLAN_SCOPE in scopes

    fun toJson(): String = buildJsonObject {
        put("access", access)
        put("refresh", refresh)
        put("expires", expiresAt.epochSecond)
        put("renew_from", renewFrom?.epochSecond)
        put("scopes", scopes.joinToString(" "))
    }.toString()

    companion object {
        fun of(json: String): ChatGptTokens? {
            val o = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull() ?: return null
            return ChatGptTokens(
                access = o.text("access") ?: return null,
                refresh = o.text("refresh"),
                expiresAt = Instant.ofEpochSecond(o.number("expires") ?: return null),
                renewFrom = o.number("renew_from")?.let(Instant::ofEpochSecond),
                scopes = o.text("scopes").orEmpty().split(' ').filter { it.isNotEmpty() }.toSet(),
            )
        }
    }
}

/**
 * "Sign in with ChatGPT" for open-source apps on the user's own device, as OpenAI lays it down
 * (https://developers.openai.com/siwc/token-sharing-open-source): OAuth with PKCE, in the phone's browser, which comes
 * back to an address on this phone. The app holds no secret of its own: OpenAI gives it a client ID at the first
 * sign-in. The user's password never comes near it. This is only the protocol, what goes where and what is believed of
 * the answers; [ChatGptAccount] keeps the outcome. Blocking: call from Dispatchers.IO. Every failure is a CoachError.
 */
internal class ChatGptAuth(private val site: String = SITE, private val now: () -> Instant = Instant::now) {
    /** One go at signing in: what the browser takes along and has to bring back, and what shows, when the code is exchanged, that this app began it. */
    class Attempt(
        /** The client ID from an earlier sign-in; null to be given one. */
        val clientId: String?,
        /** Where the browser comes back to. */
        val redirectUri: String,
        val state: String = random(),
        val nonce: String = random(),
        val verifier: String = random(),
    )

    /** What the browser came back with. */
    sealed interface Callback {
        /** [code] gets the tokens; [clientId] is this app's with that account, from now on. */
        data class Yes(val code: String, val clientId: String) : Callback

        /** "access_denied" when the user declined; else something went wrong at OpenAI's end. */
        data class No(val error: String) : Callback
    }

    /** Whose tokens they are: [subject] is OpenAI's lasting name for the account. */
    data class Who(val subject: String, val email: String?)

    /**
     * The page to open. [hostId] stands for this installation. [email] is that of the account signed in before, to have it
     * picked already. [askAgain] has the permissions shown again: the use of the plan was left out last time.
     */
    fun authorizeUrl(a: Attempt, hostId: String, email: String? = null, askAgain: Boolean = false): String =
        "$site/api/accounts/authorize?" + form(
            "client_id" to (a.clientId ?: NEW_CLIENT),
            "agent_name_hint" to APP_NAME.takeIf { a.clientId == null },
            "ext_agent_host_id" to hostId,
            "response_type" to "code",
            "redirect_uri" to a.redirectUri,
            "scope" to SCOPES,
            "resource" to RESOURCE,
            "state" to a.state,
            "nonce" to a.nonce,
            "code_challenge" to challenge(a.verifier),
            "code_challenge_method" to "S256",
            "login_hint" to email?.takeIf { a.clientId != null },
            "prompt" to "consent".takeIf { askAgain },
        )

    /**
     * Reads the address the browser came back to ([query]: what follows its "?"). Null when it doesn't belong to [a]:
     * any page or app can call that address, so without the right state it is as if nothing had come.
     */
    fun readCallback(a: Attempt, query: String): Callback? {
        val sent = query.split('&').filter { it.isNotEmpty() }.map { p ->
            runCatching { decode(p.substringBefore('=')) to decode(p.substringAfter('=', "")) }.getOrElse { return null }
        }.groupBy({ it.first }, { it.second })
        val state = sent["state"]?.singleOrNull() ?: return null
        if (!MessageDigest.isEqual(state.toByteArray(), a.state.toByteArray())) return null
        sent["error"]?.let { return Callback.No(it.first()) }
        val code = sent["code"]?.singleOrNull()?.takeIf { it.isNotBlank() } ?: return Callback.No("no code")
        val given = sent["client_id"]?.let { it.singleOrNull() ?: return Callback.No("several client IDs") }
        val clientId = when {
            // The first sign-in is only complete with the client ID that OpenAI made for it.
            a.clientId == null -> given?.takeIf { CLIENT_ID.matches(it) && it != NEW_CLIENT } ?: return Callback.No("no client ID")
            given == null || given == a.clientId -> a.clientId
            else -> return Callback.No("another client ID")
        }
        return Callback.Yes(code, clientId)
    }

    /** The public keys OpenAI signs with, from its own list and never from an address in a token. */
    fun keys(): List<JsonObject> {
        val reply = request("$site/.well-known/jwks.json", null)
        return (reply.json["keys"] as? JsonArray ?: throw failed(reply)).mapNotNull { it as? JsonObject }
    }

    /**
     * Turns the code, good for one time, into tokens and says whose they are, going by OpenAI's [keys]. Fails with
     * "chatgpt_not_signed_in" when OpenAI doesn't take the code or what it answers doesn't hold, and as [failed] says.
     */
    fun exchange(a: Attempt, yes: Callback.Yes, keys: List<JsonObject>): Pair<ChatGptTokens, Who> {
        val reply = post(
            "$site$TOKEN_PATH",
            "grant_type" to "authorization_code",
            "client_id" to yes.clientId,
            "code" to yes.code,
            "code_verifier" to a.verifier,
            "redirect_uri" to a.redirectUri,
            "resource" to RESOURCE,
        )
        if (!reply.ok) throw failed(reply).let { if (it.code == "upstream_error" && reply.status < 500) notSignedIn(reply.said) else it }
        val tokens = tokens(reply, SCOPES.split(' ').toSet(), null) ?: throw notSignedIn("no access token")
        return tokens to verify(reply.json.text("id_token") ?: throw notSignedIn("no ID token"), keys, yes.clientId, a.nonce)
    }

    /** The next tokens after [old]. Fails with "chatgpt_signed_out" (or [CLIENT_GONE]) when OpenAI won't renew them any more: then only a new sign-in helps. */
    fun refresh(clientId: String, old: ChatGptTokens): ChatGptTokens {
        val reply = post(
            "$site$TOKEN_PATH",
            "grant_type" to "refresh_token",
            "client_id" to clientId,
            "refresh_token" to (old.refresh ?: throw CoachError("chatgpt_signed_out", "no refresh token", LABEL)),
            "resource" to RESOURCE,
        )
        if (!reply.ok) throw if (reply.error in OVER) CoachError("chatgpt_signed_out", reply.said, LABEL) else failed(reply)
        return tokens(reply, old.scopes, old.refresh) ?: throw failed(reply)
    }

    /** Ends the sign-in at OpenAI's end too, so its tokens are worth nothing any more. False when that isn't certain. */
    fun revoke(clientId: String, refresh: String): Boolean {
        repeat(2) { i ->
            if (i > 0) Thread.sleep(1000)
            try {
                val at = request("$site/.well-known/openid-configuration", null).takeIf { it.ok }?.json?.text("revocation_endpoint")
                if (at != null) {
                    if (!at.startsWith("$site/")) return false
                    val reply = post(at, "token" to refresh, "token_type_hint" to "refresh_token", "client_id" to clientId)
                    if (reply.ok) return true
                    if (reply.status < 500) return false
                }
            } catch (_: CoachError) {
            }
        }
        return false
    }

    /** The tokens in [reply]; what it leaves out is as it was: [scopes], [refresh]. Null when there is no access token in it. */
    private fun tokens(reply: Reply, scopes: Set<String>, refresh: String?): ChatGptTokens? {
        val o = reply.json
        return ChatGptTokens(
            access = o.text("access_token") ?: return null,
            refresh = o.text("refresh_token") ?: refresh,
            expiresAt = now().plusSeconds(o.number("expires_in") ?: 3600),
            renewFrom = o["earliest_refresh_at"]?.let(::time),
            scopes = o.text("scope")?.split(' ')?.filter { it.isNotEmpty() }?.toSet() ?: scopes,
        )
    }

    /** Who [idToken] says has signed in, once it is certain that OpenAI wrote it, for this app and for this sign-in. */
    private fun verify(idToken: String, keys: List<JsonObject>, clientId: String, nonce: String): Who {
        val parts = idToken.split('.')
        if (parts.size != 3) throw notSignedIn("not an ID token")
        val header = part(parts[0])
        if (header.text("alg") != "RS256") throw notSignedIn("signed in another way")
        val key = keys.firstOrNull {
            it.text("kid") != null && it.text("kid") == header.text("kid") && it.text("kty") == "RSA" &&
                it.text("use") in setOf(null, "sig") && it.text("alg") in setOf(null, "RS256")
        } ?: throw notSignedIn("unknown key")
        val signed = runCatching {
            fun number(k: String) = BigInteger(1, BASE64.decode(key.text(k)))
            Signature.getInstance("SHA256withRSA").run {
                initVerify(KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(number("n"), number("e"))))
                update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII))
                verify(BASE64.decode(parts[2]))
            }
        }.getOrDefault(false)
        if (!signed) throw notSignedIn("signature")
        val claims = part(parts[1])
        val audience = when (val aud = claims["aud"]) {
            is JsonArray -> aud.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            else -> listOfNotNull(claims.text("aud"))
        }
        val party = claims.text("azp")
        val expires = claims.number("exp")
        when {
            claims.text("iss") != SITE -> throw notSignedIn("issuer")
            clientId !in audience || (audience.size > 1 && party == null) || (party != null && party != clientId) -> throw notSignedIn("audience")
            claims.text("nonce") != nonce -> throw notSignedIn("nonce")
            claims.number("iat") == null || expires == null -> throw notSignedIn("times")
            // Just made, and run out already: the phone's clock is far ahead.
            Instant.ofEpochSecond(expires).plusSeconds(5) <= now() -> throw CoachError("chatgpt_clock", "expired at $expires", LABEL)
        }
        return Who(claims.text("sub") ?: throw notSignedIn("no subject"), claims.text("email"))
    }

    private class Reply(val status: Int, body: String) {
        val json: JsonObject = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())
        val ok get() = status in 200..299

        /** What went wrong, as {"error":"invalid_grant"} or {"error":{"code":"…"}}. */
        val error: String? = json.text("error") ?: (json["error"] as? JsonObject)?.text("code")
        val said get() = "$status: $error"
    }

    private fun post(url: String, vararg fields: Pair<String, String?>) = request(url, form(*fields))

    /** A GET, or a POST of [form]. "unreachable" when nothing was sent, "network" when no answer came. */
    private fun request(url: String, form: String?): Reply {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            // A code or token goes to the address it is meant for and nowhere else.
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json")
            try {
                if (form == null) {
                    conn.connect()
                } else {
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    conn.outputStream.use { it.write(form.toByteArray()) }
                }
            } catch (e: IOException) {
                throw CoachError("unreachable", e.message, LABEL)
            }
            val status = conn.responseCode
            return Reply(status, if (status in 200..299) conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } else conn.errorText())
        } catch (e: IOException) {
            throw CoachError("network", e.message, LABEL)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val SITE = "https://auth.openai.com"
        private const val TOKEN_PATH = "/api/accounts/oauth/token"
        private const val RESOURCE = "https://api.openai.com/v1"
        internal const val PLAN_SCOPE = "chatgpt.tokens.use.direct"
        private const val SCOPES = "openid profile email offline_access resource.invoke $PLAN_SCOPE"

        /** Stands in for a client ID at the first sign-in, and is never this app's own. */
        private const val NEW_CLIENT = "dynamic_agent_client"
        private val CLIENT_ID = Regex("[A-Za-z0-9_-]{1,200}")

        /** What the user sees on OpenAI's page and in ChatGPT's settings; the same in every language, as OpenAI asks. */
        private const val APP_NAME = "Lianji"

        /** The refresh token has run out, been used before or been taken back. */
        private val OVER = setOf(
            "invalid_grant", "invalid_refresh_token", "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused",
        )

        /** OpenAI doesn't know this app's client ID any more: the next sign-in has to be a first one. For [ChatGptAccount], not for the user. */
        internal const val CLIENT_GONE = "chatgpt_client_gone"
        private val LABEL = AiProvider.CHATGPT.label
        private val BASE64 = Base64.getUrlDecoder()

        private fun random(): String = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })
        internal fun challenge(verifier: String): String = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        private fun encode(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        private fun decode(s: String): String = URLDecoder.decode(s, "UTF-8")
        private fun form(vararg fields: Pair<String, String?>): String = fields.filter { it.second != null }
            .joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8").replace("+", "%20") }

        private fun part(s: String): JsonObject =
            runCatching { Json.parseToJsonElement(BASE64.decode(s).toString(Charsets.UTF_8)) as JsonObject }.getOrElse { throw notSignedIn("unreadable ID token") }

        /** A time as seconds or as ISO text. */
        private fun time(e: JsonElement): Instant? = (e as? JsonPrimitive)?.let { p ->
            p.longOrNull?.let(Instant::ofEpochSecond) ?: p.contentOrNull?.let { runCatching { Instant.parse(it) }.getOrNull() }
        }

        private fun notSignedIn(why: String) = CoachError("chatgpt_not_signed_in", why, LABEL)

        /** An answer that is no yes and says nothing about the code or token sent. 403: OpenAI doesn't serve the place the phone is in. */
        private fun failed(r: Reply): CoachError {
            val code = when {
                r.error == "invalid_client" -> CLIENT_GONE
                r.status == 403 -> "forbidden"
                r.status == 429 -> "rate_limited"
                else -> "upstream_error"
            }
            return CoachError(code, r.said, LABEL)
        }
    }
}

/** The string under [k], if there is one with something in it. */
internal fun JsonObject.text(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
private fun JsonObject.number(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
