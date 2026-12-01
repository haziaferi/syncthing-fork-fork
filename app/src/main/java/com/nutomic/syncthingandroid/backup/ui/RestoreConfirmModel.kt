package com.nutomic.syncthingandroid.backup.ui

import android.content.SharedPreferences
import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.Constants
import java.util.Locale
import java.util.TimeZone

/** What the restore confirmation shows (spec ui-design R31). */
data class RestoreConfirmModel(
    val body: String,
    val showPassword: Boolean,
    val showHelper: Boolean,
) {
    companion object {
        /**
         * The body names the time of the backup. The password field shows when the set password
         * does not open it (or none is set); the helper shows when none is set.
         */
        @JvmStatic
        @JvmOverloads
        fun of(
            res: Resources,
            entryTime: Long,
            needsPassword: Boolean,
            passwordSet: Boolean,
            locale: Locale = Locale.getDefault(),
            zone: TimeZone = TimeZone.getDefault(),
        ): RestoreConfirmModel = RestoreConfirmModel(
            body = res.getString(
                R.string.fork_backup_restore_confirm_body,
                BackupDates.dateTime(entryTime, locale, zone),
            ),
            showPassword = needsPassword,
            showHelper = needsPassword && !passwordSet,
        )
    }
}

/** The words and the theme after a restore (spec ui-design R31, R32). */
object RestoreOutcome {

    /** A restore from the list says "Backup restored"; one from the export file says "Configuration restored". */
    @JvmStatic
    fun resultText(res: Resources, result: ConfigResult, fromExportFile: Boolean): String =
        if (result == ConfigResult.Done && !fromExportFile) res.getString(R.string.fork_backup_restored)
        else ConfigResults.snackbar(res, result, false)

    /** The theme mode stored by the restored config; follows the system when absent or unreadable. */
    @JvmStatic
    fun themeMode(prefs: SharedPreferences): Int {
        val fallback = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        return try {
            prefs.getString(Constants.PREF_APP_THEME, null)?.toIntOrNull() ?: fallback
        } catch (e: ClassCastException) {
            prefs.getInt(Constants.PREF_APP_THEME, fallback)
        }
    }
}
