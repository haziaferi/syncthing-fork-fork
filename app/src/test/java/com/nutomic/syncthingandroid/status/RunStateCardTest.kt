package com.nutomic.syncthingandroid.status

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BackHand
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SwapHorizontalCircle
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
            // R21 marks this reason a fault, so the card looks like one (R06).
            assertThat(m.icon).isEqualTo(Icons.Outlined.ErrorOutline)
            assertThat(m.colourRole).isEqualTo(StateColour.ERROR)
        }
    }

    // SPEC:ui-design:R06
    @Test
    fun locationOff_info_warning() {
        val decision = Decision(false, listOf(Reason.LOCATION_UNAVAILABLE), false, 0)
        val m = RunStateCards.of(res, snapshot(RunState.PAUSED_BY_RULES, decision))
        assertThat(m.icon).isEqualTo(Icons.Outlined.Info)
        assertThat(m.colourRole).isEqualTo(StateColour.WARNING)
        assertThat(res.getString(m.reasonAction!!)).isEqualTo("Turn on location")
    }

    // SPEC:ui-design:R21
    @Test
    fun locationOnlyWhileOpen_info_warning_openSettings() {
        val decision = Decision(false, listOf(Reason.LOCATION_ONLY_WHILE_OPEN), false, 0)
        val m = RunStateCards.of(res, snapshot(RunState.PAUSED_BY_RULES, decision))
        assertThat(m.icon).isEqualTo(Icons.Outlined.Info)
        assertThat(m.colourRole).isEqualTo(StateColour.WARNING)
        assertThat(m.oneLine).isEqualTo("Paused by your rules · Location allowed only while the app is open")
        assertThat(res.getString(m.reasonAction!!)).isEqualTo("Open settings")
    }

    // SPEC:ui-design:R23
    @Test
    fun pausedByYou_noDecision_showsYourChoice() {
        val m = RunStateCards.of(res, snapshot(RunState.PAUSED_BY_YOU))
        assertThat(m.reasons).hasSize(1)
        assertThat(m.oneLine).isEqualTo("Paused by you · You chose Pause")
        assertThat(m.reasonAction).isNull()
    }

    // SPEC:ui-design:R23
    @Test
    fun runningAnyway_noDecision_showsYourChoice() {
        val m = RunStateCards.of(res, snapshot(RunState.RUNNING_ANYWAY))
        assertThat(m.reasons).hasSize(1)
        assertThat(m.oneLine).isEqualTo("Running anyway · You chose Run anyway")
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
    // SPEC:ui-design:R03: a pause the user's rules or the user chose is no warning and no error.
    @Test
    fun everyState_hasItsIconAndColour() {
        val looks = mapOf(
            RunState.RUNNING to (Icons.Outlined.CheckCircle to StateColour.PRIMARY),
            RunState.SYNCING to (Icons.Outlined.SwapHorizontalCircle to StateColour.PRIMARY),
            RunState.PAUSED_BY_RULES to (Icons.Outlined.PauseCircle to StateColour.MUTED),
            RunState.RUNNING_ANYWAY to (Icons.Outlined.PlayCircle to StateColour.PRIMARY),
            RunState.PAUSED_BY_YOU to (Icons.Outlined.BackHand to StateColour.PRIMARY),
            RunState.STARTING to (Icons.Outlined.HourglassEmpty to StateColour.MUTED),
            RunState.STOPPED to (Icons.Outlined.ErrorOutline to StateColour.ERROR),
        )
        assertThat(looks.keys).containsExactlyElementsIn(RunState.entries)
        for ((state, look) in looks) {
            // Neither reason has an action, which would change the look to "needs attention".
            val decision = if (state == RunState.PAUSED_BY_RULES) onMobileDataNotAllowed else onWifi
            val m = RunStateCards.of(res, snapshot(state, decision))
            assertWithMessage("$state").that(m.icon to m.colourRole).isEqualTo(look)
        }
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

    // SPEC:ui-design:R23
    @Test
    fun stopped_reasonAndRestart() {
        val m = RunStateCards.of(res, snapshot(RunState.STOPPED))
        assertThat(m.reasons).containsExactly(
            "Syncthing stopped because of an error. Restart the app; if this comes back, report it.",
        )
        assertThat(m.reasonAction).isEqualTo(com.nutomic.syncthingandroid.R.string.fork_action_restart_app)
        assertThat(m.oneLine).isEqualTo("Stopped")
    }

    // SPEC:ui-design:R23
    @Test
    fun notRunning_noFaultReason() {
        // Before the service reports in (a cold start), there was no fault to explain.
        val m = RunStateCards.of(res, RunSnapshot(false, RunState.STOPPED, null, -1, 0))
        assertThat(m.reasons).isEmpty()
        assertThat(m.reasonAction).isNull()
    }

    // SPEC:ui-design:R43: the object's conditions are read only when its card shows them.
    @Test
    fun forObject_readsTheObjectDecisionOnlyWhileTheAppRuns() {
        var reads = 0
        val read = { reads++; onWifi }
        RunStateCards.forObject(res, snapshot(RunState.PAUSED_BY_RULES, onMobileDataNotAllowed), read)
        RunStateCards.forObject(res, RunSnapshot(false, RunState.STOPPED, null, -1, 0), read)
        assertThat(reads).isEqualTo(0)
        RunStateCards.forObject(res, snapshot(RunState.SYNCING, onWifi), read)
        assertThat(reads).isEqualTo(1)
    }

    // SPEC:ui-design:R03, SPEC:ui-design:R20: Stopped is kept for faults.
    @Test
    fun notRunning_mutedNotRunning_onStatusAndObjectCards() {
        val s = RunSnapshot(false, RunState.STOPPED, null, -1, 0)
        for (m in listOf(RunStateCards.of(res, s), RunStateCards.forObject(res, s, onWifi))) {
            assertThat(m.word).isEqualTo("Not running")
            assertThat(m.oneLine).isEqualTo("Not running")
            assertThat(m.icon).isEqualTo(Icons.Outlined.PauseCircle)
            assertThat(m.colourRole).isEqualTo(StateColour.MUTED)
            assertThat(m.action).isNull()
        }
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

    // SPEC:ui-design:R43
    @Test
    fun forObject_objectMayRun_appSyncing_keepsSyncing() {
        val m = RunStateCards.forObject(res, snapshot(RunState.SYNCING, onWifi), onWifi)
        assertThat(m.word).isEqualTo("Syncing")
        assertThat(m.oneLine).isEqualTo("Syncing · On Wi-Fi")
    }

    // SPEC:ui-design:R43: "Run anyway" starts the app, but a folder's own conditions still pause it.
    @Test
    fun forObject_objectPaused_whileRunningAnyway() {
        val m = RunStateCards.forObject(res, snapshot(RunState.RUNNING_ANYWAY, onWifi), onMobileDataNotAllowed)
        assertThat(m.oneLine).isEqualTo("Paused by your rules · On mobile data")
        assertThat(m.colourRole).isEqualTo(StateColour.MUTED)
    }

    // SPEC:ui-design:R43
    @Test
    fun forObject_objectMayRun_whileRunningAnyway_keepsYourChoice() {
        val m = RunStateCards.forObject(res, snapshot(RunState.RUNNING_ANYWAY, onMobileDataNotAllowed), onWifi)
        assertThat(m.oneLine).isEqualTo("Running anyway · You chose Run anyway")
    }
}
