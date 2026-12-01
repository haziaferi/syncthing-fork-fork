package com.nutomic.syncthingandroid.backup.ui

import android.content.res.Resources
import com.nutomic.syncthingandroid.R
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
