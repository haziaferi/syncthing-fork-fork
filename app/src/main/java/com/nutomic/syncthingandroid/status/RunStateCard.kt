package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BackHand
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunReasons
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import com.nutomic.syncthingandroid.theme.LocalStatusColors
import com.nutomic.syncthingandroid.theme.StatusColors

/** The colour roles of SPEC:ui-design:R06. */
enum class StateColour { PRIMARY, MUTED, WARNING, ERROR }

/**
 * What the run-state card shows (SPEC:ui-design:R23 on Status, R43 on the Run conditions
 * screens). [reasons] are the long forms; [oneLine] is "word · first short reason", or the word
 * alone. [reasonAction] is the @StringRes label of the first shown reason's action, such as
 * "Turn on location" or "Restart app".
 */
data class RunStateCardModel(
    val icon: ImageVector,
    val colourRole: StateColour,
    val word: String,
    val reasons: List<String>,
    val oneLine: String,
    val action: StateAction?,
    val reasonAction: Int?,
)

object RunStateCards {

    /** The card for the app's run state. */
    fun of(res: Resources, s: RunSnapshot): RunStateCardModel {
        val decision = s.decision
        if (decision == null) {
            // No decision while Syncthing is active: the run-condition monitor didn't load (R21's fault).
            val active = s.state == RunState.RUNNING || s.state == RunState.SYNCING ||
                s.state == RunState.PAUSED_BY_RULES
            val reasons = if (active) {
                listOf(Reason.MONITOR_NOT_LOADED)
            } else {
                // A forced state shows the user's choice, which needs no decision.
                listOfNotNull(RunReasons.forcedReason(s.state))
            }
            return build(res, s.state, reasons) { RunReasons.longText(res, it, NO_DECISION) }
                .withStoppedHelp(res, s)
        }
        return build(res, s.state, RunReasons.shown(decision, s.state)) { RunReasons.longText(res, it, decision) }
            .withStoppedHelp(res, s)
    }

    /**
     * A fault gives Status a reason and a way out (SPEC:ui-design:R23); the one-line card stays the word.
     * With no service yet (a cold start) there was no fault, so nothing is added.
     */
    private fun RunStateCardModel.withStoppedHelp(res: Resources, s: RunSnapshot): RunStateCardModel =
        if (s.state != RunState.STOPPED || !s.serviceRunning) this else copy(
            reasons = listOf(res.getString(R.string.fork_reason_stopped_long)),
            reasonAction = R.string.fork_action_restart_app,
        )

    /**
     * The card on a folder's or device's Run conditions screen (SPEC:ui-design:R43): while the app
     * runs, the object's own decision; otherwise the app's state.
     */
    fun forObject(res: Resources, s: RunSnapshot, objectDecision: Decision): RunStateCardModel {
        if (s.state != RunState.RUNNING && s.state != RunState.SYNCING) return of(res, s)
        val state = if (objectDecision.shouldRun) s.state else RunState.PAUSED_BY_RULES
        return build(res, state, RunReasons.shown(objectDecision, state)) {
            RunReasons.longText(res, it, objectDecision)
        }
    }

    private fun build(
        res: Resources,
        state: RunState,
        shown: List<Reason>,
        long: (Reason) -> String,
    ): RunStateCardModel {
        val word = res.getString(state.word)
        val oneLine = shown.firstOrNull()
            ?.let { res.getString(R.string.fork_state_with_reason, word, RunReasons.shortText(res, it)) }
            ?: word
        val actionable = shown.firstOrNull { RunReasons.words(it).action != null }
        val (icon, colour) = when (actionable) {
            null -> look(state)
            // R21 marks this reason a fault, the others with an action as needing attention (R06).
            Reason.MONITOR_NOT_LOADED -> Icons.Outlined.ErrorOutline to StateColour.ERROR
            else -> Icons.Outlined.Info to StateColour.WARNING
        }
        return RunStateCardModel(
            icon = icon,
            colourRole = colour,
            word = word,
            reasons = shown.map(long),
            oneLine = oneLine,
            action = StateButtons.buttonFor(state),
            reasonAction = actionable?.let { RunReasons.words(it).action },
        )
    }

    /** The R06 icon and colour role of a state. */
    private fun look(state: RunState): Pair<ImageVector, StateColour> = when (state) {
        RunState.RUNNING -> Icons.Outlined.CheckCircle to StateColour.PRIMARY
        RunState.SYNCING -> Icons.Outlined.Sync to StateColour.PRIMARY
        RunState.PAUSED_BY_RULES -> Icons.Outlined.PauseCircle to StateColour.MUTED
        RunState.RUNNING_ANYWAY, RunState.PAUSED_BY_YOU -> Icons.Outlined.BackHand to StateColour.PRIMARY
        RunState.STARTING -> Icons.Outlined.HourglassEmpty to StateColour.MUTED
        RunState.STOPPED -> Icons.Outlined.ErrorOutline to StateColour.ERROR
    }

    /** Stands in for the missing decision; MONITOR_NOT_LOADED's long text reads nothing from it. */
    private val NO_DECISION = Decision(false, emptyList(), false, 0)
}

internal fun StatusColors.colourFor(role: StateColour): Color = when (role) {
    StateColour.PRIMARY -> running
    StateColour.MUTED -> paused
    StateColour.WARNING -> warning
    StateColour.ERROR -> error
}

/**
 * The run-state card. [full] is Status's card (SPEC:ui-design:R23): icon, word, each reason as a
 * paragraph, and the buttons. Otherwise it is R43's one-line card: icon and [RunStateCardModel.oneLine].
 * The icon carries the state's colour and has the word as its content description (R06); the text
 * stays in the body colour.
 */
@Composable
fun RunStateCard(
    model: RunStateCardModel,
    full: Boolean,
    onAction: (StateAction) -> Unit,
    onReasonAction: (Int) -> Unit,
) {
    val tint = LocalStatusColors.current.colourFor(model.colourRole)
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(model.icon, contentDescription = model.word, tint = tint)
                Text(
                    if (full) model.word else model.oneLine,
                    style = if (full) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                )
            }
            if (full) {
                model.reasons.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                val reasonAction = model.reasonAction
                val action = model.action
                if (reasonAction != null || action != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (reasonAction != null) {
                            Button(onClick = { onReasonAction(reasonAction) }) { Text(stringResource(reasonAction)) }
                        }
                        if (action != null) {
                            TextButton(onClick = { onAction(action) }) { Text(stringResource(action.label)) }
                        }
                    }
                }
            }
        }
    }
}
