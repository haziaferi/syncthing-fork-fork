package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunReasons
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons

/**
 * The words of the persistent notification (SPEC:ui-design:R24). [publicTitle] is what the lock
 * screen shows: the state's word alone, with no count, percentage or name.
 */
data class NotificationContent(
    val title: String,
    val text: String?,
    val action: StateAction?,
    val publicTitle: String,
)

object NotificationContents {
    @JvmStatic
    fun of(res: Resources, s: RunSnapshot): NotificationContent {
        val word = res.getString(s.state.word)
        val progress = s.syncCompletion in 0..99
        var title = word
        val text: String? = when (s.state) {
            RunState.RUNNING ->
                // Completion -1 is no device connected.
                if (s.syncCompletion < 0) {
                    res.getString(R.string.fork_notification_no_devices)
                } else {
                    res.getQuantityString(R.plurals.fork_notification_up_to_date, s.onlineDevices, s.onlineDevices)
                }
            RunState.SYNCING -> {
                title = res.getString(R.string.fork_notification_progress, word, s.syncCompletion)
                res.getQuantityString(R.plurals.fork_notification_devices_connected, s.onlineDevices, s.onlineDevices)
            }
            RunState.PAUSED_BY_RULES, RunState.PAUSED_BY_YOU -> shortReason(res, s)
            RunState.RUNNING_ANYWAY -> shortReason(res, s)?.let {
                if (progress) res.getString(R.string.fork_notification_progress, it, s.syncCompletion) else it
            }
            RunState.STARTING -> null
            RunState.STOPPED -> res.getString(R.string.fork_notification_stopped_text)
        }
        return NotificationContent(title, text, StateButtons.buttonFor(s.state), word)
    }

    private fun shortReason(res: Resources, s: RunSnapshot): String? {
        val decision = s.decision
            ?: return RunReasons.forcedReason(s.state)?.let { RunReasons.shortText(res, it) }
        return RunReasons.shown(decision, s.state).firstOrNull()?.let { RunReasons.shortText(res, it) }
    }
}
