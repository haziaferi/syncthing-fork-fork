package com.nutomic.syncthingandroid.status

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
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
class NotificationContentTest {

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
    ) = RunSnapshot(true, state, decision, completion, devices)

    private fun content(s: RunSnapshot) = NotificationContents.of(res, s)

    // SPEC:ui-design:R24
    @Test
    fun running_upToDate_threeDevices() {
        val c = content(snapshot(RunState.RUNNING))
        assertThat(c.title).isEqualTo("Running")
        assertThat(c.text).isEqualTo("Up to date · 3 devices")
        assertThat(c.action).isEqualTo(StateAction.PAUSE)
    }

    // SPEC:ui-design:R24
    @Test
    fun running_oneDevice_singular() {
        val c = content(snapshot(RunState.RUNNING, devices = 1))
        assertThat(c.text).isEqualTo("Up to date · 1 device")
    }

    // SPEC:ui-design:R24
    @Test
    fun running_noDevices() {
        val c = content(snapshot(RunState.RUNNING, completion = -1, devices = 0))
        assertThat(c.title).isEqualTo("Running")
        assertThat(c.text).isEqualTo("No devices connected")
    }

    // SPEC:ui-design:R24
    @Test
    fun syncing_42() {
        val c = content(snapshot(RunState.SYNCING, completion = 42))
        assertThat(c.title).isEqualTo("Syncing · 42%")
        assertThat(c.text).isEqualTo("3 devices connected")
        assertThat(c.action).isEqualTo(StateAction.PAUSE)
    }

    // SPEC:ui-design:R24
    @Test
    fun syncing_0_isShown() {
        val c = content(snapshot(RunState.SYNCING, completion = 0, devices = 1))
        assertThat(c.title).isEqualTo("Syncing · 0%")
        assertThat(c.text).isEqualTo("1 device connected")
    }

    // SPEC:ui-design:R24
    @Test
    fun pausedByRules_onMobileData() {
        val decision = Decision(false, listOf(Reason.MOBILE_DATA_DISALLOWED), false, 0, true)
        val c = content(snapshot(RunState.PAUSED_BY_RULES, decision = decision))
        assertThat(c.title).isEqualTo("Paused by your rules")
        assertThat(c.text).isEqualTo("On mobile data")
        assertThat(c.action).isEqualTo(StateAction.RUN_ANYWAY)
    }

    // SPEC:ui-design:R24
    @Test
    fun pausedByRules_noDecision_hasNoText() {
        val c = content(snapshot(RunState.PAUSED_BY_RULES))
        assertThat(c.text).isNull()
    }

    // SPEC:ui-design:R24
    @Test
    fun pausedByYou_noDecision_hasYourChoice() {
        val c = content(snapshot(RunState.PAUSED_BY_YOU))
        assertThat(c.text).isEqualTo("You chose Pause")
    }

    // SPEC:ui-design:R24
    @Test
    fun pausedByYou_showsYourChoice() {
        val decision = Decision(true, listOf(Reason.ON_WIFI), false, 0)
        val c = content(snapshot(RunState.PAUSED_BY_YOU, decision = decision))
        assertThat(c.title).isEqualTo("Paused by you")
        assertThat(c.text).isEqualTo("You chose Pause")
        assertThat(c.action).isEqualTo(StateAction.FOLLOW_RULES)
    }

    // SPEC:ui-design:R24
    @Test
    fun runningAnyway_syncing() {
        val decision = Decision(false, listOf(Reason.NOT_CHARGING), false, 0)
        val c = content(snapshot(RunState.RUNNING_ANYWAY, completion = 42, decision = decision))
        assertThat(c.title).isEqualTo("Running anyway")
        assertThat(c.text).isEqualTo("You chose Run anyway · 42%")
        assertThat(c.action).isEqualTo(StateAction.FOLLOW_RULES)
    }

    // SPEC:ui-design:R24
    @Test
    fun runningAnyway_idle_hasTheReasonAlone() {
        val decision = Decision(false, listOf(Reason.NOT_CHARGING), false, 0)
        val c = content(snapshot(RunState.RUNNING_ANYWAY, completion = 100, decision = decision))
        assertThat(c.text).isEqualTo("You chose Run anyway")
    }

    // SPEC:ui-design:R24
    @Test
    fun starting_noTextNoAction() {
        val c = content(snapshot(RunState.STARTING, completion = -1))
        assertThat(c.title).isEqualTo("Starting")
        assertThat(c.text).isNull()
        assertThat(c.action).isNull()
    }

    // SPEC:ui-design:R24
    @Test
    fun stopped_openStatus() {
        val c = content(snapshot(RunState.STOPPED, completion = -1))
        assertThat(c.title).isEqualTo("Stopped")
        assertThat(c.text).isEqualTo("Open Status to see why.")
        assertThat(c.action).isEqualTo(StateAction.OPEN_STATUS)
    }

    // SPEC:ui-design:R24
    @Test
    fun publicTitle_isWordOnly() {
        for (state in RunState.values()) {
            val c = content(snapshot(state, completion = 42, devices = 3))
            assertWithMessage("$state").that(c.publicTitle).isEqualTo(res.getString(state.word))
            assertWithMessage("$state").that(c.publicTitle).doesNotContainMatch("[0-9]")
        }
    }
}
