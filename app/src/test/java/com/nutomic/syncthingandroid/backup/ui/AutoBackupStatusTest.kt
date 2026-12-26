package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import android.content.res.Resources
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class AutoBackupStatusTest {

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

    private fun failure(millis: Long, reason: FailureReason): AutoBackupPrefs.Failure {
        AutoBackupPrefs.recordFailure(prefs, millis, reason)
        return AutoBackupPrefs.lastFailure(prefs)!!
    }

    private fun summary(
        enabled: Boolean,
        lastSuccess: Long,
        changeWaiting: Boolean,
        failure: AutoBackupPrefs.Failure?,
    ): String = AutoBackupStatus.summary(res, enabled, lastSuccess, changeWaiting, failure, uk, utc)

    private class Row(
        val name: String,
        val enabled: Boolean,
        val success: Long,
        val change: Boolean,
        val failed: Long?,
        val expected: String,
    )

    // SPEC:ui-design:R29
    @Test
    fun summary_followsR29Table() {
        val s25 = at(25, 14, 2)
        val s20 = at(20, 9, 14)
        val f21 = at(21, 10, 2)
        val rows = listOf(
            Row("up to date", true, s25, false, null, "Up to date · last backup 25 Nov 2026, 14:02"),
            Row("change waiting", true, s25, true, null, "Change waiting · last backup 25 Nov 2026, 14:02"),
            Row("none, no change", true, 0, false, null, "No backup yet · the first follows your next change"),
            Row("none, change waiting", true, 0, true, null, "No backup yet · the first is on its way"),
            Row("failing after success", true, s20, false, f21, "Last backup 20 Nov 2026, 09:14"),
            Row("failing, no success", true, 0, false, f21, "No backup yet"),
            Row("off with backups", false, s20, false, null, "Off · last backup 20 Nov 2026, 09:14"),
            Row("off, none", false, 0, false, null, "Off"),
        )
        for (row in rows) {
            val f = row.failed?.let { failure(it, FailureReason.FOLDER_NOT_WRITABLE) }
            assertWithMessage(row.name).that(summary(row.enabled, row.success, row.change, f))
                .isEqualTo(row.expected)
        }
    }

    private class FailRow(val reason: FailureReason, val title: String, val action: FixAction)

    // SPEC:ui-design:R30
    @Test
    fun failureRow_followsR30Table() {
        val tried = at(21, 10, 2)
        val rows = listOf(
            FailRow(FailureReason.NO_STORAGE_ACCESS, "Backup failed: no storage access", FixAction.ALLOW_STORAGE),
            FailRow(FailureReason.FOLDER_NOT_WRITABLE, "Backup failed: can't write to the backup folder", FixAction.CHANGE_FOLDER),
            FailRow(FailureReason.OUT_OF_SPACE, "Backup failed: phone storage is full", FixAction.OPEN_STORAGE_SETTINGS),
            FailRow(FailureReason.CHECK_FAILED, "Backup failed its check", FixAction.OPEN_LOG),
            FailRow(FailureReason.RETENTION_FAILED, "Old backups couldn't be removed", FixAction.OPEN_LOG),
            FailRow(FailureReason.PASSWORD_REMOVED, "Automatic backup is off: no password", FixAction.SET_PASSWORD),
        )
        // Every reason an automatic backup can record; EXPORT_NOT_ENCRYPTED comes from a restore only.
        assertThat(rows.map { it.reason })
            .containsExactlyElementsIn(FailureReason.values().filter { it != FailureReason.EXPORT_NOT_ENCRYPTED })
        for (row in rows) {
            val shown = AutoBackupStatus.failureRow(0, failure(tried, row.reason))!!
            assertWithMessage(row.reason.name).that(res.getString(shown.title)).isEqualTo(row.title)
            assertWithMessage(row.reason.name).that(shown.action).isEqualTo(row.action)
            assertThat(AutoBackupStatus.fixFor(row.reason)).isEqualTo(row.action)
            assertThat(shown.lastTriedMillis).isEqualTo(tried)
        }
        assertThat(
            res.getString(com.nutomic.syncthingandroid.R.string.fork_backup_last_tried, BackupDates.dateTime(tried, uk, utc))
        ).isEqualTo("Last tried 21 Nov 2026, 10:02")
    }

    // SPEC:ui-design:R30
    @Test
    fun failureRow_retentionFailedWithSameTimeAsSuccess_isShown() {
        // The writer records the success and the retention failure with the same time.
        val t = at(21, 10, 2)
        val f = failure(t, FailureReason.RETENTION_FAILED)
        val shown = AutoBackupStatus.failureRow(t, f)!!
        assertThat(res.getString(shown.title)).isEqualTo("Old backups couldn't be removed")
        assertThat(AutoBackupStatus.failureRow(at(21, 10, 3), f)).isNull()
    }

    // SPEC:ui-design:R30
    @Test
    fun failureRow_hiddenWhenOlderThanLastSuccess() {
        val f = failure(at(21, 10, 2), FailureReason.OUT_OF_SPACE)
        assertThat(AutoBackupStatus.failureRow(at(22, 8, 0), f)).isNull()
        assertThat(AutoBackupStatus.failureRow(at(21, 10, 2), f)).isNull()
        assertThat(AutoBackupStatus.failureRow(at(20, 8, 0), f)).isNotNull()
        assertThat(AutoBackupStatus.failureRow(0, null)).isNull()
    }

    /** The clock was ahead when the last backup succeeded, and is right again. */
    // SPEC:ui-design:R30
    @Test
    fun failureRow_shownWhenTheLastSuccessLiesInTheFuture() {
        val ahead = at(28, 9, 0)
        AutoBackupPrefs.recordSuccess(prefs, ahead, "hash")
        val f = failure(at(21, 10, 2), FailureReason.NO_STORAGE_ACCESS)
        assertThat(AutoBackupStatus.failureRow(ahead, f)).isNotNull()
        assertThat(summary(true, ahead, true, f)).isEqualTo("Last backup 28 Nov 2026, 09:00")
    }

    /** The clock was ahead when the backup failed; the next one succeeds at the right time. */
    // SPEC:ui-design:R30
    @Test
    fun success_clearsAFailureFromTheFuture() {
        failure(at(28, 9, 0), FailureReason.NO_STORAGE_ACCESS)
        AutoBackupPrefs.recordSuccess(prefs, at(21, 10, 2), "hash")
        val left = AutoBackupPrefs.lastFailure(prefs)
        assertThat(AutoBackupStatus.failureRow(at(21, 10, 2), left)).isNull()
    }

    // SPEC:ui-design:R30
    @Test
    fun failureRow_storedByAnEarlierVersion_followsTheTimes() {
        prefs.edit().putString(AutoBackupPrefs.KEY_LAST_FAILURE, "${at(21, 10, 2)};OUT_OF_SPACE").commit()
        val f = AutoBackupPrefs.lastFailure(prefs)
        assertThat(AutoBackupStatus.failureRow(at(22, 8, 0), f)).isNull()
        assertThat(AutoBackupStatus.failureRow(at(20, 8, 0), f)).isNotNull()
    }

    // SPEC:ui-design:R30
    @Test
    fun failureRow_shownWhenPasswordRemovedWhileOff() {
        val f = failure(at(21, 10, 2), FailureReason.PASSWORD_REMOVED)
        val shown = AutoBackupStatus.failureRow(at(20, 9, 14), f)!!
        assertThat(shown.action).isEqualTo(FixAction.SET_PASSWORD)
        // The summary still reads "Off" style when the switch is off.
        assertThat(summary(false, at(20, 9, 14), false, f)).isEqualTo("Off · last backup 20 Nov 2026, 09:14")
    }

    // SPEC:ui-design:R30
    @Test
    fun actionLabels_areTheR30Words() {
        val words = mapOf(
            FixAction.ALLOW_STORAGE to "Allow storage access",
            FixAction.CHANGE_FOLDER to "Change folder",
            FixAction.OPEN_STORAGE_SETTINGS to "Open storage settings",
            FixAction.OPEN_LOG to "Open log",
            FixAction.SET_PASSWORD to "Set password",
            FixAction.CHANGE_PASSWORD to "Change password",
        )
        assertThat(words.keys).containsExactlyElementsIn(FixAction.values())
        for ((action, word) in words) {
            assertWithMessage(action.name).that(res.getString(action.label)).isEqualTo(word)
        }
    }
}
