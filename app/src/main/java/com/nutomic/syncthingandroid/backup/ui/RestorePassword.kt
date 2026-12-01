package com.nutomic.syncthingandroid.backup.ui

import android.content.SharedPreferences
import com.nutomic.syncthingandroid.service.Constants

/** Password handling after a restore (spec auto-config-backup R17). */
object RestorePassword {

    /**
     * When no backup password was set before the restore and one was entered to open the archive,
     * the entered one becomes the backup password.
     */
    @JvmStatic
    fun adopt(prefs: SharedPreferences, entered: String?, setBefore: String) {
        if (setBefore.isEmpty() && !entered.isNullOrEmpty()) {
            prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, entered).commit()
        }
    }
}
