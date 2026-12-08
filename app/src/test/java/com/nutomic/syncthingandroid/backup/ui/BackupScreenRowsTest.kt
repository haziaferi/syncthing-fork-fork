package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.ManualOp
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class BackupScreenRowsTest {

    private val uk = Locale.UK
    private val utc = TimeZone.getTimeZone("UTC")
    private lateinit var res: Resources
    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        res = context.resources
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
    }

    private fun at(day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.NOVEMBER, day, hour, minute)
        }.timeInMillis

    private fun state(
        lastSuccess: Long = at(20, 9, 14),
        failure: AutoBackupPrefs.Failure? = null,
        passwordSet: Boolean = true,
        entries: List<RestoreEntry> = listOf(RestoreEntry(File("a"), at(20, 9, 14), true)),
        exportSuccess: Long = at(18, 20, 31),
        exportFailure: AutoBackupPrefs.ManualFailure? = null,
        serviceBound: Boolean = true,
    ) = BackupScreenState(
        enabled = true,
        lastSuccess = lastSuccess,
        changeWaiting = false,
        failure = failure,
        relFolder = AutoBackupPrefs.DEFAULT_REL_FOLDER,
        passwordSet = passwordSet,
        entries = entries,
        exportRelPath = "backups/syncthing/config.zip",
        exportSuccess = exportSuccess,
        exportFailure = exportFailure,
        serviceBound = serviceBound,
    )

    private fun build(s: BackupScreenState) = BackupScreenRows.build(res, s, uk, utc)

    private fun row(rows: List<BackupRow>, kind: RowKind) = rows.single { it.kind == kind }

    private fun failure(reason: FailureReason, time: Long): AutoBackupPrefs.Failure? {
        AutoBackupPrefs.recordFailure(prefs, time, reason)
        return AutoBackupPrefs.lastFailure(prefs)
    }

    private fun manualFailure(op: ManualOp, reason: FailureReason?): AutoBackupPrefs.ManualFailure? {
        AutoBackupPrefs.recordManualFailure(prefs, at(19, 8, 0), op, reason)
        return AutoBackupPrefs.lastManualFailure(prefs)
    }

    // SPEC:ui-design:R28
    @Test
    fun build_rowsInR28Order() {
        val failing = state(failure = failure(FailureReason.NO_STORAGE_ACCESS, at(21, 10, 2)))
        assertThat(build(failing).map { it.kind }).containsExactly(
            RowKind.DESCRIPTION, RowKind.SWITCH, RowKind.FAILURE, RowKind.FOLDER, RowKind.PASSWORD,
            RowKind.RESTORE, RowKind.RESTORE_FROM_FILE, RowKind.EXPORT_FILE, RowKind.EXPORT,
        ).inOrder()

        assertThat(build(state()).map { it.kind }).containsExactly(
            RowKind.DESCRIPTION, RowKind.SWITCH, RowKind.FOLDER, RowKind.PASSWORD,
            RowKind.RESTORE, RowKind.RESTORE_FROM_FILE, RowKind.EXPORT_FILE, RowKind.EXPORT,
        ).inOrder()

        // A failure older than the last good backup has no row (R30).
        val old = state(failure = failure(FailureReason.NO_STORAGE_ACCESS, at(19, 10, 2)))
        assertThat(build(old).map { it.kind }).doesNotContain(RowKind.FAILURE)
    }

    // SPEC:ui-design:R28
    @Test
    fun build_usesR28Words() {
        val rows = build(state())
        assertThat(row(rows, RowKind.DESCRIPTION).summary).isEqualTo(
            "Backups hold your device ID, folders, devices and app settings, never your synced files.")
        assertThat(res.getString(row(rows, RowKind.SWITCH).title)).isEqualTo("Back up automatically")
        assertThat(row(rows, RowKind.SWITCH).summary).isEqualTo("Up to date · last backup 20 Nov 2026, 09:14")
        assertThat(res.getString(row(rows, RowKind.FOLDER).title)).isEqualTo("Backup folder")
        assertThat(row(rows, RowKind.FOLDER).summary)
            .isEqualTo("Internal storage/backups/syncthing/auto · keeps 5")
        assertThat(res.getString(row(rows, RowKind.PASSWORD).title)).isEqualTo("Backup password")
        assertThat(row(rows, RowKind.PASSWORD).summary)
            .isEqualTo("Set · protects the device key in every backup")
        assertThat(row(build(state(passwordSet = false)), RowKind.PASSWORD).summary)
            .isEqualTo("Not set · exports are not encrypted, so other apps can read the device key")
        assertThat(res.getString(row(rows, RowKind.RESTORE).title)).isEqualTo("Restore a backup")
        assertThat(row(rows, RowKind.RESTORE).summary).isEqualTo("1 automatic backup, from 20 Nov 2026")
        assertThat(row(build(state(entries = emptyList())), RowKind.RESTORE).summary)
            .isEqualTo("No automatic backups yet")
        assertThat(res.getString(row(rows, RowKind.RESTORE_FROM_FILE).title))
            .isEqualTo("Restore from export file")
        assertThat(row(rows, RowKind.RESTORE_FROM_FILE).summary)
            .isEqualTo("Internal storage/backups/syncthing/config.zip")
        assertThat(res.getString(row(rows, RowKind.EXPORT_FILE).title)).isEqualTo("Export file")
        assertThat(row(rows, RowKind.EXPORT_FILE).summary)
            .isEqualTo("Internal storage/backups/syncthing/config.zip")
        assertThat(res.getString(row(rows, RowKind.EXPORT).title)).isEqualTo("Export configuration")
        assertThat(row(rows, RowKind.EXPORT).summary).isEqualTo("Last exported 18 Nov 2026, 20:31")
        assertThat(row(build(state(exportSuccess = 0L)), RowKind.EXPORT).summary).isEqualTo("Not exported yet")
        assertThat(rows.all { it.enabled && !it.error }).isTrue()
    }

    // SPEC:ui-design:R30
    @Test
    fun build_failureRowShowsReasonAndLastTry() {
        val rows = build(state(failure = failure(FailureReason.FOLDER_NOT_WRITABLE, at(21, 10, 2))))
        val failureRow = row(rows, RowKind.FAILURE)
        assertThat(res.getString(failureRow.title)).isEqualTo("Backup failed: can't write to the backup folder")
        assertThat(failureRow.summary).isEqualTo("Last tried 21 Nov 2026, 10:02")
        assertThat(failureRow.error).isTrue()
        assertThat(row(rows, RowKind.SWITCH).summary).isEqualTo("Last backup 20 Nov 2026, 09:14")
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun build_restoreRowsNeedOnlyTheService() {
        val failed = manualFailure(ManualOp.RESTORE, FailureReason.CHECK_FAILED)
        val bound = build(state(exportFailure = failed))
        val unbound = build(state(serviceBound = false, exportFailure = failed))
        for (kind in listOf(RowKind.RESTORE, RowKind.RESTORE_FROM_FILE)) {
            assertThat(row(bound, kind).enabled).isTrue()
            // Until the binding connects the rows wait, keeping their own words.
            assertThat(row(unbound, kind).enabled).isFalse()
            assertThat(row(unbound, kind).summary).isEqualTo(row(bound, kind).summary)
            assertThat(row(unbound, kind).error).isEqualTo(row(bound, kind).error)
        }
        assertThat(row(bound, RowKind.RESTORE).summary).isNotEqualTo("Available while Syncthing runs")
        assertThat(unbound.filter { it.kind != RowKind.RESTORE && it.kind != RowKind.RESTORE_FROM_FILE }
            .all { it.enabled }).isTrue()
    }

    // SPEC:ui-design:R32
    @Test
    fun build_exportFailureInErrorColour() {
        val exportFailed = build(state(exportFailure = manualFailure(ManualOp.EXPORT, FailureReason.NO_STORAGE_ACCESS)))
        assertThat(row(exportFailed, RowKind.EXPORT).summary).isEqualTo("Export failed: no storage access")
        assertThat(row(exportFailed, RowKind.EXPORT).error).isTrue()
        assertThat(row(exportFailed, RowKind.RESTORE_FROM_FILE).error).isFalse()

        // Each row keeps its own result: a failed restore stays off the export row.
        val restoreFailed = build(state(exportFailure = manualFailure(ManualOp.RESTORE, null)))
        assertThat(row(restoreFailed, RowKind.RESTORE_FROM_FILE).summary).isEqualTo("Restore failed. Nothing changed.")
        assertThat(row(restoreFailed, RowKind.RESTORE_FROM_FILE).error).isTrue()
        assertThat(row(restoreFailed, RowKind.EXPORT).summary).isEqualTo("Last exported 18 Nov 2026, 20:31")
        assertThat(row(restoreFailed, RowKind.EXPORT).error).isFalse()
    }

    // SPEC:ui-design:R28
    @Test
    fun sectionTitles_areTheR28Words() {
        assertThat(res.getString(R.string.fork_backup_section_automatic)).isEqualTo("Automatic backup")
        assertThat(res.getString(R.string.fork_backup_section_password)).isEqualTo("Password")
        assertThat(res.getString(R.string.fork_backup_section_restore)).isEqualTo("Restore")
        assertThat(res.getString(R.string.fork_backup_section_export)).isEqualTo("Manual export")
        assertThat(res.getString(R.string.fork_settings_backup_title)).isEqualTo("Backup and restore")
    }
}
