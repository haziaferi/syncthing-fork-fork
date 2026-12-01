package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupScheduler
import com.nutomic.syncthingandroid.backup.Clock
import com.nutomic.syncthingandroid.service.Constants

/** Where the password dialog was opened from (spec ui-design R33). */
enum class OpenedFrom { SWITCH, FAILURE_ROW, PASSWORD_ROW }

/** What the password dialog shows (spec ui-design R33). */
data class PasswordDialogModel(
    @StringRes val title: Int,
    val needsPasswordLine: Boolean,
    val showRemove: Boolean,
) {
    companion object {
        @JvmStatic
        fun of(passwordSet: Boolean, from: OpenedFrom): PasswordDialogModel {
            val asksForPassword = !passwordSet && from != OpenedFrom.PASSWORD_ROW
            return PasswordDialogModel(
                title = if (asksForPassword) R.string.fork_backup_password_set_title
                else R.string.fork_backup_password_title,
                needsPasswordLine = asksForPassword,
                showRemove = passwordSet,
            )
        }
    }
}

/** What the dialog's buttons do (spec ui-design R33, auto-config-backup R19). */
object PasswordDialogActions {

    /** Writes the password. From the switch or the failure row it also turns automatic backup on. */
    @JvmStatic
    fun save(ctx: Context, prefs: SharedPreferences, password: String, from: OpenedFrom, clock: Clock) {
        if (password.isEmpty()) return
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, password).commit()
        if (from != OpenedFrom.PASSWORD_ROW) {
            AutoBackupPrefs.setEnabled(prefs, true)
        }
        // Storage access plays no part in a PASSWORD_REMOVED fix.
        if (AutoBackupPrefs.lastFailure(prefs)?.reason == AutoBackupPrefs.FailureReason.PASSWORD_REMOVED) {
            AutoBackupScheduler.backupAfterFix(ctx, clock, true)
        }
    }

    /** Clears the password; the scheduler's listener turns the feature off (backup R19). */
    @JvmStatic
    fun remove(prefs: SharedPreferences) {
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "").commit()
    }
}
