package com.nutomic.syncthingandroid.backup

import android.app.Notification
import android.app.NotificationManager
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

    // SPEC:auto-config-backup:R17
    @Test
    fun check_postsThenCancelsAfterGoodBackup() {
        val clock = Clock { now }
        prefs.edit()
            .putBoolean(AutoBackupPrefs.KEY_ENABLED, true)
            .putLong(AutoBackupPrefs.KEY_LAST_SUCCESS, now - 8 * day)
            .commit()
        context.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE)
            .edit().putLong(AutoBackupScheduler.KEY_FIRST_CHANGE, now - 7 * day).commit()
        val manager = shadowOf(context.getSystemService(NotificationManager::class.java))

        BackupOverdue.check(context, clock)

        val posted = manager.getNotification(BackupOverdue.NOTIFICATION_ID)
        assertThat(posted).isNotNull()
        assertThat(posted.extras.getString(Notification.EXTRA_TITLE)).isEqualTo("No backup for 7 days")
        assertThat(posted.extras.getString(Notification.EXTRA_TEXT))
            .isEqualTo("Changes are waiting to be backed up.")
        assertThat(posted.contentIntent).isNotNull()

        AutoBackupPrefs.recordSuccess(prefs, now, "hash")
        BackupOverdue.check(context, clock)

        assertThat(manager.getNotification(BackupOverdue.NOTIFICATION_ID)).isNull()
    }
}
