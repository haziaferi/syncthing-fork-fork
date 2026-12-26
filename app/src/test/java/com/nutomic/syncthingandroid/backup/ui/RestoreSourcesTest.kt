package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupWriter
import com.nutomic.syncthingandroid.backup.BackupFolder
import com.nutomic.syncthingandroid.backup.DeviceTagTest
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.util.ConfigArchive
import com.nutomic.syncthingandroid.util.ConfigArchiveTest
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RestoreSourcesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private companion object {
        const val OWN = "NC3LI5P"
    }

    private val utc = TimeZone.getTimeZone("UTC")
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var storage: File
    private lateinit var folder: File
    private lateinit var source: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
        storage = tmp.newFolder("storage")
        folder = File(storage, AutoBackupPrefs.DEFAULT_REL_FOLDER).apply { mkdirs() }
        source = tmp.newFolder("source")
        File(source, Constants.CONFIG_FILE).writeText("<configuration/>")
        File(source, Constants.PUBLIC_KEY_FILE).writeText("CERT")
        File(source, Constants.PRIVATE_KEY_FILE).writeText("KEY")
    }

    private fun at(day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.NOVEMBER, day, hour, minute)
        }.timeInMillis

    private fun backup(millis: Long, password: String = "", tag: String? = OWN): File {
        val target = BackupFolder.nextFile(folder, tag, millis)
        ConfigArchive.writeZip(
            target,
            AutoBackupWriter.REQUIRED_ENTRIES.map { File(source, it) },
            password,
        )
        return target
    }

    private fun entry(file: File, millis: Long = 0, newest: Boolean = false) =
        RestoreEntry(file, millis, newest)

    // SPEC:ui-design:R31
    @Test
    fun list_newestFirstOnlyAutomaticBackups() {
        val old = backup(at(20, 10, 0))
        val newest = backup(at(24, 21, 40))
        val middle = backup(at(22, 8, 5))
        File(folder, "config.zip").writeText("manual")
        File(folder, "config-auto-20261125T100000Z.zip.tmp").writeText("partial")

        val list = RestoreSources.list(prefs, storage, OWN)

        assertThat(list.map { it.file }).containsExactly(newest, middle, old).inOrder()
        assertThat(list.map { it.newest }).containsExactly(true, false, false).inOrder()
        assertThat(list.map { it.timeMillis })
            .containsExactly(at(24, 21, 40), at(22, 8, 5), at(20, 10, 0)).inOrder()
    }

    // SPEC:ui-design:R31
    @Test
    fun list_noFolderGivesNothing() {
        folder.deleteRecursively()
        assertThat(RestoreSources.list(prefs, storage, OWN)).isEmpty()
    }

    // SPEC:ui-design:R31 ("Newest" is this phone's own; other phones' and untagged rows say so)
    @Test
    fun list_marksOriginAndOwnNewest() {
        val ownOld = backup(at(20, 10, 0))
        val ownNewest = backup(at(22, 10, 0))
        val untagged = backup(at(23, 10, 0), tag = null)
        val other = backup(at(24, 10, 0), tag = "ABCDEFG")

        val list = RestoreSources.list(prefs, storage, OWN)

        assertThat(list.map { it.file }).containsExactly(other, untagged, ownNewest, ownOld).inOrder()
        assertThat(list.map { it.origin }).containsExactly(
            BackupOrigin.OTHER_DEVICE, BackupOrigin.UNTAGGED, BackupOrigin.THIS_DEVICE, BackupOrigin.THIS_DEVICE,
        ).inOrder()
        assertThat(list.map { it.newest }).containsExactly(false, false, true, false).inOrder()

        val res = context.resources
        assertThat(list.map { RestoreSources.rowSummary(res, it) }).containsExactly(
            "From another device (ABCDEFG)", "No device tag", "Newest", null,
        ).inOrder()
    }

    // SPEC:ui-design:R31
    @Test
    fun list_ownTagUnreadable_noRowIsNewest() {
        backup(at(20, 10, 0))
        val list = RestoreSources.list(prefs, storage, null)
        assertThat(list.single().origin).isEqualTo(BackupOrigin.OTHER_DEVICE)
        assertThat(list.single().newest).isFalse()
    }

    // SPEC:ui-design:R31
    @Test
    fun ownTag_readsCertificate_orNull() {
        val files = tmp.newFolder("files")
        assertThat(RestoreSources.ownTag(files)).isNull()
        File(files, Constants.PUBLIC_KEY_FILE).writeText(DeviceTagTest.fixtureCertPem())
        assertThat(RestoreSources.ownTag(files)).isEqualTo(DeviceTagTest.FIXTURE_TAG)
    }

    // SPEC:ui-design:R28
    @Test
    fun restoreRowSummary_countAndNewestDate() {
        val entries = listOf(
            entry(File("a"), at(20, 9, 0), true),
            entry(File("b"), at(19, 9, 0)),
            entry(File("c"), at(18, 9, 0)),
            entry(File("d"), at(17, 9, 0)),
            entry(File("e"), at(16, 9, 0)),
        )
        assertThat(RestoreSources.restoreRowSummary(context.resources, entries, Locale.UK, utc))
            .isEqualTo("5 automatic backups, newest 20 Nov 2026")
        assertThat(RestoreSources.restoreRowSummary(context.resources, entries.take(1), Locale.UK, utc))
            .isEqualTo("1 automatic backup, from 20 Nov 2026")
    }

    // SPEC:ui-design:R28
    @Test
    fun restoreRowSummary_none() {
        assertThat(RestoreSources.restoreRowSummary(context.resources, emptyList()))
            .isEqualTo("No automatic backups yet")
    }

    // SPEC:ui-design:R31
    @Test
    fun emptyText_namesTheFolder() {
        assertThat(RestoreSources.emptyText(context.resources, "backups/syncthing/auto")).isEqualTo(
            "No backups in Internal storage/backups/syncthing/auto. " +
                "Copy your backup files there, or restore from an export file.",
        )
    }

    // SPEC:ui-design:R28
    @Test
    fun displayPath_prefixesInternalStorage() {
        assertThat(RestoreSources.displayPath(context.resources, "backups/syncthing/auto"))
            .isEqualTo("Internal storage/backups/syncthing/auto")
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun rowsEnabled_wheneverTheServiceIsBound() {
        assertThat(RestoreSources.rowsEnabled(true)).isTrue()
        assertThat(RestoreSources.rowsEnabled(false)).isFalse()
    }

    // SPEC:ui-design:R31
    @Test
    fun needsPassword_whenNoneSet() {
        val zip = backup(at(20, 10, 0), "old")
        assertThat(RestoreSources.needsPassword(zip, "", tmp.newFolder("scratch"), false)).isTrue()
    }

    /**
     * With a backup password set, every export the app writes is encrypted, so an unencrypted
     * export file may have been replaced by another app: it is refused, as upstream did.
     */
    // SPEC:auto-config-backup:R17
    @Test
    fun unencryptedExportWithPasswordSet_isRefused() {
        val zip = backup(at(20, 10, 0), "")
        assertThat(RestoreSources.refusesUnencrypted(zip, true, true)).isTrue()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun unencryptedExportWithNoPasswordSet_restoresWithoutOne() {
        val zip = backup(at(20, 10, 0), "")
        val scratch = tmp.newFolder("scratch")
        assertThat(RestoreSources.refusesUnencrypted(zip, true, false)).isFalse()
        assertThat(RestoreSources.needsPassword(zip, "", scratch, true)).isFalse()
        assertThat(ConfigArchive.check(zip, "", AutoBackupWriter.REQUIRED_ENTRIES.toList(), scratch))
            .isEqualTo(ConfigArchive.Check.OK)
    }

    // SPEC:auto-config-backup:R17 (an unencrypted automatic backup is refused)
    @Test
    fun unencryptedAutomaticBackup_isRefused() {
        val zip = backup(at(20, 10, 0), "")
        val scratch = tmp.newFolder("scratch")
        assertThat(RestoreSources.refusesUnencrypted(zip, false, true)).isTrue()
        assertThat(RestoreSources.refusesUnencrypted(zip, false, false)).isTrue()
        assertThat(RestoreSources.openPassword(zip, "pw", false)).isEqualTo("pw")
        // With no password set the field shows, as for any automatic backup.
        assertThat(RestoreSources.needsPassword(zip, "", scratch, false)).isTrue()
        // The same file as the export file is refused only while a password is set.
        assertThat(RestoreSources.refusesUnencrypted(zip, true, false)).isFalse()
        // An encrypted automatic backup is not refused.
        assertThat(RestoreSources.refusesUnencrypted(backup(at(21, 10, 0), "pw"), false, true)).isFalse()
    }

    /** Encrypted keys copied from a real backup beside a plaintext config.xml someone else wrote. */
    private fun mixedBackup(millis: Long): File {
        val target = backup(millis, "pw")
        File(source, Constants.CONFIG_FILE).writeText("<configuration><device id=\"OTHER\"/></configuration>")
        ZipFile(target, "pw".toCharArray()).use { zip ->
            zip.removeFile(Constants.CONFIG_FILE)
            zip.addFile(File(source, Constants.CONFIG_FILE), ZipParameters().apply { isEncryptFiles = false })
        }
        return target
    }

    /**
     * An archive with one plaintext entry is refused everywhere, whether a password is set or
     * not: the app never writes one, so someone else did (backup R17).
     */
    // SPEC:auto-config-backup:R17
    @Test
    fun mixedArchive_isRefused_asAutomaticBackupAndAsExportFile() {
        val zip = mixedBackup(at(20, 10, 0))
        assertThat(RestoreSources.isEncrypted(zip)).isFalse()
        assertThat(RestoreSources.refusesUnencrypted(zip, false, true)).isTrue()
        assertThat(RestoreSources.refusesUnencrypted(zip, true, true)).isTrue()
        assertThat(RestoreSources.refusesUnencrypted(zip, true, false)).isTrue()
        // Not "the export file is not encrypted, but a password is set": part of it is.
        assertThat(RestoreSources.refusalReason(zip, true, true)).isEqualTo(FailureReason.CHECK_FAILED)
        assertThat(RestoreSources.refusalReason(backup(at(21, 10, 0), ""), true, true))
            .isEqualTo(FailureReason.EXPORT_NOT_ENCRYPTED)
        assertThat(RestoreSources.refusalReason(backup(at(22, 10, 0), "pw"), false, true)).isNull()
    }

    /** The restore reads a private copy, so a file swapped after the checks is not what it extracts. */
    // SPEC:auto-config-backup:R17
    @Test
    fun privateCopy_isUnchangedWhenTheOriginalIsReplaced() {
        val zip = backup(at(20, 10, 0), "pw")
        val bytes = zip.readBytes()
        val copy = RestoreSources.privateCopy(zip, tmp.newFolder("cache"))!!
        zip.writeBytes(byteArrayOf(1, 2, 3))
        assertThat(copy.readBytes()).isEqualTo(bytes)
        assertThat(RestoreSources.privateCopy(File(folder, "missing.zip"), tmp.newFolder("cache2"))).isNull()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun privateCopy_removesCopiesLeftByAnEarlierRestore() {
        val dir = tmp.newFolder("cache")
        val left = File(dir, "restore-left.zip").apply { writeBytes(byteArrayOf(1)) }
        val copy = RestoreSources.privateCopy(backup(at(20, 10, 0), "pw"), dir)!!
        assertThat(left.exists()).isFalse()
        assertThat(dir.listFiles()!!.toList()).containsExactly(copy)
    }

    // SPEC:ui-design:R32
    @Test
    fun privateCopy_largerThanTheFreeSpace_isRefusedBeforeItIsWritten() {
        val zip = backup(at(20, 10, 0), "pw")
        val dir = tmp.newFolder("cache")
        assertThrows(ConfigArchive.NotEnoughSpaceException::class.java) {
            RestoreSources.privateCopy(zip, dir, zip.length() - 1)
        }
        assertThat(dir.list()).isEmpty()
        assertThat(RestoreSources.privateCopy(zip, dir, zip.length())).isNotNull()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun encryptedFile_opensWithTheGivenPassword() {
        val zip = backup(at(20, 10, 0), "pw")
        assertThat(RestoreSources.openPassword(zip, "pw", true)).isEqualTo("pw")
        assertThat(RestoreSources.openPassword(zip, "", true)).isEmpty()
    }

    // SPEC:ui-design:R31
    @Test
    fun needsPassword_falseWhenNoneSetAndFileUnencrypted() {
        val zip = backup(at(20, 10, 0), "")
        assertThat(RestoreSources.needsPassword(zip, "", tmp.newFolder("scratch"), true)).isFalse()
    }

    // SPEC:ui-design:R31
    @Test
    fun needsPassword_whenSetOneDoesNotOpen() {
        val zip = backup(at(20, 10, 0), "old")
        assertThat(RestoreSources.needsPassword(zip, "new", tmp.newFolder("scratch"), false)).isTrue()
    }

    // SPEC:ui-design:R31
    @Test
    fun needsPassword_falseWhenItOpens() {
        val zip = backup(at(20, 10, 0), "same")
        assertThat(RestoreSources.needsPassword(zip, "same", tmp.newFolder("scratch"), false)).isFalse()
    }

    // SPEC:ui-design:R31
    @Test
    fun needsPassword_falseWhenItOpensOnAFullPhone() {
        val zip = backup(at(20, 10, 0), "same")
        // Nothing can be written there, as with no storage left.
        val unusable = File(tmp.newFile("not-a-folder"), "scratch")
        assertThat(RestoreSources.needsPassword(zip, "same", unusable, false)).isFalse()
    }

    // SPEC:ui-design:R31 (another password would not open a damaged backup)
    @Test
    fun needsPassword_falseWhenDamaged() {
        val zip = backup(at(20, 10, 0), "same")
        ConfigArchiveTest.damageEntry(zip, Constants.PUBLIC_KEY_FILE)
        assertThat(RestoreSources.needsPassword(zip, "same", tmp.newFolder("scratch"), false)).isFalse()
    }

    // SPEC:ui-design:R31
    @Test
    fun stampMillis_parsesUtcNameAndSuffix() {
        val t = at(24, 21, 40) + 5_000
        assertThat(BackupFolder.stampMillis(File("config-auto-20261124T214005Z.zip"))).isEqualTo(t)
        assertThat(BackupFolder.stampMillis(File("config-auto-20261124T214005Z-2.zip"))).isEqualTo(t)
        assertThat(BackupFolder.stampMillis(File("config.zip"))).isEqualTo(-1)
        assertThat(BackupFolder.stampMillis(File("config-auto-20261324T214005Z.zip"))).isEqualTo(-1)
        assertThat(BackupFolder.stampMillis(File("config-auto-20261124T214005Z.zip.tmp"))).isEqualTo(-1)
    }
}
