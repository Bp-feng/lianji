package com.gymlog.app.data.sync

import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class AccountIsolationTest {
    private val a = AuthSession("a-token", "a-refresh", 123L, "user-a", "same@example.org")
    private val b = AuthSession("b-token", "b-refresh", 456L, "user-b", "other@example.org")
    private val c = AuthSession("c-token", "c-refresh", 789L, "user-c", "third@example.org")

    @Test
    fun `upgrade keeps the original database session and every existing cursor`() {
        val prefs = memoryPrefs(mapOf(
            "synced_user_id" to a.userId, "user_id" to a.userId, "access_token" to a.accessToken,
            "refresh_token" to a.refreshToken, "expires_at" to a.expiresAt, "email" to a.email,
            "cursor_sessions" to "earlier|row", "first_sync_done" to true, "columns_version" to 14,
        ))
        val original = SyncStore(prefs)
        assertEquals("gymlog_database", original.space.databaseName)
        assertEquals(a, original.session)
        assertEquals("earlier" to "row", original.cursor("sessions"))
        assertTrue(original.firstSyncDone)
        assertEquals(14, original.columnsVersion)
        original.session = null
        assertEquals(original.space, SyncStore(prefs).space)
        val again = SyncStore(prefs).login(a)
        assertEquals(original.space, again.space)
        assertEquals("earlier" to "row", again.cursor("sessions"))
    }

    @Test
    fun `switch back and forth after offline edits without moving the old files or sync state`() {
        val prefs = memoryPrefs()
        val first = SyncStore(prefs).login(a)
        assertEquals("", first.space.suffix)
        first.firstSyncDone = true
        first.columnsVersion = 14
        first.setCursor("body_logs", "A", "date")
        first.lastSyncAt = 100L
        first.session = null
        val second = SyncStore(prefs).login(b)
        assertNotEquals(first.space.databaseName, second.space.databaseName)
        assertFalse(second.firstSyncDone)
        assertEquals(0, second.columnsVersion)
        assertNull(second.cursor("body_logs"))
        assertNull(second.lastSyncAt)
        assertNull(first.session)
        second.setCursor("body_logs", "B", "other-date")
        second.session = null
        val again = SyncStore(prefs).login(a)
        assertEquals(first.space, again.space)
        assertEquals("A" to "date", again.cursor("body_logs"))
        assertTrue(again.firstSyncDone)
        assertEquals(100L, again.lastSyncAt)
        again.session = null
        val back = SyncStore(prefs).login(b)
        assertEquals(second.space, back.space)
        assertEquals("B" to "other-date", back.cursor("body_logs"))
    }

    @Test
    fun `legacy mismatch and wrong refresh cannot use another account token`() {
        val prefs = memoryPrefs(mapOf("synced_user_id" to a.userId, "user_id" to b.userId,
            "access_token" to b.accessToken, "refresh_token" to b.refreshToken))
        val old = SyncStore(prefs)
        assertNull(old.session)
        assertThrows(IllegalStateException::class.java) { old.session = b }
        assertEquals(a.userId, old.space.owner)
        val next = old.login(b)
        assertNotEquals(old.space.databaseName, next.space.databaseName)
        assertEquals(b, next.session)
    }

    @Test
    fun `restored data cannot sync or log in even after process death or token refresh`() {
        val prefs = memoryPrefs()
        val original = SyncStore(prefs).login(a)
        original.setCursor("sessions", "A", "first")
        assertThrows(IllegalStateException::class.java) { original.selectRestore(true) }
        original.selectRestore(true, newlyImported = true)
        val copy = SyncStore(prefs)
        assertNull(original.session)
        assertNull(copy.session)
        assertNotEquals(original.space.databaseName, copy.space.databaseName)
        assertThrows(IllegalStateException::class.java) { copy.login(b) }
        assertThrows(IllegalStateException::class.java) { copy.session = a }
        val returned = copy.selectRestore(false)
        assertEquals(a, returned.session)
        assertEquals("A" to "first", returned.cursor("sessions"))
        assertTrue(returned.hasRestore)
        returned.session = null
        val second = SyncStore(prefs).login(b)
        assertFalse(second.hasRestore)
        assertNotEquals(copy.space.databaseName, second.space.copy(restored = true).databaseName)
    }

    @Test
    fun `importing before the first sign in cannot make the copy the first account database`() {
        val prefs = memoryPrefs()
        val copy = SyncStore(prefs).selectRestore(true, newlyImported = true)
        val account = copy.selectRestore(false).login(a)
        assertEquals("gymlog_database", account.space.databaseName)
        assertEquals(copy.space.databaseName, account.selectRestore(true).space.databaseName)
        assertNull(SyncStore(prefs).session)
    }

    @Test
    fun `signing out before the first upload still reserves the original files`() {
        val prefs = memoryPrefs(mapOf("user_id" to a.userId, "access_token" to a.accessToken, "refresh_token" to a.refreshToken))
        SyncStore(prefs).session = null
        assertEquals(a.userId, SyncStore(prefs).space.primary)
        assertNotEquals("gymlog_database", SyncStore(prefs).login(b).space.databaseName)
        assertThrows(IllegalArgumentException::class.java) { DataSpace().forLogin("../other") }
    }

    @Test
    fun `a legacy email without a verified UID never links the old records to a new login`() {
        val prefs = memoryPrefs(mapOf("email" to b.email))
        val legacy = SyncStore(prefs)
        assertEquals("gymlog_database", legacy.space.databaseName)
        val signedIn = legacy.login(b)
        assertFalse(signedIn.canOpenUnlinked)
        assertNotEquals(legacy.space.databaseName, signedIn.space.databaseName)
        signedIn.session = null
        assertTrue(signedIn.canOpenUnlinked)
        val local = signedIn.openUnlinked()
        assertEquals(legacy.space, local.space)
        assertNull(local.session)
        assertEquals(signedIn.space, local.login(b).space)
    }

    @Test
    fun `a late refresh or sign out cannot modify the next session`() {
        val prefs = memoryPrefs()
        val previous = SyncStore(prefs).login(a)
        previous.session = null
        val current = previous.login(b)
        assertThrows(IllegalStateException::class.java) { previous.session = a }
        assertThrows(IllegalStateException::class.java) { previous.session = null }
        assertEquals(b, current.session)
    }

    @Test
    fun `a new account takes over the data of a deleted one and uploads them afresh`() {
        val prefs = memoryPrefs()
        val old = SyncStore(prefs).login(a)
        old.firstSyncDone = true
        old.setCursor("sessions", "A", "row")
        old.lastSyncAt = 100L
        assertEquals(a.userId, old.cloudOwner)
        old.release()
        assertNull(old.session)
        assertEquals(old.space, SyncStore(prefs).space) // still the data on screen
        assertNull(old.unlinked)

        val next = SyncStore(prefs).login(b)
        assertEquals(old.space.suffix, next.space.suffix)
        assertEquals(b, next.session)
        assertTrue(next.space.accepts(b.userId))
        assertFalse(next.space.accepts(a.userId))
        assertFalse(next.firstSyncDone)
        assertNull(next.cursor("sessions"))
        assertNull(next.lastSyncAt)
        // Known until a sync has marked the rows, even if the app is closed before that.
        assertNotEquals(b.userId, SyncStore(prefs).cloudOwner)
        next.cloudOwner = b.userId
        next.setCursor("sessions", "B", "row")
        next.session = null

        // They are b's now, like any account's.
        val third = SyncStore(prefs).login(c)
        assertNotEquals(next.space.databaseName, third.space.databaseName)
        assertEquals(c.userId, third.cloudOwner)
        third.session = null
        val back = SyncStore(prefs).login(b)
        assertEquals(next.space, back.space)
        assertEquals("B" to "row", back.cursor("sessions"))
        assertEquals(b.userId, back.cloudOwner)
    }

    @Test
    fun `an account with data here keeps them and the deleted one's can still be opened`() {
        val prefs = memoryPrefs()
        SyncStore(prefs).login(a).session = null
        val second = SyncStore(prefs).login(b)
        second.session = null
        SyncStore(prefs).login(a).release()
        val back = SyncStore(prefs).login(b)
        assertEquals(second.space, back.space)
        assertNull(back.unlinked) // only while signed out
        back.session = null
        val left = back.openUnlinked()
        assertEquals("gymlog_database", left.space.databaseName)
        assertNull(left.unlinked)
        val third = left.login(c)
        assertEquals("gymlog_database", third.space.databaseName)
        third.session = null
        assertNull(third.unlinked)
        assertThrows(IllegalStateException::class.java) { third.openUnlinked() }
        assertEquals(second.space, SyncStore(prefs).login(b).space)
    }

    @Test
    fun `a deleted further account hands over its own files and nobody else's`() {
        val prefs = memoryPrefs()
        SyncStore(prefs).login(a).session = null
        val second = SyncStore(prefs).login(b)
        second.release()
        val third = SyncStore(prefs).login(c)
        assertEquals(second.space.databaseName, third.space.databaseName)
        third.session = null
        assertEquals("gymlog_database", SyncStore(prefs).login(a).space.databaseName)
        SyncStore(prefs).session = null
        assertEquals(third.space, SyncStore(prefs).login(c).space)
    }

    @Test
    fun `the same email with a new user ID means its old account is gone`() {
        val prefs = memoryPrefs()
        val first = SyncStore(prefs).login(a)
        first.session = null
        SyncStore(prefs).login(b).session = null
        val again = SyncStore(prefs).login(c.copy(email = a.email.uppercase()))
        assertEquals(first.space.databaseName, again.space.databaseName)
        assertNotEquals(c.userId, again.cloudOwner)
        again.session = null
        assertNotEquals(first.space.databaseName, SyncStore(prefs).login(b).space.databaseName)
    }

    @Test
    fun `another server drops the session and its accounts take over the data`() {
        val prefs = memoryPrefs(mapOf("synced_user_id" to a.userId, "user_id" to a.userId, "access_token" to a.accessToken,
            "refresh_token" to a.refreshToken, "expires_at" to a.expiresAt, "email" to a.email, "cursor_sessions" to "A|row"))
        val here = SyncStore(prefs).useServer("https://one.example") // updating to this version changes nothing
        assertEquals(a, here.session)
        assertEquals(a, here.useServer("https://one.example").session)
        val there = here.useServer("https://two.example")
        assertNull(there.session)
        assertEquals(here.space, there.space)
        val next = there.login(b)
        assertEquals("gymlog_database", next.space.databaseName)
        assertNull(next.cursor("sessions"))
        next.cloudOwner = b.userId

        // And back: the old account still has its data here, and none of its cloud's state.
        val again = next.useServer("https://one.example")
        assertNull(again.session)
        val old = again.login(a)
        assertEquals("gymlog_database", old.space.databaseName)
        assertNotEquals(a.userId, old.cloudOwner)
        assertNull(memoryPrefs().let { SyncStore(it).useServer("https://one.example").space.owner })
    }

    @Test
    fun `a further account from before its files were noted down keeps them`() {
        val prefs = memoryPrefs(mapOf("primary_owner" to a.userId, "synced_user_id" to a.userId, "user_id" to a.userId,
            "access_token" to a.accessToken, "refresh_token" to a.refreshToken, "last_error_user_${b.userId}" to "offline"))
        val old = SyncStore(prefs)
        old.release()
        assertEquals("gymlog_database_user_${b.userId}", old.login(b).space.databaseName)
    }

    // Exercise the real SyncStore against an in-memory implementation of Android's two interfaces.
    private fun memoryPrefs(seed: Map<String, Any> = emptyMap()): SharedPreferences {
        val data = seed.toMutableMap()
        val loader = javaClass.classLoader
        val editor = Proxy.newProxyInstance(loader, arrayOf(SharedPreferences.Editor::class.java)) { self, method, args ->
            when (method.name) {
                "putBoolean", "putLong", "putInt", "putString" -> {
                    val key = args[0] as String
                    if (args[1] == null) data.remove(key) else data[key] = args[1]
                    self
                }
                "remove" -> { data.remove(args[0]); self }
                "commit" -> true
                "apply" -> null
                else -> error(method.name)
            }
        }
        return Proxy.newProxyInstance(loader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getAll" -> data.toMap()
                "getString", "getLong", "getBoolean", "getInt" -> data[args[0]] ?: args[1]
                "edit" -> editor
                else -> error(method.name)
            }
        } as SharedPreferences
    }
}
