package com.nutomic.syncthingandroid.backup

import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class BackupOverdueTest {

    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private lateinit var context: Context
    private lateinit var res: Resources
    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        res = context.resources
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
        context.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun failure(millis: Long, reason: FailureReason): AutoBackupPrefs.Failure {
        AutoBackupPrefs.recordFailure(prefs, millis, reason)
        return AutoBackupPrefs.lastFailure(prefs)!!
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun due_sevenDaysAfterLastSuccess_withChange() {
        assertThat(BackupOverdue.due(true, now - 7 * day, now - 6 * day, now)).isTrue()
        assertThat(BackupOverdue.due(true, now - 7 * day, now - AutoBackupScheduler.MAX_WAIT_MS, now))
            .isTrue()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun due_freshChangeAfterQuietWeek_notDue() {
        // The job still covers a change younger than its longest wait.
        assertThat(BackupOverdue.due(true, now - 30 * day, now - 60_000L, now)).isFalse()
        assertThat(BackupOverdue.due(true, now - 30 * day, now - AutoBackupScheduler.MAX_WAIT_MS + 1, now))
            .isFalse()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun notDue_sixDays() {
        assertThat(BackupOverdue.due(true, now - 6 * day, now - 6 * day, now)).isFalse()
        assertThat(BackupOverdue.due(true, 0L, now - 6 * day, now)).isFalse()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun notDue_noChangeWaiting() {
        assertThat(BackupOverdue.due(true, now - 30 * day, 0L, now)).isFalse()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun notDue_featureOff() {
        assertThat(BackupOverdue.due(false, now - 30 * day, now - 20 * day, now)).isFalse()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun due_neverSucceeded_countsFromFirstChange() {
        assertThat(BackupOverdue.due(true, 0L, now - 7 * day, now)).isTrue()
        assertThat(BackupOverdue.due(true, 0L, now - 7 * day + 1, now)).isFalse()
    }

    // SPEC:ui-design:R34
    @Test
    fun text_currentFailure_isReasonSentence() {
        val failure = failure(now - day, FailureReason.NO_STORAGE_ACCESS)
        assertThat(BackupOverdue.text(res, now - 8 * day, failure)).isEqualTo("No storage access.")
    }

    // SPEC:ui-design:R34
    @Test
    fun text_noCurrentFailure_waiting() {
        val old = failure(now - 9 * day, FailureReason.NO_STORAGE_ACCESS)
        assertThat(BackupOverdue.text(res, now - 8 * day, old))
            .isEqualTo("Changes are waiting to be backed up.")
        assertThat(BackupOverdue.text(res, now - 8 * day, null))
            .isEqualTo("Changes are waiting to be backed up.")
    }

    private val clock = Clock { now }

    /** The feature on, the last good backup 8 days old, a change waiting for 7 days. */
    private fun makeDue() {
        prefs.edit()
            .putBoolean(AutoBackupPrefs.KEY_ENABLED, true)
            .putLong(AutoBackupPrefs.KEY_LAST_SUCCESS, now - 8 * day)
            .commit()
        context.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE)
            .edit().putLong(AutoBackupScheduler.KEY_FIRST_CHANGE, now - 7 * day).commit()
    }

    private fun manager() = shadowOf(context.getSystemService(NotificationManager::class.java))

    private fun checkJob() = context.getSystemService(JobScheduler::class.java).allPendingJobs
        .firstOrNull { it.id == BackupOverdue.CHECK_JOB_ID }

    // SPEC:auto-config-backup:R17
    @Test
    fun dueAt_isTheFirstMomentDueHolds() {
        val cases = listOf(
            Triple(now - 8 * day, now - 2 * day, now),
            Triple(now - 30 * day, now - 60_000L, now),
            Triple(0L, now - 3 * day, now),
        )
        for ((lastSuccess, pending, _) in cases) {
            val at = BackupOverdue.dueAt(true, lastSuccess, pending)!!
            assertThat(BackupOverdue.due(true, lastSuccess, pending, at)).isTrue()
            assertThat(BackupOverdue.due(true, lastSuccess, pending, at - 1)).isFalse()
        }
        assertThat(BackupOverdue.dueAt(false, now - 8 * day, now - day)).isNull()
        assertThat(BackupOverdue.dueAt(true, now - 8 * day, 0L)).isNull()
    }

    // SPEC:auto-config-backup:R17: day 7 passing with no other event still raises it.
    @Test
    fun check_notYetDue_schedulesACheckForWhenItWillBe() {
        prefs.edit()
            .putBoolean(AutoBackupPrefs.KEY_ENABLED, true)
            .putLong(AutoBackupPrefs.KEY_LAST_SUCCESS, now - 5 * day)
            .commit()
        context.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE)
            .edit().putLong(AutoBackupScheduler.KEY_FIRST_CHANGE, now - 4 * day).commit()

        BackupOverdue.check(context, clock)

        val job = checkJob()
        assertThat(job).isNotNull()
        assertThat(job!!.minLatencyMillis).isEqualTo(2 * day)
        assertThat(job.extras.getBoolean(BackupOverdue.EXTRA_OVERDUE_CHECK)).isTrue()
        assertThat(job.isPersisted).isTrue()
    }

    // A restore commits many settings at once, each running check(): the same moment is not
    // scheduled again (Android 12+ limits how often an app may call schedule()).
    @Test
    fun check_sameDueMoment_keepsThePendingCheck() {
        prefs.edit()
            .putBoolean(AutoBackupPrefs.KEY_ENABLED, true)
            .putLong(AutoBackupPrefs.KEY_LAST_SUCCESS, now - 5 * day)
            .commit()
        context.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE)
            .edit().putLong(AutoBackupScheduler.KEY_FIRST_CHANGE, now - 4 * day).commit()
        BackupOverdue.check(context, clock)

        BackupOverdue.check(context, Clock { now + 60 * 60 * 1000L })

        assertThat(checkJob()!!.minLatencyMillis).isEqualTo(2 * day)
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun check_dueOrNothingWaiting_cancelsTheCheck() {
        val notYetDue = {
            prefs.edit()
                .putBoolean(AutoBackupPrefs.KEY_ENABLED, true)
                .putLong(AutoBackupPrefs.KEY_LAST_SUCCESS, now - day)
                .commit()
            context.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE)
                .edit().putLong(AutoBackupScheduler.KEY_FIRST_CHANGE, now - day).commit()
            BackupOverdue.check(context, clock)
            assertThat(checkJob()).isNotNull()
        }

        notYetDue()
        makeDue()
        BackupOverdue.check(context, clock)
        assertThat(checkJob()).isNull()

        notYetDue()
        AutoBackupScheduler.clearPendingChange(context)
        BackupOverdue.check(context, clock)
        assertThat(checkJob()).isNull()

        notYetDue()
        prefs.edit().putBoolean(AutoBackupPrefs.KEY_ENABLED, false).commit()
        BackupOverdue.check(context, clock)
        assertThat(checkJob()).isNull()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun check_postsThenCancelsAfterGoodBackup() {
        makeDue()
        val manager = manager()

        BackupOverdue.check(context, clock)

        val posted = manager.getNotification(BackupOverdue.NOTIFICATION_ID)
        assertThat(posted).isNotNull()
        assertThat(posted.extras.getString(Notification.EXTRA_TITLE)).isEqualTo("No backup for 7 days")
        assertThat(posted.extras.getString(Notification.EXTRA_TEXT))
            .isEqualTo("Changes are waiting to be backed up.")
        assertThat(posted.contentIntent).isNotNull()
        assertThat(posted.actions ?: emptyArray()).isEmpty()

        AutoBackupPrefs.recordSuccess(prefs, now, "hash")
        BackupOverdue.check(context, clock)

        assertThat(manager.getNotification(BackupOverdue.NOTIFICATION_ID)).isNull()
    }

    /** The clock was ahead when the last backup succeeded, and is right again. */
    // SPEC:auto-config-backup:R17
    @Test
    fun check_lastSuccessInTheFuture_countsFromTheFirstChange() {
        makeDue()
        prefs.edit().putLong(AutoBackupPrefs.KEY_LAST_SUCCESS, now + 30 * day).commit()

        BackupOverdue.check(context, clock)

        assertThat(manager().getNotification(BackupOverdue.NOTIFICATION_ID)).isNotNull()
    }

    // SPEC:ui-design:R34
    @Test
    fun check_currentFailure_reasonAndFixAction() {
        makeDue()
        failure(now - day, FailureReason.NO_STORAGE_ACCESS)

        BackupOverdue.check(context, clock)

        val posted = manager().getNotification(BackupOverdue.NOTIFICATION_ID)
        assertThat(posted.extras.getString(Notification.EXTRA_TEXT)).isEqualTo("No storage access.")
        assertThat(posted.actions).hasLength(1)
        assertThat(posted.actions[0].title.toString()).isEqualTo("Allow storage access")
        assertThat(posted.actions[0].actionIntent).isNotNull()
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun featureOff_cancelsShownNotification() {
        makeDue()
        val manager = manager()
        BackupOverdue.check(context, clock)
        assertThat(manager.getNotification(BackupOverdue.NOTIFICATION_ID)).isNotNull()

        prefs.edit().putBoolean(AutoBackupPrefs.KEY_ENABLED, false).commit()
        AutoBackupScheduler.onPreferenceChanged(context, prefs, AutoBackupPrefs.KEY_ENABLED, clock)

        assertThat(manager.getNotification(BackupOverdue.NOTIFICATION_ID)).isNull()
    }
}
