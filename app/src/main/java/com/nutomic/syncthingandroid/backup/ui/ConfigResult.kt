package com.nutomic.syncthingandroid.backup.ui

import android.content.SharedPreferences
import android.content.res.Resources
import androidx.annotation.StringRes
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.ManualFailure
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.ManualOp
import com.nutomic.syncthingandroid.backup.AutoBackupWriter
import com.nutomic.syncthingandroid.util.ConfigArchive
import java.io.IOException
import java.util.Locale
import java.util.TimeZone

/** Result of a manual export or restore from the export file (spec ui-design R32). */
sealed interface ConfigResult {
    object Done : ConfigResult
    object WrongPassword : ConfigResult
    data class Failed(val reason: FailureReason?) : ConfigResult
}

object ConfigResults {

    @JvmStatic
    fun classify(
        e: Throwable?,
        haveStorageAccess: Boolean,
        folderWritable: Boolean,
        freeBytes: Long,
    ): FailureReason? = when {
        !haveStorageAccess -> FailureReason.NO_STORAGE_ACCESS
        !folderWritable -> FailureReason.FOLDER_NOT_WRITABLE
        (e is IOException && e.message?.contains("ENOSPC") == true) ||
            freeBytes < AutoBackupWriter.MIN_FREE_BYTES -> FailureReason.OUT_OF_SPACE
        else -> null
    }

    @JvmStatic
    fun fromCheck(check: ConfigArchive.Check): ConfigResult = when (check) {
        ConfigArchive.Check.OK -> ConfigResult.Done
        ConfigArchive.Check.CANNOT_OPEN -> ConfigResult.WrongPassword
        ConfigArchive.Check.MISSING_ZIP -> ConfigResult.Failed(null)
        ConfigArchive.Check.DAMAGED,
        ConfigArchive.Check.MISSING_REQUIRED_ENTRY,
        ConfigArchive.Check.NOT_ENCRYPTED_BUT_PASSWORD_SET -> ConfigResult.Failed(FailureReason.CHECK_FAILED)
    }

    /**
     * [fromCheck] for a restore; [encrypted] is null when unknown. A file that does not open and
     * is not known to be encrypted is broken, not locked, whatever password was used: it fails
     * its check rather than asking for a password again.
     */
    @JvmStatic
    fun fromRestoreCheck(check: ConfigArchive.Check, encrypted: Boolean?): ConfigResult =
        if (check == ConfigArchive.Check.CANNOT_OPEN && encrypted != true) {
            ConfigResult.Failed(FailureReason.CHECK_FAILED)
        } else {
            fromCheck(check)
        }

    @StringRes
    private fun reasonText(reason: FailureReason?): Int? = when (reason) {
        FailureReason.NO_STORAGE_ACCESS -> R.string.fork_backup_reason_no_storage
        FailureReason.FOLDER_NOT_WRITABLE -> R.string.fork_backup_reason_folder
        FailureReason.OUT_OF_SPACE -> R.string.fork_backup_reason_space
        FailureReason.CHECK_FAILED -> R.string.fork_backup_reason_check
        FailureReason.EXPORT_NOT_ENCRYPTED -> R.string.fork_backup_reason_export_not_encrypted
        else -> null
    }

    private fun failed(res: Resources, export: Boolean, reason: FailureReason?): String {
        val text = reasonText(reason)
        return when {
            export && text != null ->
                res.getString(R.string.fork_backup_export_failed_reason, res.getString(text))
            export -> res.getString(R.string.fork_backup_export_failed)
            text != null ->
                res.getString(R.string.fork_backup_restore_failed_reason, res.getString(text))
            else -> res.getString(R.string.fork_backup_restore_failed)
        }
    }

    @JvmStatic
    @JvmOverloads
    fun exportRowSummary(
        res: Resources,
        success: Long,
        failure: ManualFailure?,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String = when {
        failure != null && failure.op == ManualOp.EXPORT -> failed(res, true, failure.reason)
        success > 0 -> res.getString(R.string.fork_backup_export_last, BackupDates.dateTime(success, locale, zone))
        else -> res.getString(R.string.fork_backup_export_never)
    }

    /** Remembers the outcome of a restore from the export file for its row (spec R32). */
    @JvmStatic
    fun recordRestoreFromFile(prefs: SharedPreferences, now: Long, result: ConfigResult) {
        when (result) {
            ConfigResult.Done -> AutoBackupPrefs.recordRestoreFromFileSuccess(prefs)
            ConfigResult.WrongPassword -> AutoBackupPrefs.recordRestoreWrongPassword(prefs, now)
            is ConfigResult.Failed -> AutoBackupPrefs.recordManualFailure(prefs, now, ManualOp.RESTORE, result.reason)
        }
    }

    @JvmStatic
    fun restoreFromFileRowSummary(res: Resources, path: String, failure: ManualFailure?): String = when {
        failure == null || failure.op != ManualOp.RESTORE -> path
        failure.wrongPassword -> res.getString(R.string.fork_backup_restore_wrong_password)
        else -> failed(res, false, failure.reason)
    }

    @JvmStatic
    fun snackbar(res: Resources, result: ConfigResult, export: Boolean): String = when (result) {
        ConfigResult.Done -> res.getString(
            if (export) R.string.fork_backup_exported else R.string.fork_backup_restored_from_file)
        ConfigResult.WrongPassword -> res.getString(R.string.fork_backup_restore_wrong_password)
        is ConfigResult.Failed -> failed(res, export, result.reason)
    }

    @JvmStatic
    fun snackbarAction(result: ConfigResult): FixAction? = when (result) {
        ConfigResult.Done, ConfigResult.WrongPassword -> null
        is ConfigResult.Failed ->
            if (reasonText(result.reason) == null) FixAction.OPEN_LOG else AutoBackupStatus.fixFor(result.reason!!)
    }
}
