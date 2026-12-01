package com.nutomic.syncthingandroid.backup.ui

import android.content.SharedPreferences
import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupWriter
import com.nutomic.syncthingandroid.backup.BackupFolder
import com.nutomic.syncthingandroid.util.ConfigArchive
import java.io.File
import java.util.Locale
import java.util.TimeZone

/** One automatic backup in the restore list; [newest] is true on the first (spec ui-design R31). */
data class RestoreEntry(val file: File, val timeMillis: Long, val newest: Boolean)

/** What the restore rows list and say (spec ui-design R28, R31). */
object RestoreSources {

    /** The automatic backups in the backup folder, newest first. */
    @JvmStatic
    fun list(prefs: SharedPreferences, sharedStorageRoot: File): List<RestoreEntry> =
        BackupFolder.list(AutoBackupPrefs.backupFolder(prefs, sharedStorageRoot))
            .mapIndexed { i, file -> RestoreEntry(file, BackupFolder.stampMillis(file), i == 0) }

    /**
     * True when the confirmation needs a password field: the set password, or no password when
     * none is set, does not open this backup (spec R31). An export made without a password
     * opens without one. Reads the file: call it off the main thread.
     */
    @JvmStatic
    fun needsPassword(zip: File, setPassword: String, scratch: File): Boolean =
        ConfigArchive.check(
            zip, setPassword, AutoBackupWriter.REQUIRED_ENTRIES.toList(), scratch,
        ) == ConfigArchive.Check.CANNOT_OPEN

    @JvmStatic
    @JvmOverloads
    fun restoreRowSummary(
        res: Resources,
        entries: List<RestoreEntry>,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String {
        if (entries.isEmpty()) return res.getString(R.string.fork_backup_restore_none)
        val newest = BackupDates.date(entries.first().timeMillis, locale, zone)
        return res.getQuantityString(R.plurals.fork_backup_restore_count, entries.size, entries.size, newest)
    }

    @JvmStatic
    fun emptyText(res: Resources, relFolder: String): String =
        res.getString(R.string.fork_backup_restore_empty, displayPath(res, relFolder))

    @JvmStatic
    fun displayPath(res: Resources, relPath: String): String =
        res.getString(R.string.fork_backup_internal_path, relPath)

    @JvmStatic
    fun rowsEnabled(serviceRunning: Boolean): Boolean = serviceRunning

    @JvmStatic
    fun disabledSummary(res: Resources): String = res.getString(R.string.fork_settings_needs_syncthing)
}
