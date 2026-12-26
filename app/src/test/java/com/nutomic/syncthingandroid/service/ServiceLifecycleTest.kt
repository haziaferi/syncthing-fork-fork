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
import com.nutomic.syncthingandroid.backup.ui.ConfigResult
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.service.SyncthingRunnable.Command
import com.nutomic.syncthingandroid.service.SyncthingService.State
import com.nutomic.syncthingandroid.util.ConfigArchive
import com.nutomic.syncthingandroid.util.ConfigImporter
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import java.io.File
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLog

/**
 * Stops that meet a start, an export, a restore or the end of the service. There is no config.xml
 * unless a test installs one, so a launch that is attempted ends in [State.ERROR].
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = InjectingApp::class, sdk = [37])
class ServiceLifecycleTest {

    /** Reports when an export reaches the point where it reads the files. */
    class TestService : SyncthingService() {
        var onFilesRead: () -> Unit = {}

        override fun getBackupZipFile(): File {
            onFilesRead()
            return super.getBackupZipFile()
        }

        override fun haveStorageAccess() = true
    }

    private lateinit var app: InjectingApp
    private lateinit var prefs: SharedPreferences
    private lateinit var monitor: RunConditionMonitor
    private lateinit var controller: ServiceController<TestService>
    private lateinit var service: TestService
    private var destroyed = false
    private var paused = Pause()
    private val workers = mutableListOf<Thread>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        prefs = PreferenceManager.getDefaultSharedPreferences(app)
        prefs.edit().clear().commit()
        LiveRunState.resetForTest()
        ShadowEnvironment.addExternalDir("sdcard")
        shadowOf(app).grantPermissions(Manifest.permission.MANAGE_EXTERNAL_STORAGE)
        createService()
        idle()
        shadowOf(app).clearStartedServices()
    }

    private fun createService() {
        // Decisions come from the tests, so this monitor passes none on.
        monitor = RunConditionMonitor(app, prefs, { }, { })
        controller = Robolectric.buildService(TestService::class.java).create()
        service = controller.get()
        set("mStoragePermissionGranted", true)
        set("mRunConditionMonitor", monitor)
        destroyed = false
    }

    @After
    fun tearDown() {
        // Work a failed test left behind would keep every later export and restore out.
        paused.goOn()
        pump { workers.none { it.isAlive } }
        if (!destroyed) {
            monitor.shutdown()
        }
        // The process, and so the hold, outlives a test.
        set("sImportInProgress", false)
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

    // SPEC:run-conditions:R09
    @Test
    fun restartWhileAStopWaits_doesNotStartAgainstTheRules() {
        decide(true, State.STARTING)
        decide(false)
        enter(State.ACTIVE)

        service.onStartCommand(Intent(SyncthingService.ACTION_RESTART), 0, 1)
        advance(5)

        assertThat(service.currentState).isEqualTo(State.DISABLED)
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

    // SPEC:ui-design:R20
    @Test
    fun syncthingEndedToRestartWhileStarting_isStartedAgain() {
        decide(true, State.STARTING)
        val syncthing = FakeSyncthing(app, Command.main) { FakeProcess(3) }
        set("mSyncthingRunnable", syncthing)
        syncthing.run()

        service.onStartCommand(shadowOf(app).nextStartedService, 0, 1)

        // The new launch, which the missing config.xml ends.
        assertThat(service.currentState).isEqualTo(State.ERROR)
    }

    // SPEC:auto-config-backup:R14
    @Test
    fun export_whileStarting_waitsForTheStart() {
        decide(false, State.STARTING)
        val seen = CopyOnWriteArrayList<State>()
        service.onFilesRead = { seen.add(service.currentState) }
        val export = Thread { service.exportConfigResult() }
        export.start()

        pump(600) { false }
        assertThat(seen).isEmpty()

        enter(State.ACTIVE)
        pump { !export.isAlive }
        assertThat(seen.first()).isEqualTo(State.DISABLED)
    }

    @Test
    fun export_whoseStartNeverEnds_failsAndLeavesSyncthingStarting() {
        decide(true, State.STARTING)
        var result: ConfigResult? = null
        val export = Thread { result = service.exportConfigResult() }
        export.start()
        interruptWait(export)

        // No reason: the export folder does not exist yet, but it is not to blame.
        assertThat(result).isEqualTo(ConfigResult.Failed(null))
        enter(State.ACTIVE)
        advance(5)
        assertThat(service.currentState).isEqualTo(State.ACTIVE)
        assertThat(get("sImportInProgress")).isEqualTo(false)
    }

    @Test
    fun export_holdsStartsUntilItEnds() {
        decide(false, State.DISABLED)
        val held = CopyOnWriteArrayList<Any?>()
        service.onFilesRead = { held.add(get("sImportInProgress")) }
        val export = Thread { service.exportConfigResult() }
        export.start()
        pump { !export.isAlive }
        idle()

        assertThat(held.first()).isEqualTo(true)
        assertThat(get("sImportInProgress")).isEqualTo(false)
    }

    @Test
    fun exitDuringAnExport_startsNothingAfterwards() {
        decide(true, State.DISABLED)
        val reading = CountDownLatch(1)
        val exited = CountDownLatch(1)
        service.onFilesRead = {
            reading.countDown()
            exited.await()
        }
        val export = Thread { service.exportConfigResult() }
        export.start()
        pump { reading.count == 0L }
        destroy()
        exited.countDown()
        pump { !export.isAlive }
        idle()

        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    // SPEC:auto-config-backup:R14
    @Test
    fun reopenedDuringAnExport_startsOnceTheExportEnds() = reopenDuringAnExport { }

    @Test
    fun reopenedDuringAnExport_startsAlsoWhenTheExportBreaksOff() = reopenDuringAnExport { error("broken off") }

    private fun reopenDuringAnExport(end: () -> Unit) {
        val old = service
        old.onFilesRead = {
            paused.here()
            end()
        }
        val export = work { runCatching { old.exportConfigResult() } }
        pump { paused.reached }
        reopen()
        decide(true)
        assertThat(service.currentState).isEqualTo(State.DISABLED)
        // The new service's own export is refused, and that does not end the hold.
        assertThat(service.exportConfigResult()).isEqualTo(ConfigResult.Failed(null))
        idle()
        assertThat(service.currentState).isEqualTo(State.DISABLED)

        paused.goOn()
        pump { !export.isAlive }
        idle()
        // The launch, which the missing config.xml ends.
        assertThat(service.currentState).isEqualTo(State.ERROR)
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun reopenedDuringARestore_leavesTheSwapAlone() {
        val zip = writeExportFile()
        val key = Constants.getPrivateKeyFile(app).apply { writeText("replaced key") }
        decide(false, State.DISABLED)
        val old = service
        // The restore saves the settings last, with the files swapped and its rollback still there.
        set("mPreferences", object : SharedPreferences by prefs {
            override fun edit(): SharedPreferences.Editor {
                if (ConfigImporter.isRollbackPending(app.filesDir)) paused.here()
                return prefs.edit()
            }
        })
        var result: ConfigResult? = null
        val restore = work { result = old.restoreConfigFrom(zip, "") }
        pump { paused.reached }
        reopen()
        decide(true)

        assertThat(service.currentState).isEqualTo(State.DISABLED)
        assertThat(ConfigImporter.isRollbackPending(app.filesDir)).isTrue()

        decide(false)
        paused.goOn()
        pump { !restore.isAlive }
        idle()
        assertThat(result).isEqualTo(ConfigResult.Done)
        assertThat(key.readText()).isEqualTo("key")
        assertThat(get("sImportInProgress")).isEqualTo(false)
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun restoreThatOutlivesItsService_givesUpBeforeTheSwap() {
        val zip = writeExportFile()
        val key = Constants.getPrivateKeyFile(app).apply { writeText("key in use") }
        // The new service runs Syncthing, or a fault stopped it: neither may change.
        for (state in listOf(State.ACTIVE, State.DISABLED)) {
            val old = service
            paused = Pause()
            old.onFilesRead = { paused.here() }
            var result: ConfigResult? = null
            val restore = work { result = old.restoreConfigFrom(zip, "") }
            pump { paused.reached }
            reopen()
            decide(true, state)
            paused.goOn()
            pump { !restore.isAlive }
            idle()

            assertThat(result).isEqualTo(ConfigResult.Failed(null))
            assertThat(key.readText()).isEqualTo("key in use")
            assertThat(service.currentState).isEqualTo(state)
        }
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun exitWhileARestoreWaitsForAStart_changesNothing() {
        val zip = writeExportFile()
        val key = Constants.getPrivateKeyFile(app).apply { writeText("key in use") }
        decide(true, State.STARTING)
        var result: ConfigResult? = null
        val restore = work { result = service.restoreConfigFrom(zip, "") }
        pump { waitsForAStart(restore) }
        destroy()
        pump { !restore.isAlive }
        idle()

        assertThat(result).isEqualTo(ConfigResult.Failed(null))
        assertThat(key.readText()).isEqualTo("key in use")
        assertThat(get("sImportInProgress")).isEqualTo(false)
    }

    @Test
    fun holdTheMainThreadSetsTooLate_endsAgain() {
        decide(false, State.DISABLED)
        val export = work { service.exportConfigResult() }
        // The main thread does not run meanwhile. An interrupt ends the wait as its time limit does.
        while (export.stackTrace.none { it.methodName == "holdStartsOnMainThread" }) {
            check(export.isAlive)
            Thread.sleep(5)
        }
        export.interrupt()
        export.join()
        idle()

        assertThat(get("sImportInProgress")).isEqualTo(false)
    }

    @Test
    fun resetDatabase_whileStarting_waitsForTheStart() {
        decide(true, State.STARTING)

        service.onStartCommand(Intent(SyncthingService.ACTION_RESET_DATABASE), 0, 1)
        advance(5)
        assertThat(service.currentState).isEqualTo(State.STARTING)

        enter(State.ACTIVE)
        // The test has no binary, so the reset that now runs throws.
        assertThrows(RuntimeException::class.java) { advance(2) }
        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    @Test
    fun resetDatabase_whenTheStartNeverEnds_endsItAfterAMinute() {
        decide(true, State.STARTING)

        service.onStartCommand(Intent(SyncthingService.ACTION_RESET_DATABASE), 0, 1)
        advance(50)
        assertThat(service.currentState).isEqualTo(State.STARTING)

        assertThrows(RuntimeException::class.java) { advance(20) }
        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    @Test
    fun resetDatabase_afterALongExport_stillWaitsForTheNextStart() {
        decide(true, State.DISABLED)
        set("sImportInProgress", true)
        service.onStartCommand(Intent(SyncthingService.ACTION_RESET_DATABASE), 0, 1)
        advance(90)

        // The export ends and starts Syncthing, whose minute only begins now.
        set("sImportInProgress", false)
        enter(State.STARTING)
        advance(5)

        assertThat(service.currentState).isEqualTo(State.STARTING)
    }

    @Test
    fun resetDatabase_stillWaitingAtExit_isDroppedWithAWarning() {
        decide(true, State.STARTING)
        service.onStartCommand(Intent(SyncthingService.ACTION_RESET_DATABASE), 0, 1)

        destroy()
        ShadowLog.clear()
        // The test has no binary, so a reset that still ran would throw.
        advance(5)

        assertThat(ShadowLog.getLogsForTag("SyncthingService").map { it.msg })
            .containsExactly("The service is gone; dropping " + SyncthingService.ACTION_RESET_DATABASE)
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun startRequestDuringARestore_leavesConfigXmlAlone() {
        decide(true, State.DISABLED)
        set("sImportInProgress", true)

        // The state buttons send this. There is no config.xml, as in the middle of the swap.
        service.onStartCommand(Intent(SyncthingService.ACTION_START_IF_ALLOWED), 0, 1)

        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    // SPEC:run-conditions:R09
    @Test
    fun restoreThatGivesUp_carriesOutAStopDecidedMeanwhile() {
        val zip = writeExportFile()
        decide(true, State.STARTING)
        var result: ConfigResult? = null
        val restore = Thread { result = service.restoreConfigFrom(zip, "") }
        restore.start()
        pump { get("sImportInProgress") == true }
        decide(false)
        interruptWait(restore)

        assertThat(result).isInstanceOf(ConfigResult.Failed::class.java)
        enter(State.ACTIVE)
        advance(5)
        assertThat(service.currentState).isEqualTo(State.DISABLED)
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun restoreThatGivesUp_leavesNoUnpackedArchive() {
        val zip = writeExportFile()
        decide(true, State.STARTING)
        val restore = Thread { service.restoreConfigFrom(zip, "") }
        restore.start()
        pump { get("sImportInProgress") == true }
        assertThat(File(app.filesDir, ConfigImporter.STAGING_DIR).exists()).isTrue()
        interruptWait(restore)

        assertThat(File(app.filesDir, ConfigImporter.STAGING_DIR).exists()).isFalse()
    }

    // SPEC:ui-design:R20
    @Test
    fun restore_showsTheForceChoiceItLeaves() {
        val zip = writeExportFile()
        decide(false, State.DISABLED)
        prefs.edit().putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_STOP).commit()
        idle()
        assertThat(LiveRunState.current().state).isEqualTo(RunState.PAUSED_BY_YOU)
        var result: ConfigResult? = null
        val restore = Thread { result = service.restoreConfigFrom(zip, "") }
        restore.start()
        pump { !restore.isAlive }
        idle()

        assertThat(result).isEqualTo(ConfigResult.Done)
        val stored = prefs.getInt(
            Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_NO_FORCE_START_STOP)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.of(State.DISABLED, stored, -1))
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

    // Android ends the app when the access is taken away and starts the service again by itself, with
    // no intent. It asks for no startForeground() then, and may refuse one from the background.
    @Test
    fun restartByAndroidWithoutStorageAccess_doesNotAskForTheForeground() {
        set("mStoragePermissionGranted", false)

        service.onStartCommand(null, 0, 1)

        assertThat(shadowOf(service).lastForegroundNotificationId).isEqualTo(0)
        assertThat(shadowOf(service).isStoppedBySelf).isTrue()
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

    /** Writes the manual export file, with settings but no force choice in it. */
    private fun writeExportFile(): File {
        val config = ConfigXmlTestSupport.installFixture(app, "basic.xml")
        val key = Constants.getPrivateKeyFile(app).apply { writeText("key") }
        val cert = Constants.getPublicKeyFile(app).apply { writeText("cert") }
        val settings = Constants.getSharedPrefsFile(app)
        // As SharedPreferences.getAll() gives them: the restore reads no other kind of map.
        ConfigArchive.writePrefs(HashMap(mapOf(Constants.PREF_RUN_ON_WIFI to true)), settings)
        val zip = service.backupZipFile
        zip.parentFile!!.mkdirs()
        ConfigArchive.writeZip(zip, listOf(config, key, cert, settings), "")
        settings.delete()
        return zip
    }

    /** Ends the wait for a start as its time limit does: both make waitUntil give up. */
    private fun interruptWait(operation: Thread) {
        pump { waitsForAStart(operation) }
        operation.interrupt()
        pump { !operation.isAlive }
        idle()
    }

    private fun waitsForAStart(operation: Thread) = get("sImportInProgress") == true &&
        operation.stackTrace.any { it.methodName == "waitUntil" }

    /** Runs [block] off the main thread, as the backup screens do. */
    private fun work(block: () -> Unit) = Thread(block).also {
        workers.add(it)
        it.start()
    }

    /** Holds a background thread at [here] until the test calls [goOn]. */
    private class Pause {
        private val arrived = CountDownLatch(1)
        private val released = CountDownLatch(1)
        val reached get() = arrived.count == 0L

        fun here() {
            arrived.countDown()
            released.await()
        }

        fun goOn() = released.countDown()
    }

    /** Exit, and the app opened again in the same process: Android creates a new service. */
    private fun reopen() {
        destroy()
        createService()
    }

    /** Runs the main thread until [done] or, failing the test unless told otherwise, [millis]. */
    private fun pump(millis: Long = 20_000, done: () -> Boolean) {
        val deadline = System.currentTimeMillis() + millis
        while (!done()) {
            if (System.currentTimeMillis() >= deadline) {
                check(millis < 20_000) { "timed out" }
                return
            }
            idle()
            Thread.sleep(5)
        }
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
