package com.nutomic.syncthingandroid.runstate

import android.os.Looper
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.RunConditionEvaluator
import com.nutomic.syncthingandroid.service.SyncthingService.State
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class LiveRunStateTest {

    private val seen = mutableListOf<RunSnapshot>()
    private val listener: (RunSnapshot) -> Unit = { seen.add(it) }

    @Before
    fun setUp() {
        LiveRunState.resetForTest()
        LiveRunState.addListener(listener)
    }

    @After
    fun tearDown() {
        LiveRunState.removeListener(listener)
        LiveRunState.resetForTest()
    }

    @Test
    fun initial_isNotRunning() {
        val s = LiveRunState.current()
        assertThat(s).isEqualTo(RunSnapshot(false, RunState.STOPPED, null, -1, 0))
        assertThat(LiveRunState.snapshot.value).isEqualTo(s)
    }

    @Test
    fun serviceActive_followRules_isRunning() {
        LiveRunState.onForceChoice(Constants.BTNSTATE_NO_FORCE_START_STOP)
        LiveRunState.onServiceState(State.ACTIVE)

        val s = LiveRunState.current()
        assertThat(s.serviceRunning).isTrue()
        assertThat(s.state).isEqualTo(RunState.RUNNING)
        assertThat(seen.last()).isEqualTo(s)
    }

    // SPEC:ui-design:R25
    @Test
    fun forceStop_whileStillActive_isPausedByYou() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onForceChoice(Constants.BTNSTATE_FORCE_STOP)

        assertThat(LiveRunState.current().state).isEqualTo(RunState.PAUSED_BY_YOU)
        assertThat(LiveRunState.snapshot.value.state).isEqualTo(RunState.PAUSED_BY_YOU)
        assertThat(seen.last().state).isEqualTo(RunState.PAUSED_BY_YOU)
    }

    @Test
    fun completion42_isSyncing() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onCompletion(42, 3)

        val s = LiveRunState.current()
        assertThat(s.state).isEqualTo(RunState.SYNCING)
        assertThat(s.syncCompletion).isEqualTo(42)
        assertThat(s.onlineDevices).isEqualTo(3)
    }

    @Test
    fun completionMinusOne_isRunningNotSyncing() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onCompletion(42, 1)
        LiveRunState.onCompletion(-1, 0)

        val s = LiveRunState.current()
        assertThat(s.state).isEqualTo(RunState.RUNNING)
        assertThat(s.syncCompletion).isEqualTo(-1)
        assertThat(s.onlineDevices).isEqualTo(0)
    }

    @Test
    fun serviceGone_isNotRunning() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onDecision(decision(true))
        LiveRunState.onCompletion(42, 2)
        LiveRunState.onServiceGone()

        val s = LiveRunState.current()
        assertThat(s).isEqualTo(RunSnapshot(false, RunState.STOPPED, null, -1, 0))
        assertThat(seen.last()).isEqualTo(s)
    }

    @Test
    fun sameInput_notifiesOnce() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onCompletion(100, 2)
        LiveRunState.onCompletion(100, 2)
        LiveRunState.onForceChoice(Constants.BTNSTATE_NO_FORCE_START_STOP)

        assertThat(seen).hasSize(2)
    }

    @Test
    fun decision_isKeptInSnapshot() {
        val d = decision(false, RunConditionEvaluator.Reason.NOT_ON_WIFI)
        LiveRunState.onServiceState(State.DISABLED)
        LiveRunState.onDecision(d)

        val s = LiveRunState.current()
        assertThat(s.decision).isSameInstanceAs(d)
        assertThat(s.state).isEqualTo(RunState.PAUSED_BY_RULES)
        assertThat(seen.last().decision).isSameInstanceAs(d)
    }

    // SPEC:ui-design:R20
    @Test
    fun crashThenDisabled_isStopped() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onFault()
        LiveRunState.onServiceState(State.DISABLED)

        assertThat(LiveRunState.current().state).isEqualTo(RunState.STOPPED)
        assertThat(LiveRunState.current().serviceRunning).isTrue()

        // A restarted service that goes straight to DISABLED still reads Stopped.
        LiveRunState.onServiceGone()
        LiveRunState.onServiceState(State.DISABLED)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.STOPPED)
    }

    // SPEC:ui-design:R20
    @Test
    fun userExit_clearsFault() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onFault()
        LiveRunState.onServiceState(State.DISABLED)
        LiveRunState.onUserExit()
        LiveRunState.onServiceGone()

        // Reopened while the rules pause it: no fault is shown until one happens again.
        LiveRunState.onServiceState(State.DISABLED)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.PAUSED_BY_RULES)
    }

    @Test
    fun faultClearedByStarting() {
        LiveRunState.onServiceState(State.ERROR)
        LiveRunState.onServiceState(State.DISABLED)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.STOPPED)

        LiveRunState.onServiceState(State.STARTING)
        LiveRunState.onServiceState(State.DISABLED)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.PAUSED_BY_RULES)
    }

    @Test
    fun portTakenAfterRestart_isStopped() {
        LiveRunState.onServiceState(State.INIT)
        LiveRunState.onFault()

        assertThat(LiveRunState.current().state).isEqualTo(RunState.STOPPED)
    }

    // SPEC:ui-design:R25
    @Test
    fun faultThenPause_isPausedByYou() {
        LiveRunState.onServiceState(State.ERROR)
        LiveRunState.onServiceState(State.DISABLED)

        LiveRunState.onForceChoice(Constants.BTNSTATE_FORCE_STOP)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.PAUSED_BY_YOU)

        // "Run anyway" starts Syncthing; until it does, the fault still reads Stopped (R20).
        LiveRunState.onForceChoice(Constants.BTNSTATE_FORCE_START)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.STOPPED)
        LiveRunState.onServiceState(State.STARTING)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.STARTING)
        LiveRunState.onServiceState(State.ACTIVE)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.RUNNING_ANYWAY)
    }

    // SPEC:ui-design:R20
    @Test
    fun crashWhileRunningAnyway_isStopped() {
        LiveRunState.onForceChoice(Constants.BTNSTATE_FORCE_START)
        LiveRunState.onServiceState(State.ACTIVE)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.RUNNING_ANYWAY)

        LiveRunState.onServiceState(State.ERROR)
        LiveRunState.onServiceState(State.DISABLED)

        assertThat(LiveRunState.current().state).isEqualTo(RunState.STOPPED)
    }

    @Test
    fun completionAfterGone_ignored() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onServiceGone()
        seen.clear()
        LiveRunState.onCompletion(42, 2)

        assertThat(LiveRunState.current()).isEqualTo(RunSnapshot(false, RunState.STOPPED, null, -1, 0))
        assertThat(seen).isEmpty()
    }

    @Test
    fun equivalentDecision_notifiesOnce() {
        val first = decision(false, RunConditionEvaluator.Reason.NOT_ON_WIFI)
        LiveRunState.onServiceState(State.DISABLED)
        seen.clear()
        LiveRunState.onDecision(first)
        LiveRunState.onDecision(decision(false, RunConditionEvaluator.Reason.NOT_ON_WIFI))

        assertThat(seen).hasSize(1)
        assertThat(LiveRunState.current().decision).isSameInstanceAs(first)

        LiveRunState.onDecision(decision(false, RunConditionEvaluator.Reason.NOT_CHARGING))
        assertThat(seen).hasSize(2)
        assertThat(LiveRunState.current().decision!!.reasons)
            .containsExactly(RunConditionEvaluator.Reason.NOT_CHARGING)
    }

    @Test
    fun stopped_resetsCompletion() {
        LiveRunState.onServiceState(State.ACTIVE)
        LiveRunState.onCompletion(42, 3)
        LiveRunState.onServiceState(State.DISABLED)

        val s = LiveRunState.current()
        assertThat(s.syncCompletion).isEqualTo(-1)
        assertThat(s.onlineDevices).isEqualTo(0)

        LiveRunState.onServiceState(State.ACTIVE)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.RUNNING)
    }

    @Test
    fun offMainInput_deliversCurrentSnapshotOnce() {
        val worker = Thread {
            LiveRunState.onServiceState(State.ACTIVE)
            LiveRunState.onCompletion(42, 1)
        }
        worker.start()
        worker.join()
        assertThat(seen).isEmpty()

        shadowOf(Looper.getMainLooper()).idle()

        assertThat(seen).hasSize(1)
        assertThat(seen.single().state).isEqualTo(RunState.SYNCING)
    }

    // SPEC:ui-design:R43: an evaluation the snapshot keeps as the same still tells the object card.
    @Test
    fun evaluations_countEveryDecision_evenWithTheSameOutcome() {
        val before = LiveRunState.evaluations.value
        val first = decision(true, RunConditionEvaluator.Reason.ON_WIFI)
        LiveRunState.onDecision(first)
        LiveRunState.onDecision(decision(true, RunConditionEvaluator.Reason.ON_WIFI))
        assertThat(LiveRunState.current().decision).isSameInstanceAs(first)
        assertThat(LiveRunState.evaluations.value).isEqualTo(before + 2)
    }

    private fun decision(shouldRun: Boolean, vararg reasons: RunConditionEvaluator.Reason) =
        RunConditionEvaluator.Decision(shouldRun, reasons.toList(), false, 0)
}
