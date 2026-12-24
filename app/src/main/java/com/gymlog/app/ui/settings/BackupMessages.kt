package com.gymlog.app.ui.settings

import android.content.res.Resources
import androidx.annotation.StringRes
import com.gymlog.app.R
import com.gymlog.app.data.backup.BackupException
import com.gymlog.app.data.backup.ImportPreview
import java.time.LocalDate

fun backupFileName(date: LocalDate): String = "lianji-backup-$date.json"

fun workoutCount(res: Resources, n: Int): String = res.getQuantityString(R.plurals.workout_count, n, n)

@StringRes
fun backupErrorRes(e: Throwable): Int = when (e) {
    is BackupException.NotABackup -> R.string.backup_error_not_a_backup
    is BackupException.NewerVersion -> R.string.backup_error_newer
    is BackupException.Corrupt -> R.string.backup_error_corrupt
    is BackupException.DataChanged -> R.string.restore_changed
    is BackupException.WorkoutInProgress -> R.string.backup_error_in_progress
    else -> R.string.backup_error_io
}

fun importConfirmText(res: Resources, p: ImportPreview, hasRestore: Boolean): String =
    res.getString(R.string.backup_confirm, workoutCount(res, p.fileWorkouts)) +
        if (hasRestore) "\n\n" + res.getString(R.string.restore_overwrite) else ""
