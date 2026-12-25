package com.nutomic.syncthingandroid.service

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.InjectingApp
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.service.SyncthingRunnable.Command
import com.nutomic.syncthingandroid.service.SyncthingService.State
import java.time.Duration
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * Stops that meet a start or the end of the service. There is no config.xml
 * unless a test installs one, so a launch that is attempted ends in [State.ERROR].
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = InjectingApp::class, sdk = [37])
class ServiceLifecycleTest {

    private lateinit var app: InjectingApp
    private lateinit var prefs: SharedPreferences
    private lateinit var monitor: RunConditionMonitor
    private lateinit var controller: ServiceController<SyncthingService>
    private lateinit var service: SyncthingService
    private var destroyed = false

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        prefs = PreferenceManager.getDefaultSharedPreferences(app)
        prefs.edit().clear().commit()
        LiveRunState.resetForTest()
        ShadowEnvironment.addExternalDir("sdcard")
        shadowOf(app).grantPermissions(Manifest.permission.MANAGE_EXTERNAL_STORAGE)
        // Decisions come from the tests, so this monitor passes none on.
        monitor = RunConditionMonitor(app, prefs, { }, { })
        controller = Robolectric.buildService(SyncthingService::class.java).create()
        service = controller.get()
        set("mStoragePermissionGranted", true)
        set("mRunConditionMonitor", monitor)
        idle()
        shadowOf(app).clearStartedServices()
    }

    @After
    fun tearDown() {
        if (!destroyed) {
            monitor.shutdown()
        }
        LiveRunState.resetForTest()
    }

    // SPEC:run-conditions:R09
    @Test
    fun stopDecidedWhileStarting_isDroppedWhenTheRulesAllowRunningAgain() {
        decide(true, State.STARTING)
        decide(false)
        advance(3)
        assertThat(service.currentState).isEqualTo(State.STARTING)

        decide(true)
        enter(State.ACTIVE)
        advance(5)

        assertThat(service.currentState).isEqualTo(State.ACTIVE)
    }

    // SPEC:run-conditions:R09
    @Test
    fun stopDecidedWhileStarting_isDroppedAlsoRightAfterTheStart() {
        decide(true, State.STARTING)
        decide(false)
        enter(State.ACTIVE)
        decide(true)
        advance(5)

        assertThat(service.currentState).isEqualTo(State.ACTIVE)
    }

    // SPEC:run-conditions:R09
    @Test
    fun stopDecidedWhileStarting_happensOnceTheStartEnds_andOnlyOnce() {
        decide(true, State.STARTING)
        // Two requests at different times, as a decision and then a reset of the delta indexes.
        decide(false)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        call("shutdown", State::class.java, State.DISABLED)
        enter(State.ACTIVE)
        while (service.currentState == State.ACTIVE) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
        assertThat(service.currentState).isEqualTo(State.DISABLED)

        // A second one left over would stop the next start.
        enter(State.STARTING)
        enter(State.ACTIVE)
        advance(5)
        assertThat(service.currentState).isEqualTo(State.ACTIVE)
    }

    @Test
    fun exitWhileStarting_stopsAtOnce() {
        decide(true, State.STARTING)

        destroy()

        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    @Test
    fun afterExit_nothingStartsSyncthing() {
        decide(true, State.DISABLED)
        destroy()

        call("launchStartupTask", Command::class.java, Command.main)

        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    // SPEC:ui-design:R20
    @Test
    fun syncthingEndedByItself_readsStopped() {
        for ((code, notices) in mapOf(0 to 0, 137 to 1)) {
            decide(true, State.ACTIVE)
            val syncthing = FakeSyncthing(app, Command.main) { FakeProcess(code) }
            set("mSyncthingRunnable", syncthing)
            syncthing.run()
            service.onStartCommand(shadowOf(app).nextStartedService, 0, 1)
            idle()

            assertThat(service.currentState).isEqualTo(State.DISABLED)
            assertThat(LiveRunState.current().state).isEqualTo(RunState.STOPPED)
            val crashes = notifications().filter { it == app.getString(R.string.notification_crash_title, "$code") }
            assertThat(crashes).hasSize(notices)
        }
    }

    // SPEC:ui-design:R20
    @Test
    fun stopTheAppAsksFor_isNoFault() {
        decide(true, State.ACTIVE)
        val syncthing = FakeSyncthing(app, Command.main) { FakeProcess(137) }
        // The process ends once the service has announced the stop, or after five seconds.
        syncthing.whileRunning = {
            val deadline = System.currentTimeMillis() + 5_000
            while (!syncthing.stopRequested && System.currentTimeMillis() < deadline) Thread.sleep(5)
        }
        set("mSyncthingRunnable", syncthing)
        set("mSyncthingRunnableThread", Thread(syncthing).apply { start() })

        decide(false)
        idle()

        assertThat(service.currentState).isEqualTo(State.DISABLED)
        assertThat(shadowOf(app).nextStartedService).isNull()
        assertThat(LiveRunState.current().state).isEqualTo(RunState.PAUSED_BY_RULES)
    }

    @Test
    fun crashOfAnEarlierLaunch_leavesTheRunningOneAlone() {
        decide(true, State.ACTIVE)
        for (code in listOf(1, 3)) {
            FakeSyncthing(app, Command.main) { FakeProcess(code) }.run()
            val notice = shadowOf(app).nextStartedService
            set("mSyncthingRunnable", FakeSyncthing(app, Command.main) { FakeProcess(0) })

            service.onStartCommand(notice, 0, 1)

            assertThat(service.currentState).isEqualTo(State.ACTIVE)
        }
    }

    @Test
    fun startWithoutStorageAccess_goesToTheForegroundBeforeItStops() {
        set("mStoragePermissionGranted", false)

        service.onStartCommand(Intent(), 0, 1)

        val shadow = shadowOf(service)
        assertThat(shadow.lastForegroundNotificationId).isNotEqualTo(0)
        assertThat(shadow.isForegroundStopped).isTrue()
        assertThat(shadow.isStoppedBySelf).isTrue()
        // Only the notice about the permission stays.
        assertThat(notifications()).containsExactly(app.getString(R.string.syncthing_terminated))
    }

    @Test
    fun start_goesToTheForegroundBeforeTheRunConditionsAreRead() {
        var foregroundFirst: Boolean? = null
        set("mRunConditionMonitor", null)
        LiveRunState.addListener {
            // The new monitor's first decision.
            if (it.decision != null && foregroundFirst == null) {
                foregroundFirst = shadowOf(service).lastForegroundNotificationId != 0
            }
        }
        LiveRunState.onServiceGone()

        service.onStartCommand(null, 0, 1)
        (get("mRunConditionMonitor") as RunConditionMonitor).shutdown()

        assertThat(foregroundFirst).isTrue()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun advance(seconds: Long) =
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    private fun destroy() {
        destroyed = true
        controller.destroy()
    }

    private fun notifications(): List<String> {
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager).allNotifications.map { it.extras.getCharSequence("android.title").toString() }
    }

    /** The last decision was [shouldRun] and Syncthing has got to [state]. */
    private fun decide(shouldRun: Boolean, state: State) {
        set("mLastDeterminedShouldRun", shouldRun)
        enter(state)
    }

    private fun decide(shouldRun: Boolean) =
        call("onShouldRunDecisionChanged", java.lang.Boolean.TYPE, shouldRun)

    private fun enter(state: State) {
        call("onServiceStateChange", State::class.java, state)
    }

    private fun field(name: String) =
        SyncthingService::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun set(name: String, value: Any?) = field(name).set(service, value)

    private fun get(name: String): Any? = field(name).get(service)

    private fun call(name: String, type: Class<*>, arg: Any?) {
        SyncthingService::class.java.getDeclaredMethod(name, type)
            .apply { isAccessible = true }
            .invoke(service, arg)
    }
}
