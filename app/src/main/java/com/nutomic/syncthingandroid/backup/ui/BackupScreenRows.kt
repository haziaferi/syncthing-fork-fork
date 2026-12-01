package com.nutomic.syncthingandroid.backup.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.Failure
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.ManualFailure
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.ManualOp
import java.util.Locale
import java.util.TimeZone

/** The rows of the backup screen, in R28's order. */
enum class RowKind { DESCRIPTION, SWITCH, FAILURE, FOLDER, PASSWORD, RESTORE, RESTORE_FROM_FILE, EXPORT_FILE, EXPORT }

/** One row of the backup screen; [error] draws the summary in the error colour (R30, R32). */
data class BackupRow(
    val kind: RowKind,
    @StringRes val title: Int,
    val summary: String,
    val enabled: Boolean,
    val error: Boolean,
)

/** What the backup screen reads before it draws its rows. */
data class BackupScreenState(
    val enabled: Boolean,
    val lastSuccess: Long,
    val changeWaiting: Boolean,
    val failure: Failure?,
    val relFolder: String,
    val passwordSet: Boolean,
    val entries: List<RestoreEntry>,
    val exportRelPath: String,
    val exportSuccess: Long,
    val exportFailure: ManualFailure?,
    val serviceRunning: Boolean,
)

/** The Backup and restore screen's rows and words (spec ui-design R28, R30, R32). */
object BackupScreenRows {

    @JvmStatic
    @JvmOverloads
    fun build(
        res: Resources,
        state: BackupScreenState,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): List<BackupRow> {
        val rows = mutableListOf<BackupRow>()
        val description = R.string.fork_backup_description
        rows += BackupRow(RowKind.DESCRIPTION, description, res.getString(description), true, false)
        rows += BackupRow(
            RowKind.SWITCH,
            R.string.fork_backup_switch_title,
            AutoBackupStatus.summary(
                res, state.enabled, state.lastSuccess, state.changeWaiting, state.failure, locale, zone,
            ),
            true,
            false,
        )
        AutoBackupStatus.failureRow(state.lastSuccess, state.failure)?.let { failure ->
            rows += BackupRow(
                RowKind.FAILURE,
                failure.title,
                res.getString(R.string.fork_backup_last_tried,
                    BackupDates.dateTime(failure.lastTriedMillis, locale, zone)),
                true,
                true,
            )
        }
        rows += BackupRow(
            RowKind.FOLDER,
            R.string.fork_backup_folder_title,
            res.getString(R.string.fork_backup_folder_summary, RestoreSources.displayPath(res, state.relFolder)),
            true,
            false,
        )
        rows += BackupRow(
            RowKind.PASSWORD,
            R.string.fork_backup_password_title,
            res.getString(
                if (state.passwordSet) R.string.fork_backup_password_set
                else R.string.fork_backup_password_not_set
            ),
            true,
            false,
        )

        val restoreEnabled = RestoreSources.rowsEnabled(state.serviceRunning)
        val exportPath = RestoreSources.displayPath(res, state.exportRelPath)
        val restoreFailed = state.exportFailure?.op == ManualOp.RESTORE
        rows += BackupRow(
            RowKind.RESTORE,
            R.string.fork_backup_restore_title,
            if (restoreEnabled) RestoreSources.restoreRowSummary(res, state.entries, locale, zone)
            else RestoreSources.disabledSummary(res),
            restoreEnabled,
            false,
        )
        rows += BackupRow(
            RowKind.RESTORE_FROM_FILE,
            R.string.fork_backup_restore_from_file_title,
            if (restoreEnabled) ConfigResults.restoreFromFileRowSummary(res, exportPath, state.exportFailure)
            else RestoreSources.disabledSummary(res),
            restoreEnabled,
            restoreEnabled && restoreFailed,
        )

        rows += BackupRow(RowKind.EXPORT_FILE, R.string.fork_backup_export_file_title, exportPath, true, false)
        rows += BackupRow(
            RowKind.EXPORT,
            R.string.fork_backup_export_title,
            ConfigResults.exportRowSummary(res, state.exportSuccess, state.exportFailure, locale, zone),
            true,
            state.exportFailure?.op == ManualOp.EXPORT,
        )
        return rows
    }
}
