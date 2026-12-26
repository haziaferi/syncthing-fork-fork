package com.nutomic.syncthingandroid.backup

import android.app.job.JobScheduler
import android.os.StrictMode
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The automatic backup when the app's process starts, with the real Application class. */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class AppStartBackupTest {

    private val app: SyncthingApp = ApplicationProvider.getApplicationContext()
    private val jobs = app.getSystemService(JobScheduler::class.java)

    @After
    fun tearDown() {
        // SyncthingApp sets these for the whole process, which other tests share.
        GlanceSurfaces.resetForTest()
        StrictMode.setVmPolicy(StrictMode.VmPolicy.LAX)
    }

    // SPEC:auto-config-backup:R13
    @Test
    fun start_schedulesABackupStillWaiting() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "pw").commit()
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isTrue()
        assertThat(AutoBackupScheduler.pendingChangeAt(app)).isNotEqualTo(0L)
        // As a force stop does; the waiting change stays recorded.
        jobs.cancelAll()

        app.onCreate()

        assertThat(jobs.getPendingJob(AutoBackupScheduler.JOB_ID)).isNotNull()
    }
}
