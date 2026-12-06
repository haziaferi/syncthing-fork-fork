package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.backup.ui.AutoBackupStatus
import com.nutomic.syncthingandroid.backup.ui.BackupDates
import com.nutomic.syncthingandroid.backup.ui.FixAction
import java.util.Locale
import java.util.TimeZone

/** What a fault card's button does. */
sealed interface FaultAction {
    data class BackupFix(val fix: FixAction) : FaultAction
    data class OpenFolder(val folderId: String) : FaultAction
}

/** A fault card on Status: title, one text, one button. */
data class FaultCard(
    val title: String,
    val text: String,
    val actionLabel: String,
    val action: FaultAction,
)

/** Status's backup fault card (spec ui-design R34). */
object BackupFault {

    /** Null unless a backup failure is current ([AutoBackupStatus.failureRow]). */
    fun card(
        res: Resources,
        lastSuccess: Long,
        failure: AutoBackupPrefs.Failure?,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): FaultCard? {
        val row = AutoBackupStatus.failureRow(lastSuccess, failure) ?: return null
        val reason = failure!!.reason
        val title = if (reason == FailureReason.PASSWORD_REMOVED) R.string.fork_status_backup_off
        else R.string.fork_status_backup_failed
        val lastGood = if (lastSuccess > 0) {
            res.getString(R.string.fork_status_backup_last_good, BackupDates.dateTime(lastSuccess, locale, zone))
        } else {
            res.getString(R.string.fork_status_backup_none_good)
        }
        return FaultCard(
            title = res.getString(title),
            text = reasonSentence(res, reason) + " " + lastGood,
            actionLabel = res.getString(row.action.label),
            action = FaultAction.BackupFix(row.action),
        )
    }

    /** The failure reason as a sentence, also used by the 7-day notification. */
    fun reasonSentence(res: Resources, reason: FailureReason): String = res.getString(
        when (reason) {
            FailureReason.NO_STORAGE_ACCESS -> R.string.fork_status_backup_reason_no_storage
            FailureReason.FOLDER_NOT_WRITABLE -> R.string.fork_status_backup_reason_folder
            FailureReason.OUT_OF_SPACE -> R.string.fork_status_backup_reason_space
            FailureReason.CHECK_FAILED -> R.string.fork_status_backup_reason_check
            FailureReason.RETENTION_FAILED -> R.string.fork_status_backup_reason_retention
            FailureReason.PASSWORD_REMOVED -> R.string.fork_status_backup_reason_password
            // Never recorded for an automatic backup; listed so the when stays exhaustive.
            FailureReason.EXPORT_NOT_ENCRYPTED -> R.string.fork_status_backup_reason_check
        }
    )
}
