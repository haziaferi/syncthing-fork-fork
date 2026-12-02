package com.nutomic.syncthingandroid.runstate

import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.RunConditionEvaluator
import com.nutomic.syncthingandroid.service.SyncthingService.State
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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

    private fun decision(shouldRun: Boolean, vararg reasons: RunConditionEvaluator.Reason) =
        RunConditionEvaluator.Decision(shouldRun, reasons.toList(), false, 0)
}
