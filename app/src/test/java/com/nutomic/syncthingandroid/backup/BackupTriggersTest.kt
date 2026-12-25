package com.nutomic.syncthingandroid.backup

import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.StrictMode
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.model.Event
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.EventProcessor
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.service.SyncthingService.HttpsCertReplaceResult
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.util.ReflectionHelpers

/**
 * The calls that tell the automatic backup about a change, each driven from its source with the
 * app's own Application class. What a change then does is tested in [AutoBackupSchedulerTest];
 * without these calls no change would ever reach it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class BackupTriggersTest {

    private val app: SyncthingApp = ApplicationProvider.getApplicationContext()
    private val prefs = PreferenceManager.getDefaultSharedPreferences(app)
    private val jobs = app.getSystemService(JobScheduler::class.java)

    @Before
    fun setUp() {
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "pw").commit()
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isTrue()
        AutoBackupScheduler.cancel(app)
        assertThat(pendingBackup()).isNull()
    }

    @After
    fun tearDown() {
        // SyncthingApp sets these for the whole process, which other tests share.
        GlanceSurfaces.resetForTest()
        StrictMode.setVmPolicy(StrictMode.VmPolicy.LAX)
    }

    private fun pendingBackup(): JobInfo? = AutoBackupSchedulerTest.pendingBackup(jobs)

    // SPEC:auto-config-backup:R13: SyncthingApp listens to the settings from the start.
    @Test
    fun settingsChange_schedulesABackup() {
        prefs.edit().putLong(Constants.PREF_LAST_RUN_TIME, 1L).commit()
        assertThat(pendingBackup()).isNull()

        prefs.edit().putBoolean(Constants.PREF_RUN_ON_WIFI, false).commit()
        assertThat(pendingBackup()).isNotNull()
    }

    // SPEC:auto-config-backup:R13
    @Test
    fun configSavedEvent_schedulesABackup() {
        EventProcessor(app, null).onEvent(Event().apply { type = "ConfigSaved" }, null)

        assertThat(pendingBackup()).isNotNull()
    }

    // SPEC:auto-config-backup:R13
    @Test
    fun configXmlSave_schedulesABackup() {
        val config = ConfigXmlTestSupport.loadFixture(app, "basic.xml")
        config.setFolderPause("a", true)
        // A save renames a new file over config.xml, which Windows refuses to do. With no file
        // there it works on every host, if the path says it is writable.
        val configFile = object : File(Constants.getConfigFile(app).path) {
            override fun canWrite() = true
        }
        assertThat(configFile.delete()).isTrue()
        ReflectionHelpers.setField(config, "mConfigFile", configFile)
        AutoBackupScheduler.cancel(app)

        config.saveChanges()

        assertThat(configFile.exists()).isTrue()
        assertThat(pendingBackup()).isNotNull()
    }

    // SPEC:auto-config-backup:R13: the Web GUI's certificate and key are part of a backup (R03).
    @Test
    fun httpsCertificateChange_schedulesABackup() {
        val service = Robolectric.buildService(SyncthingService::class.java).get()
        ReflectionHelpers.setField(service, "mHandler", Handler(Looper.getMainLooper()))
        var result: HttpsCertReplaceResult? = null

        service.resetHttpsCertificate { r, _ -> result = r }
        shadowOf(Looper.getMainLooper()).idle()

        assertThat(result).isEqualTo(HttpsCertReplaceResult.SUCCESS_PENDING_START)
        assertThat(pendingBackup()).isNotNull()
    }

    private fun jobService(): AutoBackupJobService =
        Robolectric.buildService(AutoBackupJobService::class.java).create().get()

    private fun params(extras: PersistableBundle): JobParameters =
        Shadow.newInstanceOf(JobParameters::class.java).also {
            ReflectionHelpers.setField(it, "extras", extras)
        }

    // SPEC:auto-config-backup:R13
    @Test
    fun backupJob_runsABackup() {
        // Without storage access a run ends at once and records that reason.
        ShadowEnvironment.addExternalDir("shared")
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(
            "android:manage_external_storage", app.applicationInfo.uid, app.packageName,
            AppOpsManager.MODE_ERRORED,
        )
        val service = jobService()
        // The system binds a job service before it starts a job; jobFinished() needs that.
        service.onBind(Intent())

        assertThat(service.onStartJob(params(PersistableBundle()))).isTrue()
        Thread.getAllStackTraces().keys.filter { it.name == "AutoBackupJobService" }
            .forEach { it.join(30_000) }

        assertThat(AutoBackupPrefs.lastFailure(prefs)?.reason).isEqualTo(FailureReason.NO_STORAGE_ACCESS)
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun overdueJob_runsOnlyTheSevenDayCheck() {
        val day = 24 * 60 * 60 * 1000L
        val now = Clock.SYSTEM.nowMillis()
        prefs.edit().putLong(AutoBackupPrefs.KEY_LAST_SUCCESS, now - 8 * day).commit()
        app.getSharedPreferences(AutoBackupScheduler.STATE_PREFS, Context.MODE_PRIVATE)
            .edit().putLong(AutoBackupScheduler.KEY_FIRST_CHANGE, now - 7 * day).commit()
        val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
        assertThat(notifications.getNotification(BackupOverdue.NOTIFICATION_ID)).isNull()

        val extras = PersistableBundle().apply { putBoolean(BackupOverdue.EXTRA_OVERDUE_CHECK, true) }
        assertThat(jobService().onStartJob(params(extras))).isFalse()

        assertThat(notifications.getNotification(BackupOverdue.NOTIFICATION_ID)).isNotNull()
        assertThat(AutoBackupPrefs.lastFailure(prefs)).isNull()
    }
}
