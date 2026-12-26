package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.ManualOp
import com.nutomic.syncthingandroid.backup.AutoBackupWriter
import com.nutomic.syncthingandroid.util.ConfigArchive
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class ConfigResultTest {

    private val uk = Locale.UK
    private val utc = TimeZone.getTimeZone("UTC")
    private lateinit var context: Context
    private lateinit var res: Resources
    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        res = context.resources
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
    }

    private fun at(day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.NOVEMBER, day, hour, minute)
        }.timeInMillis

    private val plenty = AutoBackupWriter.MIN_FREE_BYTES * 100

    private fun exportRow(success: Long, failure: AutoBackupPrefs.ManualFailure?) =
        ConfigResults.exportRowSummary(res, success, failure, uk, utc)

    // SPEC:ui-design:R32
    @Test
    fun classify_mapsEachCause() {
        val c = ConfigResults
        assertThat(c.classify(null, false, true, plenty)).isEqualTo(FailureReason.NO_STORAGE_ACCESS)
        assertThat(c.classify(IOException("x"), false, false, 0L)).isEqualTo(FailureReason.NO_STORAGE_ACCESS)
        assertThat(c.classify(IOException("x"), true, false, plenty)).isEqualTo(FailureReason.FOLDER_NOT_WRITABLE)
        assertThat(c.classify(IOException("write failed: ENOSPC (No space left on device)"), true, true, plenty))
            .isEqualTo(FailureReason.OUT_OF_SPACE)
        assertThat(c.classify(IOException("x"), true, true, AutoBackupWriter.MIN_FREE_BYTES - 1))
            .isEqualTo(FailureReason.OUT_OF_SPACE)
        assertThat(c.classify(IOException("x"), true, true, AutoBackupWriter.MIN_FREE_BYTES)).isNull()
        assertThat(c.classify(RuntimeException("ENOSPC"), true, true, plenty)).isNull()
        assertThat(c.classify(null, true, true, plenty)).isNull()
    }

    // SPEC:ui-design:R32
    @Test
    fun fromCheck_cannotOpenIsWrongPassword() {
        assertThat(ConfigResults.fromCheck(ConfigArchive.Check.CANNOT_OPEN))
            .isEqualTo(ConfigResult.WrongPassword)
        assertThat(ConfigResults.fromCheck(ConfigArchive.Check.OK)).isEqualTo(ConfigResult.Done)
        assertThat(ConfigResults.fromCheck(ConfigArchive.Check.DAMAGED))
            .isEqualTo(ConfigResult.Failed(FailureReason.CHECK_FAILED))
        assertThat(ConfigResults.fromCheck(ConfigArchive.Check.MISSING_REQUIRED_ENTRY))
            .isEqualTo(ConfigResult.Failed(FailureReason.CHECK_FAILED))
        assertThat(ConfigResults.fromCheck(ConfigArchive.Check.NOT_ENCRYPTED_BUT_PASSWORD_SET))
            .isEqualTo(ConfigResult.Failed(FailureReason.CHECK_FAILED))
    }

    // SPEC:ui-design:R32
    @Test
    fun fromRestoreCheck_unopenableAndNotEncryptedIsCheckFailed() {
        val cannotOpen = ConfigArchive.Check.CANNOT_OPEN
        val checkFailed = ConfigResult.Failed(FailureReason.CHECK_FAILED)
        // A corrupt unencrypted file, or an unreadable one (a truncated backup), never loops on
        // the password field, whatever password was typed or set.
        assertThat(ConfigResults.fromRestoreCheck(cannotOpen, false)).isEqualTo(checkFailed)
        assertThat(ConfigResults.fromRestoreCheck(cannotOpen, null)).isEqualTo(checkFailed)
        // An encrypted file still asks for its password, also when the field was left empty.
        assertThat(ConfigResults.fromRestoreCheck(cannotOpen, true)).isEqualTo(ConfigResult.WrongPassword)
        assertThat(ConfigResults.fromRestoreCheck(ConfigArchive.Check.OK, false)).isEqualTo(ConfigResult.Done)
    }

    // SPEC:ui-design:R32
    @Test
    fun exportRowSummary_successFailureAndNever() {
        val ok = at(18, 20, 31)
        assertThat(exportRow(ok, null)).isEqualTo("Last exported 18 Nov 2026, 20:31")
        assertThat(exportRow(0L, null)).isEqualTo("Not exported yet")
        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.EXPORT, FailureReason.NO_STORAGE_ACCESS)
        assertThat(exportRow(ok, AutoBackupPrefs.lastManualFailure(prefs)))
            .isEqualTo("Export failed: no storage access")
        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.EXPORT, null)
        assertThat(exportRow(ok, AutoBackupPrefs.lastManualFailure(prefs))).isEqualTo("Export failed")
        val reasons = mapOf(
            FailureReason.FOLDER_NOT_WRITABLE to "Export failed: can't write to the folder",
            FailureReason.OUT_OF_SPACE to "Export failed: phone storage is full",
            FailureReason.CHECK_FAILED to "Export failed: the file failed its check",
        )
        for ((reason, text) in reasons) {
            AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.EXPORT, reason)
            assertWithMessage(reason.name).that(exportRow(ok, AutoBackupPrefs.lastManualFailure(prefs)))
                .isEqualTo(text)
        }
    }

    // SPEC:ui-design:R32
    @Test
    fun restoreFromFileFailure_staysOffTheExportRow() {
        val ok = at(18, 20, 31)
        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.RESTORE, FailureReason.CHECK_FAILED)
        val failure = AutoBackupPrefs.lastManualFailure(prefs)
        assertThat(exportRow(ok, failure)).isEqualTo("Last exported 18 Nov 2026, 20:31")
        assertThat(ConfigResults.restoreFromFileRowSummary(res, "Internal storage/x/config.zip", failure))
            .isEqualTo("Restore failed: the file failed its check")
        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.RESTORE, null)
        assertThat(ConfigResults.restoreFromFileRowSummary(res, "p", AutoBackupPrefs.lastManualFailure(prefs)))
            .isEqualTo("Restore failed. Nothing changed.")

        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.EXPORT, FailureReason.OUT_OF_SPACE)
        assertThat(ConfigResults.restoreFromFileRowSummary(res, "Internal storage/x/config.zip",
            AutoBackupPrefs.lastManualFailure(prefs))).isEqualTo("Internal storage/x/config.zip")
        assertThat(ConfigResults.restoreFromFileRowSummary(res, "Internal storage/x/config.zip", null))
            .isEqualTo("Internal storage/x/config.zip")
    }

    // SPEC:ui-design:R32
    @Test
    fun restoreFromFileWrongPassword_rowReadsWrongPassword() {
        ConfigResults.recordRestoreFromFile(prefs, at(19, 8, 0), ConfigResult.WrongPassword)
        assertThat(ConfigResults.restoreFromFileRowSummary(res, "p", AutoBackupPrefs.lastManualFailure(prefs)))
            .isEqualTo("Restore failed: wrong password")
        // The export row is not touched by a restore failure.
        assertThat(exportRow(0, AutoBackupPrefs.lastManualFailure(prefs))).isEqualTo("Not exported yet")
    }

    // SPEC:ui-design:R32
    @Test
    fun fromCheck_missingFileIsOtherReason() {
        val result = ConfigResults.fromCheck(ConfigArchive.Check.MISSING_ZIP)
        assertThat(result).isEqualTo(ConfigResult.Failed(null))
        assertThat(ConfigResults.snackbar(res, result, export = false)).isEqualTo("Restore failed. Nothing changed.")
        assertThat(ConfigResults.snackbarAction(result)).isEqualTo(FixAction.OPEN_LOG)
    }

    private class Row(
        val result: ConfigResult,
        val export: Boolean,
        val text: String,
        val action: FixAction?,
    )

    // SPEC:ui-design:R32
    @Test
    fun snackbar_followsR32Table() {
        val rows = listOf(
            Row(ConfigResult.Done, true, "Configuration exported", null),
            Row(ConfigResult.Done, false, "Configuration restored", null),
            Row(ConfigResult.Failed(FailureReason.NO_STORAGE_ACCESS), true,
                "Export failed: no storage access", FixAction.ALLOW_STORAGE),
            Row(ConfigResult.Failed(FailureReason.FOLDER_NOT_WRITABLE), true,
                "Export failed: can't write to the folder", FixAction.CHANGE_FOLDER),
            Row(ConfigResult.Failed(FailureReason.OUT_OF_SPACE), true,
                "Export failed: phone storage is full", FixAction.OPEN_STORAGE_SETTINGS),
            Row(ConfigResult.Failed(FailureReason.CHECK_FAILED), true,
                "Export failed: the file failed its check", FixAction.OPEN_LOG),
            Row(ConfigResult.Failed(null), true, "Export failed", FixAction.OPEN_LOG),
            Row(ConfigResult.Failed(FailureReason.NO_STORAGE_ACCESS), false,
                "Restore failed: no storage access", FixAction.ALLOW_STORAGE),
            Row(ConfigResult.Failed(FailureReason.FOLDER_NOT_WRITABLE), false,
                "Restore failed: can't write to the folder", FixAction.CHANGE_FOLDER),
            Row(ConfigResult.Failed(FailureReason.OUT_OF_SPACE), false,
                "Restore failed: phone storage is full", FixAction.OPEN_STORAGE_SETTINGS),
            Row(ConfigResult.Failed(FailureReason.CHECK_FAILED), false,
                "Restore failed: the file failed its check", FixAction.OPEN_LOG),
            Row(ConfigResult.WrongPassword, false, "Restore failed: wrong password", null),
            // SPEC:auto-config-backup:R17: the fix is in the password dialog (remove the password).
            Row(ConfigResult.Failed(FailureReason.EXPORT_NOT_ENCRYPTED), false,
                "Restore failed: the export file is not encrypted, but a backup password is set",
                FixAction.CHANGE_PASSWORD),
            Row(ConfigResult.Failed(null), false, "Restore failed. Nothing changed.", FixAction.OPEN_LOG),
        )
        for (row in rows) {
            val name = "${row.result} export=${row.export}"
            assertWithMessage(name).that(ConfigResults.snackbar(res, row.result, row.export)).isEqualTo(row.text)
            assertWithMessage(name).that(ConfigResults.snackbarAction(row.result)).isEqualTo(row.action)
        }
    }

    // SPEC:ui-design:R32
    @Test
    fun exportFailure_survivesUntilNextSuccess() {
        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.EXPORT, FailureReason.OUT_OF_SPACE)

        val reread = PreferenceManager.getDefaultSharedPreferences(context)
        val failure = AutoBackupPrefs.lastManualFailure(reread)!!
        assertThat(failure.time).isEqualTo(at(19, 8, 0))
        assertThat(failure.op).isEqualTo(ManualOp.EXPORT)
        assertThat(failure.reason).isEqualTo(FailureReason.OUT_OF_SPACE)

        AutoBackupPrefs.recordRestoreFromFileSuccess(prefs)
        assertThat(AutoBackupPrefs.lastManualFailure(prefs)).isNotNull()

        AutoBackupPrefs.recordExportSuccess(prefs, at(20, 9, 0))
        assertThat(AutoBackupPrefs.lastManualFailure(prefs)).isNull()
        assertThat(prefs.getLong(AutoBackupPrefs.KEY_EXPORT_LAST_SUCCESS, 0L)).isEqualTo(at(20, 9, 0))
    }

    // SPEC:ui-design:R32
    @Test
    fun restoreFailure_clearedOnlyByRestoreSuccess() {
        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), ManualOp.RESTORE, null)
        AutoBackupPrefs.recordExportSuccess(prefs, at(20, 9, 0))
        assertThat(AutoBackupPrefs.lastManualFailure(prefs)).isNotNull()
        AutoBackupPrefs.recordRestoreFromFileSuccess(prefs)
        assertThat(AutoBackupPrefs.lastManualFailure(prefs)).isNull()
    }
}
