package com.nutomic.syncthingandroid.backup.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.Failure
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import java.util.Locale
import java.util.TimeZone

/** What the failure row's button does (spec ui-design R30). */
enum class FixAction(@StringRes val label: Int) {
    ALLOW_STORAGE(R.string.fork_action_allow_storage),
    CHANGE_FOLDER(R.string.fork_action_change_folder),
    OPEN_STORAGE_SETTINGS(R.string.fork_action_open_storage_settings),
    OPEN_LOG(R.string.fork_action_open_log),
    SET_PASSWORD(R.string.fork_action_set_password),

    /**
     * A restore refused an unencrypted export file while a password is set: the password dialog
     * as from the password row, where "Remove" lets the file restore and saving a new password
     * does not turn automatic backup on (spec ui-design R32).
     */
    CHANGE_PASSWORD(R.string.fork_action_change_password),
}

data class FailureRow(@StringRes val title: Int, val lastTriedMillis: Long, val action: FixAction)

/** The automatic-backup status line (R29) and failure row (R30). */
object AutoBackupStatus {

    @JvmStatic
    @JvmOverloads
    fun summary(
        res: Resources,
        enabled: Boolean,
        lastSuccess: Long,
        changeWaiting: Boolean,
        failure: Failure?,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String {
        val hasSuccess = lastSuccess > 0
        val last = if (hasSuccess) BackupDates.dateTime(lastSuccess, locale, zone) else ""
        if (!enabled) {
            return if (hasSuccess) res.getString(R.string.fork_backup_status_off_with_backups, last)
            else res.getString(R.string.fork_backup_status_off)
        }
        if (failureRow(lastSuccess, failure) != null) {
            return if (hasSuccess) res.getString(R.string.fork_backup_status_failing, last)
            else res.getString(R.string.fork_backup_status_none_failing)
        }
        return when {
            hasSuccess && changeWaiting -> res.getString(R.string.fork_backup_status_change_waiting, last)
            hasSuccess -> res.getString(R.string.fork_backup_status_up_to_date, last)
            changeWaiting -> res.getString(R.string.fork_backup_status_none_due)
            else -> res.getString(R.string.fork_backup_status_none_yet)
        }
    }

    /**
     * True when no backup has succeeded since the failure, whatever the clock said at either
     * time: a last success recorded while the clock was ahead must not hide it. Otherwise, as for
     * a failure an earlier version stored, true when the failure is newer than [lastSuccess], or,
     * for RETENTION_FAILED, as new (the writer records that run's success and the retention
     * failure at one time).
     */
    @JvmStatic
    fun isCurrent(lastSuccess: Long, failure: Failure): Boolean =
        if (failure.afterSuccess == lastSuccess) true
        else if (failure.reason == FailureReason.RETENTION_FAILED) failure.timeMillis >= lastSuccess
        else failure.timeMillis > lastSuccess

    /** Null unless the failure is current ([isCurrent]). */
    @JvmStatic
    fun failureRow(lastSuccess: Long, failure: Failure?): FailureRow? {
        if (failure == null || !isCurrent(lastSuccess, failure)) return null
        val title = when (failure.reason) {
            FailureReason.NO_STORAGE_ACCESS -> R.string.fork_backup_failure_no_storage
            FailureReason.FOLDER_NOT_WRITABLE -> R.string.fork_backup_failure_folder
            FailureReason.OUT_OF_SPACE -> R.string.fork_backup_failure_space
            FailureReason.CHECK_FAILED -> R.string.fork_backup_failure_check
            FailureReason.RETENTION_FAILED -> R.string.fork_backup_failure_retention
            FailureReason.PASSWORD_REMOVED -> R.string.fork_backup_failure_password
            // Never recorded for an automatic backup; listed so the when stays exhaustive.
            FailureReason.EXPORT_NOT_ENCRYPTED -> R.string.fork_backup_failure_check
        }
        return FailureRow(title, failure.timeMillis, fixFor(failure.reason))
    }

    @JvmStatic
    fun fixFor(reason: FailureReason): FixAction = when (reason) {
        FailureReason.NO_STORAGE_ACCESS -> FixAction.ALLOW_STORAGE
        FailureReason.FOLDER_NOT_WRITABLE -> FixAction.CHANGE_FOLDER
        FailureReason.OUT_OF_SPACE -> FixAction.OPEN_STORAGE_SETTINGS
        FailureReason.CHECK_FAILED, FailureReason.RETENTION_FAILED -> FixAction.OPEN_LOG
        FailureReason.PASSWORD_REMOVED -> FixAction.SET_PASSWORD
        // The password dialog is where the password can be removed to restore the file.
        FailureReason.EXPORT_NOT_ENCRYPTED -> FixAction.CHANGE_PASSWORD
    }
}
