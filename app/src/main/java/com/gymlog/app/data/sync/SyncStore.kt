package com.gymlog.app.data.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Sign-in tokens and sync bookkeeping, in the app's private preferences (allowBackup is off, so
 * they never leave the phone). Pull cursors are per server table: the (server time, id) of the
 * last row applied.
 */
class SyncStore internal constructor(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("fit_sync", Context.MODE_PRIVATE))

    // Before data spaces, synced_user_id was the owner of gymlog_database. A session can
    // also predate its very first sync. A mismatched token must never claim the database.
    internal val space: DataSpace = readSpace(prefs.all)

    private fun readSpace(saved: Map<String, *>): DataSpace {
        // Old versions forgot the UID after account deletion and sometimes after signing
        // out before the first sync. An email alone is not proof of ownership.
        val primary = (saved[K_PRIMARY] ?: saved[K_SYNCED_USER] ?: saved[K_USER]) as? String
            ?: LOCAL_ONLY.takeIf { saved[K_EMAIL] != null }
        val owner = saved[K_SYNCED_USER] as? String ?: primary
        return DataSpace(primary, owner, saved[K_RESTORED] == true, saved[K_FILES + owner] as? String ?: owner)
    }

    /** Data on this phone that no account can open, other than the ones open now; if several, one after the other. */
    internal val unlinked: DataSpace?
        get() {
            if (space.restored || session != null) return null
            val all = prefs.all.keys.filter { it.startsWith(K_RELEASED) }.map { it.removePrefix(K_RELEASED) }
                .plus(listOfNotNull(space.primary.takeIf { it == LOCAL_ONLY })).sorted()
            val next = all.firstOrNull { it > space.files.orEmpty() } ?: all.firstOrNull()
            return next?.takeIf { it != space.files }?.let { space.copy(owner = it, files = it) }
        }

    internal val canOpenUnlinked: Boolean get() = unlinked != null

    internal fun openUnlinked(): SyncStore {
        check(readSpace(prefs.all) == space)
        val next = checkNotNull(unlinked)
        prefs.edit(commit = true) { putString(K_SYNCED_USER, next.owner) }
        return SyncStore(prefs)
    }

    /** Every account with files here, and whose files those are. */
    private fun filesOf(saved: Map<String, *>): Map<String, String> = buildMap {
        // Before K_FILES was kept, a further account shows only in the names of its own keys.
        saved.keys.filter { "_user_" in it && it != K_SYNCED_USER }.forEach { k -> k.substringAfterLast("_user_").let { put(it, it) } }
        listOfNotNull(space.primary, space.owner).forEach { put(it, it) }
        saved.forEach { (k, v) -> if (k.startsWith(K_FILES)) put(k.removePrefix(K_FILES), v as String) }
    }

    /**
     * Where the data of the account signing in are. One that has been here opens its own. One that is
     * new here takes over the data of an account that no longer exists: the one that had the same
     * email (a server has one account for it), or else the one whose data are open now, if it is
     * known to be gone ([release], [useServer]). Any other new account starts with files of its own.
     */
    internal fun spaceFor(s: AuthSession): DataSpace {
        val saved = prefs.all
        val files = filesOf(saved)[s.userId]
            ?: saved.entries.firstOrNull { (k, v) -> k.startsWith(K_EMAIL_OF) && s.email.equals(v as? String, ignoreCase = true) }
                ?.key?.removePrefix(K_EMAIL_OF)
            ?: space.files?.takeIf { saved[K_RELEASED + it] == true }
            ?: s.userId
        return space.forLogin(s.userId, files)
    }

    private fun SharedPreferences.Editor.release(files: String) {
        putBoolean(K_RELEASED + files, true)
        putString(K_CLOUD + space.copy(owner = files, files = files).home, "")
    }

    /** The open data's cloud account has been deleted. They stay open, for the next new account to take over. */
    internal fun release() {
        check(readSpace(prefs.all) == space && !space.restored)
        prefs.edit(commit = true) {
            keepOwner()
            release(checkNotNull(space.files))
            writeSession(null)
        }
    }

    /**
     * The server this app is built for. Accounts exist on one server only: when it changes, the session
     * is void, and the data here are free for the accounts of the new one to take over.
     */
    internal fun useServer(url: String): SyncStore {
        val saved = prefs.all
        val before = saved[K_SERVER]
        if (before == url) return this
        prefs.edit(commit = true) {
            putString(K_SERVER, url)
            // No address kept yet: the app has just been updated to keep it, the server is the same.
            if (before != null && space.owner != null) {
                keepOwner()
                (filesOf(saved).values.toSet() - LOCAL_ONLY).forEach { release(it) }
                writeSession(null)
            }
        }
        return SyncStore(prefs)
    }

    private fun key(name: String) = name + space.home
    val hasRestore: Boolean get() = prefs.getBoolean(key("has_restore"), false)

    private fun SharedPreferences.Editor.keepOwner() {
        // A legacy session that has never synced still owns its offline edits.
        putString(K_PRIMARY, space.primary)
        putString(K_SYNCED_USER, space.owner)
    }

    private fun SharedPreferences.Editor.writeSession(s: AuthSession?, files: String? = space.files) {
        if (s == null) {
            remove(K_ACCESS); remove(K_REFRESH); remove(K_EXPIRES); remove(K_USER)
        } else {
            putString(K_ACCESS, s.accessToken); putString(K_REFRESH, s.refreshToken)
            putLong(K_EXPIRES, s.expiresAt); putString(K_USER, s.userId); putString(K_EMAIL, s.email)
            if (s.email.isNotEmpty()) putString(K_EMAIL_OF + files, s.email)
        }
    }

    /** Only explicit authentication can change owner. Persist the routing and token together. */
    internal fun login(s: AuthSession): SyncStore {
        check(readSpace(prefs.all) == space)
        check(s.userId != LOCAL_ONLY)
        val next = spaceFor(s)
        val cloud = prefs.getString(K_CLOUD + next.home, null) ?: next.files
        prefs.edit(commit = true) {
            putString(K_PRIMARY, next.primary)
            putString(K_SYNCED_USER, next.owner)
            putString(K_FILES + next.owner, next.files)
            remove(K_RELEASED + next.files)
            if (cloud != s.userId) {
                // Taken over: how far the sync with the other cloud was means nothing here.
                (SyncTable.entries.map { it.server } + BODY_LOGS).forEach { remove("cursor_$it${next.home}") }
                listOf(K_FIRST_DONE, K_LAST_SYNC, K_LAST_ERROR).forEach { remove(it + next.home) }
            }
            writeSession(s, next.files)
        }
        return SyncStore(prefs)
    }

    /**
     * The account whose cloud has the rows marked as uploaded. After a takeover it isn't the owner yet,
     * until the next sync has marked everything for upload.
     */
    internal var cloudOwner: String?
        get() = prefs.getString(key(K_CLOUD), null) ?: space.files
        set(v) = prefs.edit(commit = true) { putString(key(K_CLOUD), v) }

    /** The caller opens the target successfully before changing this durable switch. */
    internal fun selectRestore(open: Boolean, newlyImported: Boolean = false): SyncStore {
        check(readSpace(prefs.all) == space)
        check(!open || newlyImported || hasRestore)
        prefs.edit(commit = true) {
            if (newlyImported) putBoolean(key("has_restore"), true)
            putBoolean(K_RESTORED, open)
        }
        return SyncStore(prefs)
    }

    var session: AuthSession?
        get() {
            // Read the account and its credentials in one snapshot, including the fast path
            // used by the coach while a sign-in or restore may be completing on another thread.
            val saved = prefs.all
            if (space.restored || readSpace(saved) != space) return null
            val userId = saved[K_USER] as? String ?: return null
            if (!space.accepts(userId)) return null
            return AuthSession(
                accessToken = saved[K_ACCESS] as? String ?: return null,
                refreshToken = saved[K_REFRESH] as? String ?: return null,
                expiresAt = saved[K_EXPIRES] as? Long ?: 0L,
                userId = userId,
                email = saved[K_EMAIL] as? String ?: "",
            )
        }
        internal set(s) {
            check(readSpace(prefs.all) == space)
            check(!space.restored && (s == null || space.accepts(s.userId)))
            prefs.edit(commit = true) {
                keepOwner()
                writeSession(s)
            }
        }

    val lastEmail: String? get() = prefs.getString(K_EMAIL, null)

    /** Until the first full sync with an account, matching exercises and plans are merged instead of duplicated. */
    var firstSyncDone: Boolean
        get() = prefs.getBoolean(key(K_FIRST_DONE), false)
        set(v) = prefs.edit { putBoolean(key(K_FIRST_DONE), v) }

    fun cursor(serverTable: String): Pair<String, String>? {
        val v = prefs.getString(key("cursor_$serverTable"), null) ?: return null
        val i = v.lastIndexOf('|')
        return if (i > 0) v.substring(0, i) to v.substring(i + 1) else null
    }

    fun setCursor(serverTable: String, updatedAt: String, id: String) = prefs.edit { putString(key("cursor_$serverTable"), "$updatedAt|$id") }

    fun clearCursor(serverTable: String) = prefs.edit { remove(key("cursor_$serverTable")) }

    /**
     * Which set of shared columns this device has pulled. When the app starts keeping more of a
     * row (notes and RPE in database version 12), the affected tables are pulled once from the start.
     */
    var columnsVersion: Int
        get() = prefs.getInt(key(K_COLUMNS), 0)
        set(v) = prefs.edit { putInt(key(K_COLUMNS), v) }

    var lastSyncAt: Long?
        get() = prefs.getLong(key(K_LAST_SYNC), 0).takeIf { it > 0 }
        set(v) = prefs.edit { if (v == null) remove(key(K_LAST_SYNC)) else putLong(key(K_LAST_SYNC), v) }

    var lastError: String?
        get() = prefs.getString(key(K_LAST_ERROR), null)
        set(v) = prefs.edit { if (v == null) remove(key(K_LAST_ERROR)) else putString(key(K_LAST_ERROR), v) }

    private companion object {
        const val LOCAL_ONLY = "legacy-local" // never a Supabase UUID
        const val K_PRIMARY = "primary_owner"
        const val K_RESTORED = "in_restore"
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
        const val K_CLOUD = "cloud_owner"
        const val K_SERVER = "server"
        const val K_FILES = "files_of_" // + an account: whose files it uses
        const val K_EMAIL_OF = "email_of_" // + whose files: their account's email
        const val K_RELEASED = "released_" // + whose files: their account is gone
    }
}
