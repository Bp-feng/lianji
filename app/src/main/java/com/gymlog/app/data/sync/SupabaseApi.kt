package com.gymlog.app.data.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The Supabase project Fit syncs with. The publishable key is meant to ship in apps; row level security guards the data. */
object SyncConfig {
    const val URL = "https://<project-ref>.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_your-key"
}

/** A signed-in user's tokens. [expiresAt] is in epoch seconds. */
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val userId: String,
    val email: String,
)

/** Why a request failed, in terms the settings screen can explain. */
sealed class SyncError(message: String) : Exception(message) {
    class Offline(cause: Throwable) : SyncError("network: ${cause.message}")
    class WrongCredentials : SyncError("invalid login credentials")
    class EmailNotConfirmed : SyncError("email not confirmed")
    class WeakPassword : SyncError("weak password")
    class SignupDisabled : SyncError("signups disabled")
    class RateLimited : SyncError("rate limited")
    class SessionExpired : SyncError("session expired")
    class Server(val code: Int, body: String) : SyncError("HTTP $code: ${body.take(300)}")
}

/**
 * Supabase's REST endpoints (GoTrue for accounts, PostgREST for tables), over the platform's
 * HttpURLConnection so the app needs no HTTP library. Blocking: call from Dispatchers.IO.
 */
class SupabaseApi(
    private val baseUrl: String = SyncConfig.URL,
    private val apiKey: String = SyncConfig.PUBLISHABLE_KEY,
) {
    private val json = Json { ignoreUnknownKeys = true }

    data class Response(val code: Int, val body: String)

    fun request(method: String, path: String, body: String? = null, token: String? = null, prefer: String? = null): Response {
        val conn = try {
            (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("apikey", apiKey)
                setRequestProperty("Accept", "application/json")
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                if (prefer != null) setRequestProperty("Prefer", prefer)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
        } catch (e: IOException) {
            throw SyncError.Offline(e)
        }
        try {
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return Response(code, text)
        } catch (e: IOException) {
            throw SyncError.Offline(e)
        } finally {
            conn.disconnect()
        }
    }

    // --- accounts ---

    private fun authBody(email: String, password: String) = buildJsonObject {
        put("email", email.trim())
        put("password", password)
    }.toString()

    /** Null when the project asks for email confirmation first (the usual case): a mail is on its way. */
    fun signUp(email: String, password: String): AuthSession? {
        val r = request("POST", "/auth/v1/signup", authBody(email, password))
        if (r.code !in 200..299) throw authError(r)
        val o = json.parseToJsonElement(r.body).jsonObject
        return if (o["access_token"] != null) session(o) else null
    }

    fun signIn(email: String, password: String): AuthSession {
        val r = request("POST", "/auth/v1/token?grant_type=password", authBody(email, password))
        if (r.code !in 200..299) throw authError(r)
        return session(json.parseToJsonElement(r.body).jsonObject)
    }

    fun refresh(refreshToken: String): AuthSession {
        val r = request("POST", "/auth/v1/token?grant_type=refresh_token", buildJsonObject { put("refresh_token", refreshToken) }.toString())
        if (r.code in 400..499) throw SyncError.SessionExpired()
        if (r.code !in 200..299) throw SyncError.Server(r.code, r.body)
        return session(json.parseToJsonElement(r.body).jsonObject)
    }

    fun signOut(token: String) {
        // Best effort: the tokens are forgotten locally either way.
        runCatching { request("POST", "/auth/v1/logout", "{}", token) }
    }

    private fun session(o: JsonObject): AuthSession {
        fun str(e: JsonElement?) = (e as? JsonPrimitive)?.contentOrNull
        val user = o["user"] as? JsonObject
        val expiresIn = (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600
        val expiresAt = (o["expires_at"] as? JsonPrimitive)?.longOrNull ?: (System.currentTimeMillis() / 1000 + expiresIn)
        return AuthSession(
            accessToken = str(o["access_token"]) ?: throw SyncError.Server(200, "no access token"),
            refreshToken = str(o["refresh_token"]) ?: throw SyncError.Server(200, "no refresh token"),
            expiresAt = expiresAt,
            userId = str(user?.get("id")) ?: throw SyncError.Server(200, "no user id"),
            email = str(user?.get("email")) ?: "",
        )
    }

    private fun authError(r: Response): SyncError {
        val o = runCatching { json.parseToJsonElement(r.body).jsonObject }.getOrNull()
        fun str(k: String) = (o?.get(k) as? JsonPrimitive)?.contentOrNull ?: ""
        val code = str("error_code").ifEmpty { str("error") }
        val msg = (str("msg") + " " + str("error_description") + " " + str("message")).lowercase()
        return when {
            code == "invalid_credentials" || code == "invalid_grant" && msg.contains("invalid login") -> SyncError.WrongCredentials()
            code == "email_not_confirmed" || msg.contains("email not confirmed") -> SyncError.EmailNotConfirmed()
            code == "weak_password" || msg.contains("password should") -> SyncError.WeakPassword()
            code == "signup_disabled" || msg.contains("signups not allowed") -> SyncError.SignupDisabled()
            r.code == 429 || code.startsWith("over_") -> SyncError.RateLimited()
            else -> SyncError.Server(r.code, r.body)
        }
    }

    // --- tables ---

    private fun check(r: Response) {
        if (r.code == 401) throw SyncError.SessionExpired()
        if (r.code !in 200..299) throw SyncError.Server(r.code, r.body)
    }

    /** Insert or update by id. Only the columns in [rows] are written; all rows must have the same columns. */
    fun upsert(table: String, rows: List<JsonObject>, token: String) {
        if (rows.isEmpty()) return
        check(request("POST", "/rest/v1/$table?on_conflict=id", JsonArray(rows).toString(), token, "resolution=merge-duplicates,return=minimal"))
    }

    /**
     * Rows changed after (updatedAt, id), oldest first. Paging on the pair, not the time alone,
     * because one upload gives a whole batch the same server time.
     */
    fun changedSince(table: String, updatedAt: String, afterId: String?, limit: Int, token: String): List<JsonObject> {
        val r = request("GET", "/rest/v1/$table?" + changedSinceQuery(updatedAt, afterId, limit), token = token)
        check(r)
        return json.parseToJsonElement(r.body).let { it as? JsonArray ?: JsonArray(emptyList()) }.map { it.jsonObject }
    }

    fun markDeleted(table: String, ids: List<String>, modifiedAt: Long, token: String) {
        if (ids.isEmpty()) return
        val body = buildJsonObject {
            put("p_table", table)
            put("p_ids", JsonArray(ids.map { JsonPrimitive(it) }))
            put("p_modified_at", modifiedAt)
        }.toString()
        check(request("POST", "/rest/v1/rpc/mark_deleted", body, token, "return=minimal"))
    }

    /** The weight of the latest day in 练迹's body log that has one, or null. */
    fun latestBodyWeight(token: String): CloudWeight? {
        val r = request(
            "GET",
            "/rest/v1/body_logs?select=date,weight_kg,client_modified_at&weight_kg=not.is.null&deleted=is.false&order=date.desc&limit=1",
            token = token,
        )
        check(r)
        val row = (json.parseToJsonElement(r.body) as? JsonArray)?.firstOrNull()?.jsonObject ?: return null
        fun prim(k: String) = row[k] as? JsonPrimitive
        val kg = prim("weight_kg")?.doubleOrNull ?: return null
        val date = prim("date")?.contentOrNull ?: return null
        return CloudWeight(kg, date, prim("client_modified_at")?.longOrNull ?: 0L)
    }

    /** [date]'s body log gets this weight; its other fields (body fat, waist, steps) are left as they are. */
    fun putBodyWeight(userId: String, date: String, kg: Double, modifiedAt: Long, token: String) {
        val row = buildJsonObject {
            put("user_id", userId)
            put("date", date)
            put("weight_kg", kg)
            put("client_modified_at", modifiedAt)
            put("deleted", false)
        }
        check(
            request(
                "POST", "/rest/v1/body_logs?on_conflict=user_id,date", JsonArray(listOf(row)).toString(), token,
                "resolution=merge-duplicates,return=minimal",
            ),
        )
    }

    fun deleteMyAccount(token: String) {
        check(request("POST", "/rest/v1/rpc/delete_my_account", "{}", token, "return=minimal"))
    }

    companion object {
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        fun changedSinceQuery(updatedAt: String, afterId: String?, limit: Int): String {
            val filter = if (afterId == null) {
                "server_updated_at=gt.${enc(updatedAt)}"
            } else {
                // Inside or=(...) a value with '.' or ':' must be double-quoted.
                val ts = "\"$updatedAt\""
                "or=" + enc("(server_updated_at.gt.$ts,and(server_updated_at.eq.$ts,id.gt.$afterId))")
            }
            return "select=*&$filter&order=server_updated_at.asc,id.asc&limit=$limit"
        }
    }
}
