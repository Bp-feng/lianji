package com.gymlog.app.data.sync

import android.content.Context

/**
 * The original database and files keep their names, and belong to the first owner, also while
 * signed out. Subsequent owners get independent files. Only when an account no longer exists
 * does another one take over its files, as they are (see [SyncStore.spaceFor]).
 * A restored copy has no cloud identity, even while the original still has a valid session.
 */
internal data class DataSpace(
    val primary: String? = null,
    val owner: String? = primary,
    val restored: Boolean = false,
    /** The account the files are named after: the owner, or the one it took them over from. */
    val files: String? = owner,
) {
    init {
        require((primary == null) == (owner == null) && (owner == null) == (files == null))
        require(owner == null || ID.matches(owner))
        require(files == null || ID.matches(files))
    }

    val home = if (files == primary) "" else "_user_$files"
    val suffix = if (restored) "${home}_restore" else home
    val databaseName = "gymlog_database$suffix"

    fun forLogin(userId: String, files: String = userId): DataSpace {
        check(!restored)
        return DataSpace(primary ?: userId, userId, files = files)
    }

    fun accepts(userId: String): Boolean = !restored && owner == userId

    companion object {
        // Supabase UUIDs. No path separators or underscores from outside the app.
        private val ID = Regex("[A-Za-z0-9-]{1,64}")
    }
}

internal fun Context.dataSpace(): DataSpace = SyncStore(this).space
