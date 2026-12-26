package com.nutomic.syncthingandroid.status

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Status's run-state card with its two buttons, "Turn on location" and "Run anyway", at 320 dp and
 * 200% text (SPEC:ui-design:R36). Native graphics, so text has its real width.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "en-w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RunStateCardLargeTextTest {

    private fun checkBothButtons(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val res = activity.resources
        val card = RunStateCards.of(
            res,
            RunSnapshot(
                true, RunState.PAUSED_BY_RULES,
                Decision(false, listOf(Reason.LOCATION_UNAVAILABLE), false, 0), -1, 0,
            ),
        )
        assertThat(card.reasonAction).isEqualTo(R.string.fork_action_turn_on_location)
        activity.setContent {
            StatusScreen(card, faults = emptyList(), details = null, onAction = {}, onReasonAction = {}, onFault = {})
        }
        ComposeTree.settle()
        ComposeTree.assertReachable(activity.window, res.getString(R.string.fork_action_turn_on_location))
        ComposeTree.assertReachable(activity.window, res.getString(R.string.fork_action_run_anyway))
    }

    // SPEC:ui-design:R36, SPEC:ui-design:R23
    @Test
    fun bothButtons_largeText() = checkBothButtons(2f)

    // SPEC:ui-design:R36, SPEC:ui-design:R23
    @Test
    @Config(qualifiers = "it-w320dp-h568dp-xhdpi")
    fun bothButtons_largeText_italian() = checkBothButtons(2f)

    // SPEC:ui-design:R36, SPEC:ui-design:R23
    @Test
    @Config(qualifiers = "it-w320dp-h568dp-xhdpi")
    fun bothButtons_normalText_italian() = checkBothButtons(1f)
}
