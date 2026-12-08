package com.nutomic.syncthingandroid.backup.ui

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupScheduler
import com.nutomic.syncthingandroid.backup.Clock
import com.nutomic.syncthingandroid.service.Constants
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class PasswordDialogModelTest {

    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var jobs: JobScheduler
    private val clock = Clock { T0 }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
        context.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        jobs = context.getSystemService(JobScheduler::class.java)
        jobs.cancelAll()
    }

    private fun stored() = prefs.getString(Constants.PREF_BACKUP_PASSWORD, "")

    private fun pendingBackup(): JobInfo? =
        jobs.allPendingJobs.firstOrNull { it.id == AutoBackupScheduler.JOB_ID }

    // SPEC:ui-design:R33
    @Test
    fun of_followsR33() {
        val sw = PasswordDialogModel.of(passwordSet = false, from = OpenedFrom.SWITCH)
        assertThat(sw.title).isEqualTo(R.string.fork_backup_password_set_title)
        assertThat(sw.needsPasswordLine).isTrue()
        assertThat(sw.showRemove).isFalse()

        val row = PasswordDialogModel.of(passwordSet = false, from = OpenedFrom.FAILURE_ROW)
        assertThat(row.title).isEqualTo(R.string.fork_backup_password_set_title)
        assertThat(row.needsPasswordLine).isTrue()
        assertThat(row.showRemove).isFalse()

        val unsetFromPasswordRow = PasswordDialogModel.of(passwordSet = false, from = OpenedFrom.PASSWORD_ROW)
        assertThat(unsetFromPasswordRow.title).isEqualTo(R.string.fork_backup_password_title)
        assertThat(unsetFromPasswordRow.needsPasswordLine).isFalse()
        assertThat(unsetFromPasswordRow.showRemove).isFalse()

        for (from in OpenedFrom.values()) {
            val set = PasswordDialogModel.of(passwordSet = true, from = from)
            assertThat(set.title).isEqualTo(R.string.fork_backup_password_title)
            assertThat(set.needsPasswordLine).isFalse()
            assertThat(set.showRemove).isTrue()
        }
    }

    // SPEC:ui-design:R33
    @Test
    fun save_fromSwitch_setsPasswordAndTurnsOn() {
        PasswordDialogActions.save(context, prefs, "secret", OpenedFrom.SWITCH, clock)

        assertThat(stored()).isEqualTo("secret")
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isTrue()
    }

    // SPEC:ui-design:R33
    @Test
    fun save_fromFailureRow_turnsBackOnAndSchedules() {
        AutoBackupPrefs.recordFailure(prefs, T0, AutoBackupPrefs.FailureReason.PASSWORD_REMOVED)
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isFalse()

        PasswordDialogActions.save(context, prefs, "secret", OpenedFrom.FAILURE_ROW, clock)

        assertThat(stored()).isEqualTo("secret")
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isTrue()
        assertThat(pendingBackup()).isNotNull()
    }

    // SPEC:ui-design:R33
    @Test
    fun save_fromPasswordRow_leavesSwitchAlone() {
        PasswordDialogActions.save(context, prefs, "secret", OpenedFrom.PASSWORD_ROW, clock)

        assertThat(stored()).isEqualTo("secret")
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isFalse()
    }

    // SPEC:ui-design:R33 — at least 4 characters of any kind, typed the same twice.
    @Test
    fun rules_lengthThenMatch() {
        assertThat(PasswordRules.problem("", "")).isEqualTo(PasswordRules.Problem.TOO_SHORT)
        assertThat(PasswordRules.problem("ab1", "ab1")).isEqualTo(PasswordRules.Problem.TOO_SHORT)
        assertThat(PasswordRules.problem("ab12", "ab13")).isEqualTo(PasswordRules.Problem.MISMATCH)
        assertThat(PasswordRules.problem("ab12", "")).isEqualTo(PasswordRules.Problem.MISMATCH)
        assertThat(PasswordRules.problem("ab12", "ab12")).isNull()
        assertThat(PasswordRules.problem("1234", "1234")).isNull()
        assertThat(PasswordRules.problem("abcd", "abcd")).isNull()
    }

    // SPEC:ui-design:R33
    @Test
    fun save_tooShortDoesNothing() {
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "old").commit()

        PasswordDialogActions.save(context, prefs, "abc", OpenedFrom.SWITCH, clock)

        assertThat(stored()).isEqualTo("old")
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isFalse()
    }

    // SPEC:ui-design:R33
    @Test
    fun save_emptyDoesNothing() {
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "old").commit()

        PasswordDialogActions.save(context, prefs, "", OpenedFrom.SWITCH, clock)

        assertThat(stored()).isEqualTo("old")
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isFalse()
        assertThat(pendingBackup()).isNull()
    }

    // SPEC:ui-design:R33
    // SPEC:auto-config-backup:R19
    @Test
    fun remove_turnsAutomaticBackupOff() {
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "pw").commit()
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isTrue()

        PasswordDialogActions.remove(prefs)
        AutoBackupScheduler.onPreferenceChanged(context, prefs, Constants.PREF_BACKUP_PASSWORD, clock)

        assertThat(stored()).isEmpty()
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isFalse()
        assertThat(AutoBackupPrefs.lastFailure(prefs)!!.reason)
            .isEqualTo(AutoBackupPrefs.FailureReason.PASSWORD_REMOVED)
    }

    private companion object {
        const val T0 = 1763900000000L
    }
}
