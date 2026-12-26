package com.nutomic.syncthingandroid.service

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.InjectingApp
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.SyncthingRunnable.Command
import java.io.IOException
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the app is told when Syncthing ends, or never gets to run, without the app asking. */
@RunWith(RobolectricTestRunner::class)
@Config(application = InjectingApp::class, sdk = [37])
class SyncthingExitTest {

    private lateinit var app: InjectingApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear().commit()
        shadowOf(app).clearStartedServices()
    }

    private fun notificationTitles(): List<String> {
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager).allNotifications
            .map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }
    }

    private fun assertStopsTheService(name: String) {
        val intent: Intent? = shadowOf(app).nextStartedService
        assertWithMessage(name).that(intent?.action).isEqualTo(SyncthingService.ACTION_STOP)
        assertWithMessage(name)
            .that(intent!!.getBooleanExtra(SyncthingService.EXTRA_STOP_AFTER_CRASHED_NATIVE, false)).isTrue()
    }

    // SPEC:ui-design:R20
    @Test
    fun shutDownFromTheWebGui_stopsTheService_withoutACrashNotice() {
        FakeSyncthing(app, Command.main) { FakeProcess(0) }.run()

        assertStopsTheService("exit 0")
        assertThat(notificationTitles()).isEmpty()
    }

    // SPEC:ui-design:R20
    @Test
    fun forceKilled_isACrash() {
        for (code in listOf(9, 137)) {
            FakeSyncthing(app, Command.main) { FakeProcess(code) }.run()

            assertStopsTheService("exit $code")
            assertThat(notificationTitles())
                .containsExactly(app.getString(R.string.notification_crash_title, "$code"))
        }
    }

    @Test
    fun anEndTheAppAskedFor_isQuiet_whateverTheCode() {
        for (code in listOf(0, 2, 3, 9, 130, 137)) {
            val syncthing = FakeSyncthing(app, Command.main) { FakeProcess(code) }
            // As the service does while the process runs, before it ends it.
            syncthing.whileRunning = { syncthing.stopRequested = true }

            syncthing.run()

            assertWithMessage("exit $code").that(shadowOf(app).nextStartedService).isNull()
        }
        assertThat(notificationTitles()).isEmpty()
    }

    @Test
    fun stopBeforeTheLaunch_launchesNothing() {
        var launched = false
        val syncthing = FakeSyncthing(app, Command.main) {
            launched = true
            FakeProcess(0)
        }
        syncthing.stopRequested = true

        syncthing.run()

        assertThat(launched).isFalse()
        assertThat(shadowOf(app).nextStartedService).isNull()
    }

    // The service then found no process to end, and waits for this one.
    @Test
    fun stopDuringTheLaunch_endsTheNewProcess() {
        val process = FakeProcess(143)
        lateinit var syncthing: FakeSyncthing
        var destroyedBeforeTheWait = false
        syncthing = FakeSyncthing(app, Command.main) {
            syncthing.stopRequested = true
            process
        }
        syncthing.whileRunning = { destroyedBeforeTheWait = process.destroyed }

        syncthing.run()

        assertThat(destroyedBeforeTheWait).isTrue()
        assertThat(shadowOf(app).nextStartedService).isNull()
    }

    // After Exit, a notice would start the service again.
    @Test
    fun launchThatFailsWhileTheAppStopsIt_isQuiet() {
        for (failure in listOf(IOException("error=12, Out of memory"), IllegalStateException())) {
            lateinit var syncthing: FakeSyncthing
            syncthing = FakeSyncthing(app, Command.main) {
                syncthing.stopRequested = true
                throw failure
            }

            try {
                syncthing.run()
            } catch (e: IllegalStateException) {
                assertThat(e).isSameInstanceAs(failure)
            }

            assertWithMessage("$failure").that(shadowOf(app).nextStartedService).isNull()
        }
        assertThat(notificationTitles()).isEmpty()
    }

    @Test
    fun databaseReset_endsByItself_andIsNoFault() {
        FakeSyncthing(app, Command.resetdatabase) { FakeProcess(0) }.run()

        assertThat(shadowOf(app).nextStartedService).isNull()
        assertThat(notificationTitles()).isEmpty()
    }

    // SPEC:ui-design:R20
    @Test
    fun launchRefusedByAndroid_isAFault() {
        FakeSyncthing(app, Command.main) { throw IOException("error=12, Out of memory") }.run()

        assertStopsTheService("launch failed")
        assertThat(notificationTitles()).hasSize(1)
    }

    // SPEC:ui-design:R20
    @Test
    fun missingBinary_isAFault() {
        assertThrows(RuntimeException::class.java) { SyncthingRunnable(app, Command.main).run() }

        assertStopsTheService("missing binary")
    }

    @Test
    fun malformedEnvironmentVariables_areSkipped() {
        PreferenceManager.getDefaultSharedPreferences(app).edit()
            .putString(Constants.PREF_ENVIRONMENT_VARIABLES, "STA=1  STB STC=a=b").commit()
        val syncthing = FakeSyncthing(app, Command.main) { FakeProcess(0) }

        syncthing.run()

        assertThat(syncthing.environment).containsEntry("STA", "1")
        assertThat(syncthing.environment).containsEntry("STC", "a=b")
        assertThat(syncthing.environment).doesNotContainKey("STB")
        assertThat(syncthing.environment).doesNotContainKey("")
    }
}
