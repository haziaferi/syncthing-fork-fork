package com.nutomic.syncthingandroid.backup.ui

import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import java.io.File
import java.util.Locale
import java.util.TimeZone

/** Whether "Export configuration" asks first, and what it says (spec ui-design R32). */
object ExportConfirm {

    /** True when an export would replace an existing file. Reads the file: call it off the main thread. */
    @JvmStatic
    fun needed(zip: File): Boolean = zip.exists()

    /** The confirmation's body, naming the existing export's date and time. */
    @JvmStatic
    @JvmOverloads
    fun body(
        res: Resources,
        existingMillis: Long,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String = res.getString(
        R.string.fork_backup_export_confirm_body,
        BackupDates.dateTime(existingMillis, locale, zone),
    )
}
