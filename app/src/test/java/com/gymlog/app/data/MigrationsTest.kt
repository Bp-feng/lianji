package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MigrationsTest {

    @Test
    fun `migrations form an unbroken chain up to the current database version`() {
        val migrations = GymLogDatabase.ALL_MIGRATIONS.sortedBy { it.startVersion }
        // Without a destructive fallback, any gap would crash the app on upgrade.
        migrations.zipWithNext().forEach { (a, b) ->
            assertEquals("gap after ${a.startVersion}->${a.endVersion}", a.endVersion, b.startVersion)
        }
        migrations.forEach { assertEquals("${it.startVersion}->${it.endVersion}", it.startVersion + 1, it.endVersion) }
        assertEquals(DATABASE_VERSION, migrations.last().endVersion)
    }
}
