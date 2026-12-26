package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import androidx.annotation.DrawableRes
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunReasons
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons

/** Which role colour draws the widget's icon (SPEC:ui-design:R06, R26). */
enum class WidgetTint { PRIMARY, MUTED, ERROR }

/**
 * What the home-screen widget shows and does (SPEC:ui-design:R26). The button performs [action];
 * with the app exited there is none, and a tap opens the app when [opensApp]. It takes no
 * device, folder or network name, so none can appear.
 */
data class WidgetModel(
    val word: String,
    val line: String?,
    @DrawableRes val icon: Int,
    val tint: WidgetTint,
    val action: StateAction?,
    val opensApp: Boolean,
)

object WidgetModels {

    /**
     * The widget for [s]: the glance word (SPEC:ui-design:R20), a line with the count or the
     * reason, the state's icon and its button. With the app exited it reads "Syncthing",
     * "Not running".
     */
    @JvmStatic
    fun of(res: Resources, s: RunSnapshot): WidgetModel {
        if (!s.serviceRunning) {
            return WidgetModel(
                word = res.getString(R.string.fork_tile_app_label),
                line = res.getString(R.string.fork_tile_not_running),
                icon = R.drawable.fork_ic_state_paused,
                tint = WidgetTint.MUTED,
                action = null,
                opensApp = true,
            )
        }
        val word = res.getString(s.state.glanceWord)
        val button = StateButtons.buttonFor(s.state)
        return when (s.state) {
            RunState.RUNNING ->
                WidgetModel(word, runningLine(res, s), R.drawable.fork_ic_state_running, WidgetTint.PRIMARY, button, false)
            RunState.SYNCING ->
                WidgetModel(word, syncingLine(res, s), R.drawable.fork_ic_state_syncing, WidgetTint.PRIMARY, button, false)
            RunState.RUNNING_ANYWAY ->
                WidgetModel(word, reason(res, s), R.drawable.fork_ic_state_running_anyway, WidgetTint.PRIMARY, button, false)
            RunState.PAUSED_BY_RULES ->
                WidgetModel(word, reason(res, s), R.drawable.fork_ic_state_paused, WidgetTint.MUTED, button, false)
            RunState.PAUSED_BY_YOU ->
                WidgetModel(word, reason(res, s), R.drawable.fork_ic_state_paused_by_you, WidgetTint.PRIMARY, button, false)
            RunState.STARTING ->
                WidgetModel(word, null, R.drawable.fork_ic_state_starting, WidgetTint.MUTED, null, false)
            RunState.STOPPED ->
                WidgetModel(
                    word, res.getString(R.string.fork_notification_stopped_text),
                    R.drawable.fork_ic_state_fault, WidgetTint.ERROR, button, false,
                )
        }
    }

    // Completion -1 is no device connected.
    private fun runningLine(res: Resources, s: RunSnapshot): String =
        if (s.syncCompletion < 0) {
            res.getString(R.string.fork_notification_no_devices)
        } else {
            res.getQuantityString(R.plurals.fork_notification_up_to_date, s.onlineDevices, s.onlineDevices)
        }

    private fun syncingLine(res: Resources, s: RunSnapshot): String =
        if (s.syncCompletion < 0) {
            res.getString(R.string.fork_notification_no_devices)
        } else {
            res.getQuantityString(
                R.plurals.fork_widget_progress, s.onlineDevices,
                s.syncCompletion.coerceAtMost(100), s.onlineDevices,
            )
        }

    /** The first short reason; a forced state shows the user's choice even with no decision. */
    private fun reason(res: Resources, s: RunSnapshot): String? {
        val decision = s.decision
            ?: return RunReasons.forcedReason(s.state)?.let { RunReasons.shortText(res, it) }
        return RunReasons.shown(decision, s.state).firstOrNull()?.let { RunReasons.shortText(res, it) }
    }
}
