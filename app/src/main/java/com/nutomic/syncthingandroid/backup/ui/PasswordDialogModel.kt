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

/**
 * What a new password must meet before "Save" is enabled (spec ui-design R33): at least
 * [MIN_LENGTH] characters of any kind, typed the same twice. zip4j's AES key derivation is fixed
 * at 1,000 iterations, so a very short password is cheap to guess; and a mistyped one would lock
 * the user out of every backup made with it.
 */
object PasswordRules {
    const val MIN_LENGTH = 4

    enum class Problem { TOO_SHORT, MISMATCH }

    /** The first problem with [password] and its [confirm]ation, or null when it can be saved. */
    @JvmStatic
    fun problem(password: String, confirm: String): Problem? = when {
        password.length < MIN_LENGTH -> Problem.TOO_SHORT
        password != confirm -> Problem.MISMATCH
        else -> null
    }
}

/** What the dialog's buttons do (spec ui-design R33, auto-config-backup R19). */
object PasswordDialogActions {

    /** Writes the password. From the switch or the failure row it also turns automatic backup on. */
    @JvmStatic
    fun save(ctx: Context, prefs: SharedPreferences, password: String, from: OpenedFrom, clock: Clock) {
        if (password.length < PasswordRules.MIN_LENGTH) return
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
