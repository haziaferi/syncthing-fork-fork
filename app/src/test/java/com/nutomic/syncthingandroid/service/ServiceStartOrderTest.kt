package com.nutomic.syncthingandroid.service

import android.app.Application
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.backup.ui.ConfigResult
import com.nutomic.syncthingandroid.service.SyncthingService.State
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * When the service starts Syncthing: after a fault on a shortcut's request, and not while a
 * restore swaps the configuration in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class ServiceStartOrderTest {

    // SPEC:ui-design:R20
    @Test
    fun startRequest_afterAFault_startsWhenTheRulesAllow() {
        val start = SyncthingService.ACTION_START_IF_ALLOWED
        assertThat(SyncthingService.startsOnRequest(start, State.DISABLED, true, false)).isTrue()
        assertThat(SyncthingService.startsOnRequest(start, State.DISABLED, false, false)).isFalse()
        assertThat(SyncthingService.startsOnRequest(start, State.ACTIVE, true, false)).isFalse()
        assertThat(SyncthingService.startsOnRequest(start, State.STARTING, true, false)).isFalse()
        // "Restart app" after a fault (SPEC:ui-design:R23) keeps working as before.
        assertThat(SyncthingService.startsOnRequest(SyncthingService.ACTION_RESTART, State.DISABLED, true, false))
            .isTrue()
        // A plain start, as every MainActivity create sends, starts nothing after a fault.
        assertThat(SyncthingService.startsOnRequest(null, State.DISABLED, true, false)).isFalse()
        // Nothing starts while a restore swaps the configuration in.
        assertThat(SyncthingService.startsOnRequest(start, State.DISABLED, true, true)).isFalse()
    }

    // Review finding M2 (2026-12-07): no spec rule covers the order yet.
    @Test
    fun duringARestore_aNewDecisionIsRecordedButStartsNothing() {
        val service = Robolectric.buildService(SyncthingService::class.java).get()
        set(service, "mImportInProgress", true)

        // Without the hold this would launch Syncthing, reading config.xml mid-restore.
        call(service, "onShouldRunDecisionChanged", java.lang.Boolean.TYPE, true)

        assertThat(get(service, "mLastDeterminedShouldRun")).isEqualTo(true)
        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    // Review finding M2 (2026-12-07): no spec rule covers the order yet.
    @Test
    fun duringARestore_runConditionsLeaveConfigXmlAlone() {
        val service = Robolectric.buildService(SyncthingService::class.java).get()
        set(service, "mImportInProgress", true)

        // Without the hold this parses config.xml (and may save it) while the restore replaces it.
        call(service, "applyCustomRunConditions", RunConditionMonitor::class.java, null)

        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    // Review finding M2 (2026-12-07): no spec rule covers the order yet.
    @Test
    fun duringARestore_noOtherPathLaunchesSyncthing() {
        val service = Robolectric.buildService(SyncthingService::class.java).get()
        set(service, "mImportInProgress", true)

        // Export, certificate replacement and the resets launch directly; none may mid-restore.
        call(service, "launchStartupTask", SyncthingRunnable.Command::class.java, SyncthingRunnable.Command.main)

        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    // SPEC:ui-design:R32
    @Test
    fun restore_withoutStorageAccess_saysSo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val service = Robolectric.buildService(NoStorageAccess::class.java).get()
        set(service, "mPreferences", PreferenceManager.getDefaultSharedPreferences(app))

        val result = service.restoreConfigFrom(File(app.filesDir, "config.zip"), "")

        assertThat(result).isEqualTo(ConfigResult.Failed(FailureReason.NO_STORAGE_ACCESS))
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun restoreWait_endsWhenTheStartEnds() {
        assertThat(SyncthingService.waitUntil({ true }, 0, 1)).isTrue()

        var looks = 0
        // Syncthing leaves "starting" on the third look.
        assertThat(SyncthingService.waitUntil({ ++looks >= 3 }, 10_000, 1)).isTrue()
        assertThat(looks).isEqualTo(3)
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun restoreWait_givesUpWhenTheStartNeverEnds() {
        assertThat(SyncthingService.waitUntil({ false }, 30, 5)).isFalse()
    }

    /** Storage access taken away while the app runs. */
    class NoStorageAccess : SyncthingService() {
        override fun haveStorageAccess() = false
    }

    private fun field(name: String) =
        SyncthingService::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun set(service: SyncthingService, name: String, value: Any?) = field(name).set(service, value)

    private fun get(service: SyncthingService, name: String): Any? = field(name).get(service)

    private fun call(service: SyncthingService, name: String, type: Class<*>, arg: Any?) {
        SyncthingService::class.java.getDeclaredMethod(name, type)
            .apply { isAccessible = true }
            .invoke(service, arg)
    }
}
