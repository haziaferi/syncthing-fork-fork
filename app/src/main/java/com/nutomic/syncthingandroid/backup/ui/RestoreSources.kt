package com.nutomic.syncthingandroid.backup.ui

import android.content.SharedPreferences
import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.backup.AutoBackupWriter
import com.nutomic.syncthingandroid.backup.BackupFolder
import com.nutomic.syncthingandroid.backup.DeviceTag
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.util.ConfigArchive
import net.lingala.zip4j.exception.ZipException
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.TimeZone

/** Whose backup a restore row is, from the device tag in its name (spec auto-config-backup R12). */
enum class BackupOrigin { THIS_DEVICE, OTHER_DEVICE, UNTAGGED }

/**
 * One automatic backup in the restore list (spec ui-design R31). [newest] is true on this
 * phone's own newest backup only; [tag] is the device tag in the name, null when untagged.
 */
data class RestoreEntry(
    val file: File,
    val timeMillis: Long,
    val newest: Boolean,
    val origin: BackupOrigin = BackupOrigin.THIS_DEVICE,
    val tag: String? = null,
)

/** What the restore rows list and say (spec ui-design R28, R31). */
object RestoreSources {

    /**
     * Every automatic backup in the backup folder, newest first, each marked with whose it is
     * against [ownTag], this phone's device tag ([ownTag]; null when it cannot be read).
     */
    @JvmStatic
    fun list(prefs: SharedPreferences, sharedStorageRoot: File, ownTag: String?): List<RestoreEntry> {
        val files = BackupFolder.list(AutoBackupPrefs.backupFolder(prefs, sharedStorageRoot))
        val ownNewest = files.firstOrNull { ownTag != null && BackupFolder.tag(it) == ownTag }
        return files.map { file ->
            val tag = BackupFolder.tag(file)
            val origin = when {
                tag == null -> BackupOrigin.UNTAGGED
                tag == ownTag -> BackupOrigin.THIS_DEVICE
                else -> BackupOrigin.OTHER_DEVICE
            }
            RestoreEntry(file, BackupFolder.stampMillis(file), file == ownNewest, origin, tag)
        }
    }

    /** This phone's device tag, or null when its certificate cannot be read. Reads a file. */
    @JvmStatic
    fun ownTag(filesDir: File): String? = try {
        DeviceTag.of(File(filesDir, Constants.PUBLIC_KEY_FILE))
    } catch (e: IOException) {
        null
    }

    /** The second line of a restore row (spec ui-design R31), or null for none. */
    @JvmStatic
    fun rowSummary(res: Resources, entry: RestoreEntry): String? = when {
        entry.origin == BackupOrigin.OTHER_DEVICE ->
            res.getString(R.string.fork_backup_restore_other_device, entry.tag)
        entry.origin == BackupOrigin.UNTAGGED -> res.getString(R.string.fork_backup_restore_untagged)
        entry.newest -> res.getString(R.string.fork_backup_restore_newest)
        else -> null
    }

    /**
     * True when the confirmation needs a password field: none is set for an automatic backup,
     * or the set password (no password for the [exportFile] when none is set) does not open
     * it (spec R31). An export made without a password opens without one, whether or not a
     * password is set ([openPassword]). Reads the file: call it off the main thread.
     */
    @JvmStatic
    fun needsPassword(zip: File, setPassword: String, scratch: File, exportFile: Boolean): Boolean =
        // An automatic backup is always encrypted: with no password set the field always shows.
        (!exportFile && setPassword.isEmpty()) || ConfigArchive.check(
            zip, setPassword, AutoBackupWriter.REQUIRED_ENTRIES.toList(), scratch,
        ) == ConfigArchive.Check.CANNOT_OPEN

    /** How [zip]'s files are encrypted; null when it cannot be read. Reads the file. */
    private fun encryptionOf(zip: File): ConfigArchive.Encryption? = try {
        ConfigArchive.encryptionOf(zip)
    } catch (e: ZipException) {
        null
    }

    /**
     * Whether every file in [zip] is encrypted; null when it cannot be read. A zip with some
     * plaintext files is not encrypted. Reads the file.
     */
    @JvmStatic
    fun isEncrypted(zip: File): Boolean? = encryptionOf(zip)?.let { it == ConfigArchive.Encryption.ALL }

    /**
     * The password that opens [zip] for a restore with [password] entered or set: none for an
     * unencrypted export file. With a password set, [refusesUnencrypted] has already refused such
     * a file (spec auto-config-backup R17). Reads the file: call it off the main thread.
     */
    @JvmStatic
    fun openPassword(zip: File, password: String, exportFile: Boolean): String {
        if (!exportFile || password.isEmpty()) return password
        // Unreadable: the restore's own check reports it.
        return if (isEncrypted(zip) == false) "" else password
    }

    /**
     * Why the restore refuses [zip] for its encryption (backup R17), or null when it does not.
     * An automatic backup must be encrypted (the app writes them encrypted only, backup R05), and
     * so must the export file while a password is set ([passwordSet]), since every export made
     * with it is encrypted and an unencrypted one may have been put there by another app. A zip
     * with only some files encrypted is refused always: the app never writes one. An unreadable
     * file is left to the restore's own check. Reads the file.
     */
    @JvmStatic
    fun refusalReason(zip: File, exportFile: Boolean, passwordSet: Boolean): FailureReason? =
        when (encryptionOf(zip)) {
            ConfigArchive.Encryption.MIXED -> FailureReason.CHECK_FAILED
            ConfigArchive.Encryption.NONE -> when {
                !exportFile -> FailureReason.CHECK_FAILED
                passwordSet -> FailureReason.EXPORT_NOT_ENCRYPTED
                else -> null
            }
            ConfigArchive.Encryption.ALL, null -> null
        }

    /** True when the restore refuses [zip] for its encryption ([refusalReason]). Reads the file. */
    @JvmStatic
    fun refusesUnencrypted(zip: File, exportFile: Boolean, passwordSet: Boolean): Boolean =
        refusalReason(zip, exportFile, passwordSet) != null

    /**
     * A copy of [zip] in [dir], private to the app, or null when [zip] does not exist. The
     * restore checks and extracts the copy only: the original sits in shared storage, where
     * another app or a synced device could replace it between the check and the extraction.
     * Throws before copying when [zip] is larger than [availableBytes], by default what [dir] has
     * free less the margin the extraction keeps.
     */
    @JvmStatic
    @JvmOverloads
    @Throws(IOException::class)
    fun privateCopy(zip: File, dir: File, availableBytes: Long? = null): File? {
        if (!zip.isFile) return null
        dir.mkdirs()
        // A copy left behind by a restore the system killed is never read again. Restores run
        // one at a time, so nothing in here is in use.
        dir.listFiles()?.forEach { it.delete() }
        val available = availableBytes ?: (dir.usableSpace - ConfigArchive.FREE_SPACE_MARGIN_BYTES)
        if (zip.length() > available) {
            throw ConfigArchive.NotEnoughSpaceException(
                "the backup holds ${zip.length()} bytes, only ${maxOf(0L, available)} free")
        }
        val copy = File.createTempFile("restore-", ".zip", dir)
        try {
            zip.copyTo(copy, overwrite = true)
        } catch (e: IOException) {
            copy.delete()
            throw e
        }
        return copy
    }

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

    /**
     * Restoring needs only the service, not a running Syncthing: the restore stops Syncthing if it
     * runs and starts it afterwards when the run conditions allow (SPEC:auto-config-backup:R17).
     * The settings screens bind with BIND_AUTO_CREATE, so the service is missing only until the
     * binding connects.
     */
    @JvmStatic
    fun rowsEnabled(serviceBound: Boolean): Boolean = serviceBound
}
