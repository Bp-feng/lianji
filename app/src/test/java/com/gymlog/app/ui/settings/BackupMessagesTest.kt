package com.gymlog.app.ui.settings

import com.gymlog.app.R
import com.gymlog.app.data.backup.BackupException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

class BackupMessagesTest {

    @Test
    fun `backup file name carries the date`() {
        assertEquals("lianji-backup-2026-09-25.json", backupFileName(LocalDate.of(2026, 9, 25)))
    }

    @Test
    fun `each failure has its own plain message`() {
        data class Case(val e: Throwable, val expected: Int)
        val cases = listOf(
            Case(BackupException.NotABackup(), R.string.backup_error_not_a_backup),
            Case(BackupException.NewerVersion(2), R.string.backup_error_newer),
            Case(BackupException.Corrupt("x"), R.string.backup_error_corrupt),
            Case(BackupException.WorkoutInProgress(), R.string.backup_error_in_progress),
            Case(IOException("disk"), R.string.backup_error_io),
        )
        for (c in cases) assertEquals(c.e.toString(), c.expected, backupErrorRes(c.e))
    }
}
