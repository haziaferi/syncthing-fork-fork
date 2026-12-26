package com.nutomic.syncthingandroid.status

import android.content.Context
import android.service.quicksettings.Tile
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class TileModelTest {

    private val res = ApplicationProvider.getApplicationContext<Context>().resources.also {
        // English resources, whatever the test machine's locale is.
        val config = android.content.res.Configuration(it.configuration)
        config.setLocale(Locale.ENGLISH)
        @Suppress("DEPRECATION")
        it.updateConfiguration(config, it.displayMetrics)
    }

    private fun model(state: RunState, serviceRunning: Boolean = true) =
        TileModels.of(res, RunSnapshot(serviceRunning, state, null, 100, 2))

    // SPEC:ui-design:R25
    @Test
    fun notRunning_opensApp() {
        val m = model(RunState.STOPPED, serviceRunning = false)
        assertThat(m.label).isEqualTo("Syncthing")
        assertThat(m.subtitle).isEqualTo("Not running")
        assertThat(m.state).isEqualTo(Tile.STATE_INACTIVE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_paused)
        assertThat(m.action).isNull()
        assertThat(m.opensApp).isTrue()
    }

    // SPEC:ui-design:R25
    @Test
    fun running_pauseSubtitle_active() {
        val m = model(RunState.RUNNING)
        assertThat(m.label).isEqualTo("Running")
        assertThat(m.subtitle).isEqualTo("Pause")
        assertThat(m.state).isEqualTo(Tile.STATE_ACTIVE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_running)
        assertThat(m.action).isEqualTo(StateAction.PAUSE)
        assertThat(m.opensApp).isFalse()
    }

    // SPEC:ui-design:R25
    @Test
    fun syncing_pauseSubtitle_active() {
        val m = model(RunState.SYNCING)
        assertThat(m.subtitle).isEqualTo("Pause")
        assertThat(m.state).isEqualTo(Tile.STATE_ACTIVE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_syncing)
        assertThat(m.action).isEqualTo(StateAction.PAUSE)
    }

    // SPEC:ui-design:R25
    @Test
    fun runningAnyway_followRules_active() {
        val m = model(RunState.RUNNING_ANYWAY)
        assertThat(m.subtitle).isEqualTo("Follow rules")
        assertThat(m.state).isEqualTo(Tile.STATE_ACTIVE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_running_anyway)
        assertThat(m.action).isEqualTo(StateAction.FOLLOW_RULES)
    }

    // SPEC:ui-design:R25
    @Test
    fun pausedByRules_runAnyway_inactive() {
        val m = model(RunState.PAUSED_BY_RULES)
        assertThat(m.label).isEqualTo("Paused")
        assertThat(m.subtitle).isEqualTo("Run anyway")
        assertThat(m.state).isEqualTo(Tile.STATE_INACTIVE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_paused)
        assertThat(m.action).isEqualTo(StateAction.RUN_ANYWAY)
        assertThat(m.opensApp).isFalse()
    }

    // SPEC:ui-design:R25
    @Test
    fun pausedByYou_followRules() {
        val m = model(RunState.PAUSED_BY_YOU)
        assertThat(m.label).isEqualTo("Paused by you")
        assertThat(m.subtitle).isEqualTo("Follow rules")
        assertThat(m.state).isEqualTo(Tile.STATE_INACTIVE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_paused_by_you)
        assertThat(m.action).isEqualTo(StateAction.FOLLOW_RULES)
        assertThat(m.opensApp).isFalse()
    }

    // SPEC:ui-design:R25
    @Test
    fun starting_unavailable_noAction() {
        val m = model(RunState.STARTING)
        assertThat(m.label).isEqualTo("Starting")
        assertThat(m.subtitle).isNull()
        assertThat(m.state).isEqualTo(Tile.STATE_UNAVAILABLE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_starting)
        assertThat(m.action).isNull()
        assertThat(m.opensApp).isFalse()
    }

    // SPEC:ui-design:R25
    @Test
    fun stopped_opensApp_open() {
        val m = model(RunState.STOPPED)
        assertThat(m.label).isEqualTo("Stopped")
        assertThat(m.subtitle).isEqualTo("Open")
        assertThat(m.state).isEqualTo(Tile.STATE_INACTIVE)
        assertThat(m.icon).isEqualTo(R.drawable.fork_ic_state_fault)
        assertThat(m.action).isNull()
        assertThat(m.opensApp).isTrue()
    }

    // SPEC:ui-design:R20
    // SPEC:ui-design:R25
    @Test
    fun everyState_labelIsGlanceWord() {
        for (state in RunState.entries) {
            assertWithMessage(state.name).that(model(state).label)
                .isEqualTo(res.getString(state.glanceWord))
        }
    }
}
