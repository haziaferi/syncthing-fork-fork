package com.nutomic.syncthingandroid.status

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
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
class RunStateCardTest {

    private val res = ApplicationProvider.getApplicationContext<Context>().resources.also {
        // English resources, whatever the test machine's locale is.
        val config = android.content.res.Configuration(it.configuration)
        config.setLocale(Locale.ENGLISH)
        @Suppress("DEPRECATION")
        it.updateConfiguration(config, it.displayMetrics)
    }

    private val onMobileDataNotAllowed = Decision(false, listOf(Reason.MOBILE_DATA_DISALLOWED), false, 0, true)
    private val onWifi = Decision(true, listOf(Reason.ON_WIFI), false, 0)

    private fun snapshot(state: RunState, decision: Decision? = null) =
        RunSnapshot(true, state, decision, 100, 3)

    // SPEC:ui-design:R43
    @Test
    fun pausedOnMobileData_oneLine() {
        val m = RunStateCards.of(res, snapshot(RunState.PAUSED_BY_RULES, onMobileDataNotAllowed))
        assertThat(m.oneLine).isEqualTo("Paused by your rules · On mobile data")
    }

    @Test
    fun running_onWifi_oneLine() {
        val m = RunStateCards.of(res, snapshot(RunState.RUNNING, onWifi))
        assertThat(m.oneLine).isEqualTo("Running · On Wi-Fi")
    }

    // SPEC:ui-design:R23
    @Test
    fun full_pausedByRules_longReasonAndRunAnyway() {
        val m = RunStateCards.of(res, snapshot(RunState.PAUSED_BY_RULES, onMobileDataNotAllowed))
        assertThat(m.word).isEqualTo("Paused by your rules")
        assertThat(m.reasons).containsExactly("Mobile data is connected, and you haven't allowed it.")
        assertThat(m.action).isEqualTo(StateAction.RUN_ANYWAY)
    }

    @Test
    fun noDecision_whileActive_monitorNotLoaded() {
        for (state in listOf(RunState.RUNNING, RunState.SYNCING, RunState.PAUSED_BY_RULES)) {
            val m = RunStateCards.of(res, snapshot(state))
            assertThat(m.reasons)
                .containsExactly("Run conditions didn't load. Restart the app; if this comes back, report it.")
            assertThat(m.reasonAction).isNotNull()
            assertThat(res.getString(m.reasonAction!!)).isEqualTo("Restart app")
        }
    }

    // SPEC:ui-design:R06
    @Test
    fun starting_hourglass_muted() {
        val m = RunStateCards.of(res, snapshot(RunState.STARTING))
        assertThat(m.icon).isEqualTo(Icons.Outlined.HourglassEmpty)
        assertThat(m.colourRole).isEqualTo(StateColour.MUTED)
        assertThat(m.word).isEqualTo("Starting")
        assertThat(m.reasons).isEmpty()
        assertThat(m.reasonAction).isNull()
        assertThat(m.oneLine).isEqualTo("Starting")
    }

    // SPEC:ui-design:R06
    @Test
    fun stopped_errorOutline_error() {
        val m = RunStateCards.of(res, snapshot(RunState.STOPPED))
        assertThat(m.icon).isEqualTo(Icons.Outlined.ErrorOutline)
        assertThat(m.colourRole).isEqualTo(StateColour.ERROR)
        assertThat(m.word).isEqualTo("Stopped")
        assertThat(m.action).isEqualTo(StateAction.OPEN_STATUS)
    }

    // SPEC:ui-design:R43
    @Test
    fun forObject_objectPaused_whileAppRuns() {
        val m = RunStateCards.forObject(res, snapshot(RunState.RUNNING, onWifi), onMobileDataNotAllowed)
        assertThat(m.oneLine).isEqualTo("Paused by your rules · On mobile data")
    }

    // SPEC:ui-design:R43
    @Test
    fun forObject_appPausedByYou_showsAppState() {
        val app = snapshot(RunState.PAUSED_BY_YOU, onWifi)
        val m = RunStateCards.forObject(res, app, onMobileDataNotAllowed)
        assertThat(m).isEqualTo(RunStateCards.of(res, app))
        assertThat(m.oneLine).isEqualTo("Paused by you · You chose Pause")
    }
}
