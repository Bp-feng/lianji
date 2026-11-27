package com.gymlog.app.data.sync

import android.content.Context
import androidx.core.content.edit

/**
 * Sign-in tokens and sync bookkeeping, in the app's private preferences (allowBackup is off, so
 * they never leave the phone). Pull cursors are per server table: the (server time, id) of the
 * last row applied.
 */
class SyncStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("fit_sync", Context.MODE_PRIVATE)

    var session: AuthSession?
        get() {
            val token = prefs.getString(K_ACCESS, null) ?: return null
            return AuthSession(
                accessToken = token,
                refreshToken = prefs.getString(K_REFRESH, null) ?: return null,
                expiresAt = prefs.getLong(K_EXPIRES, 0),
                userId = prefs.getString(K_USER, null) ?: return null,
                email = prefs.getString(K_EMAIL, "") ?: "",
            )
        }
        set(s) = prefs.edit {
            if (s == null) {
                remove(K_ACCESS); remove(K_REFRESH); remove(K_EXPIRES); remove(K_USER)
            } else {
                putString(K_ACCESS, s.accessToken); putString(K_REFRESH, s.refreshToken)
                putLong(K_EXPIRES, s.expiresAt); putString(K_USER, s.userId); putString(K_EMAIL, s.email)
            }
        }

    /** The email last signed in with, shown again on the sign-in form. */
    val lastEmail: String? get() = prefs.getString(K_EMAIL, null)

    /** Whose cloud data the local sync state (cursors, "already uploaded" marks) belongs to. */
    var syncedUserId: String?
        get() = prefs.getString(K_SYNCED_USER, null)
        set(v) = prefs.edit { putString(K_SYNCED_USER, v) }

    /** Until the first full sync with an account, matching exercises and plans are merged instead of duplicated. */
    var firstSyncDone: Boolean
        get() = prefs.getBoolean(K_FIRST_DONE, false)
        set(v) = prefs.edit { putBoolean(K_FIRST_DONE, v) }

    fun cursor(serverTable: String): Pair<String, String>? {
        val v = prefs.getString("cursor_$serverTable", null) ?: return null
        val i = v.lastIndexOf('|')
        return if (i > 0) v.substring(0, i) to v.substring(i + 1) else null
    }

    fun setCursor(serverTable: String, updatedAt: String, id: String) = prefs.edit { putString("cursor_$serverTable", "$updatedAt|$id") }

    fun clearCursor(serverTable: String) = prefs.edit { remove("cursor_$serverTable") }

    /**
     * Which set of shared columns this device has pulled. When the app starts keeping more of a
     * row (notes and RPE in database version 12), the affected tables are pulled once from the start.
     */
    var columnsVersion: Int
        get() = prefs.getInt(K_COLUMNS, 0)
        set(v) = prefs.edit { putInt(K_COLUMNS, v) }

    var lastSyncAt: Long?
        get() = prefs.getLong(K_LAST_SYNC, 0).takeIf { it > 0 }
        set(v) = prefs.edit { if (v == null) remove(K_LAST_SYNC) else putLong(K_LAST_SYNC, v) }

    var lastError: String?
        get() = prefs.getString(K_LAST_ERROR, null)
        set(v) = prefs.edit { if (v == null) remove(K_LAST_ERROR) else putString(K_LAST_ERROR, v) }

    /** Cursors and merge state start over: a different account, or its cloud data was deleted. */
    fun resetSyncState() = prefs.edit {
        SyncTable.entries.forEach { remove("cursor_${it.server}") }
        remove("cursor_$BODY_LOGS")
        remove(K_FIRST_DONE); remove(K_LAST_SYNC); remove(K_LAST_ERROR)
    }

    private companion object {
        const val K_ACCESS = "access_token"
        const val K_REFRESH = "refresh_token"
        const val K_EXPIRES = "expires_at"
        const val K_USER = "user_id"
        const val K_EMAIL = "email"
        const val K_SYNCED_USER = "synced_user_id"
        const val K_FIRST_DONE = "first_sync_done"
        const val K_LAST_SYNC = "last_sync_at"
        const val K_LAST_ERROR = "last_error"
        const val K_COLUMNS = "columns_version"
    }
}
