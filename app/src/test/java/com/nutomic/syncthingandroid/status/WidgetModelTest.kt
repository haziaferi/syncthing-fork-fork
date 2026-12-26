package com.nutomic.syncthingandroid.status

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class WidgetModelTest {

    private val res = ApplicationProvider.getApplicationContext<Context>().resources.also {
        // English resources, whatever the test machine's locale is.
        val config = android.content.res.Configuration(it.configuration)
        config.setLocale(Locale.ENGLISH)
        @Suppress("DEPRECATION")
        it.updateConfiguration(config, it.displayMetrics)
    }

    private fun snapshot(
        state: RunState,
        completion: Int = 100,
        devices: Int = 3,
        decision: Decision? = null,
        serviceRunning: Boolean = true,
    ) = RunSnapshot(serviceRunning, state, decision, completion, devices)

    private fun model(s: RunSnapshot) = WidgetModels.of(res, s)

    // SPEC:ui-design:R26
    @Test
    fun notRunning_syncthingNotRunning_opensApp() {
        val m = model(snapshot(RunState.STOPPED, completion = -1, devices = 0, serviceRunning = false))
        assertThat(m.word).isEqualTo("Syncthing")
        assertThat(m.line).isEqualTo("Not running")
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_paused)
        assertThat(m.tint).isEqualTo(WidgetTint.MUTED)
        assertThat(m.action).isNull()
        assertThat(m.opensApp).isTrue()
    }

    // SPEC:ui-design:R26
    @Test
    fun running_upToDate_threeDevices() {
        val m = model(snapshot(RunState.RUNNING))
        assertThat(m.word).isEqualTo("Running")
        assertThat(m.line).isEqualTo("Up to date · 3 devices")
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_running)
        assertThat(m.tint).isEqualTo(WidgetTint.PRIMARY)
        assertThat(m.action).isEqualTo(StateAction.PAUSE)
        assertThat(m.opensApp).isFalse()
    }

    // SPEC:ui-design:R26
    @Test
    fun running_oneDevice_singular() {
        val m = model(snapshot(RunState.RUNNING, devices = 1))
        assertThat(m.line).isEqualTo("Up to date · 1 device")
    }

    // SPEC:ui-design:R26
    @Test
    fun running_noDevices() {
        val m = model(snapshot(RunState.RUNNING, completion = -1, devices = 0))
        assertThat(m.word).isEqualTo("Running")
        assertThat(m.line).isEqualTo("No devices connected")
    }

    // SPEC:ui-design:R26
    @Test
    fun syncing_42_threeDevices() {
        val m = model(snapshot(RunState.SYNCING, completion = 42))
        assertThat(m.word).isEqualTo("Syncing")
        assertThat(m.line).isEqualTo("42% · 3 devices")
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_syncing)
        assertThat(m.tint).isEqualTo(WidgetTint.PRIMARY)
        assertThat(m.action).isEqualTo(StateAction.PAUSE)
    }

    // SPEC:ui-design:R26
    @Test
    fun syncing_oneDevice_singular() {
        val m = model(snapshot(RunState.SYNCING, completion = 42, devices = 1))
        assertThat(m.line).isEqualTo("42% · 1 device")
    }

    // SPEC:ui-design:R26
    @Test
    fun syncing_noDevicesLeft_neverShowsMinusOne() {
        val m = model(snapshot(RunState.SYNCING, completion = -1, devices = 0))
        assertThat(m.line).isEqualTo("No devices connected")
    }

    // SPEC:ui-design:R26
    @Test
    fun pausedByRules_noWifi_glanceWord() {
        val decision = Decision(false, listOf(Reason.NOT_ON_WIFI), false, 0)
        val m = model(snapshot(RunState.PAUSED_BY_RULES, decision = decision))
        assertThat(m.word).isEqualTo("Paused")
        assertThat(m.line).isEqualTo("No Wi-Fi")
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_paused)
        assertThat(m.tint).isEqualTo(WidgetTint.MUTED)
        assertThat(m.action).isEqualTo(StateAction.RUN_ANYWAY)
        assertThat(m.opensApp).isFalse()
    }

    // SPEC:ui-design:R26
    @Test
    fun pausedByYou_noDecision_yourChoice() {
        val m = model(snapshot(RunState.PAUSED_BY_YOU))
        assertThat(m.word).isEqualTo("Paused by you")
        assertThat(m.line).isEqualTo("You chose Pause")
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_paused_by_you)
        assertThat(m.tint).isEqualTo(WidgetTint.PRIMARY)
        assertThat(m.action).isEqualTo(StateAction.FOLLOW_RULES)
    }

    // SPEC:ui-design:R26
    @Test
    fun runningAnyway_decision_yourChoice() {
        val decision = Decision(false, listOf(Reason.NOT_CHARGING), false, 0)
        val m = model(snapshot(RunState.RUNNING_ANYWAY, completion = 42, decision = decision))
        assertThat(m.word).isEqualTo("Running anyway")
        assertThat(m.line).isEqualTo("You chose Run anyway")
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_running_anyway)
        assertThat(m.tint).isEqualTo(WidgetTint.PRIMARY)
        assertThat(m.action).isEqualTo(StateAction.FOLLOW_RULES)
    }

    // SPEC:ui-design:R26
    @Test
    fun starting_noLine_noAction() {
        val m = model(snapshot(RunState.STARTING, completion = -1))
        assertThat(m.word).isEqualTo("Starting")
        assertThat(m.line).isNull()
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_starting)
        assertThat(m.tint).isEqualTo(WidgetTint.MUTED)
        assertThat(m.action).isNull()
        assertThat(m.opensApp).isFalse()
    }

    // SPEC:ui-design:R26
    @Test
    fun stopped_openStatus_error() {
        val m = model(snapshot(RunState.STOPPED, completion = -1))
        assertThat(m.word).isEqualTo("Stopped")
        assertThat(m.line).isEqualTo("Open Status to see why.")
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_fault)
        assertThat(m.tint).isEqualTo(WidgetTint.ERROR)
        assertThat(m.action).isEqualTo(StateAction.OPEN_STATUS)
        assertThat(res.getString(m.action!!.label)).isEqualTo("Open")
    }

    // SPEC:ui-design:R26
    @Test
    fun everyState_wordIsGlanceWord() {
        for (state in RunState.values()) {
            val m = model(snapshot(state, completion = 42))
            assertWithMessage("$state").that(m.word).isEqualTo(res.getString(state.glanceWord))
        }
    }
}
