package com.nutomic.syncthingandroid.runstate

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.core.util.Consumer
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.RunConditionMonitor
import com.nutomic.syncthingandroid.service.SyncthingService

/**
 * What the state button does when pressed (SPEC:ui-design:R25). [forceStateAfter] is the force
 * choice it stores, or null when pressing it stores nothing.
 */
enum class StateAction(@StringRes val label: Int, val forceStateAfter: Int?) {
    PAUSE(R.string.fork_action_pause, Constants.BTNSTATE_FORCE_STOP),
    RUN_ANYWAY(R.string.fork_action_run_anyway, Constants.BTNSTATE_FORCE_START),
    FOLLOW_RULES(R.string.fork_action_follow_rules, Constants.BTNSTATE_NO_FORCE_START_STOP),
    OPEN_STATUS(R.string.fork_action_open, null)
}

/** The state button's action in this state, or null when there is none (SPEC:ui-design:R25). */
val RunState.button: StateAction?
    get() = StateButtons.buttonFor(this)

object StateButtons {
    /** The state button's action in [state], or null when there is none (SPEC:ui-design:R25). */
    @JvmStatic
    fun buttonFor(state: RunState): StateAction? = when (state) {
        RunState.RUNNING, RunState.SYNCING -> StateAction.PAUSE
        RunState.PAUSED_BY_RULES -> StateAction.RUN_ANYWAY
        RunState.RUNNING_ANYWAY, RunState.PAUSED_BY_YOU -> StateAction.FOLLOW_RULES
        RunState.STARTING -> null
        RunState.STOPPED -> StateAction.OPEN_STATUS
    }

    /**
     * Stores the action's force choice and asks the run-condition monitor to decide again.
     * Returns true when it did. [StateAction.OPEN_STATUS] stores and sends nothing and returns
     * false: opening Status is the caller's job.
     */
    @JvmStatic
    fun perform(action: StateAction, prefs: SharedPreferences, send: Consumer<Intent>): Boolean {
        val force = action.forceStateAfter ?: return false
        prefs.edit { putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, force) }
        send.accept(Intent(RunConditionMonitor.ACTION_UPDATE_SHOULDRUN_DECISION))
        return true
    }

    /**
     * [perform] with the default preferences and the app's local broadcasts. "Run anyway" and
     * "Follow rules" also ask a running service to start Syncthing, as the monitor passes on
     * changed decisions only: Syncthing may be stopped though the last decision was to run.
     */
    @JvmStatic
    fun perform(action: StateAction, context: Context): Boolean {
        val broadcasts = LocalBroadcastManager.getInstance(context)
        val performed = perform(action, PreferenceManager.getDefaultSharedPreferences(context)) {
            broadcasts.sendBroadcast(it)
        }
        val starts = action == StateAction.RUN_ANYWAY || action == StateAction.FOLLOW_RULES
        if (starts && LiveRunState.current().serviceRunning) {
            try {
                context.startService(
                    Intent(context, SyncthingService::class.java)
                        .setAction(SyncthingService.ACTION_START_IF_ALLOWED)
                )
            } catch (e: IllegalStateException) {
                // From the background; the monitor still acts on a changed decision.
                Log.w("StateButtons", "Android did not let the button ask for a start", e)
            }
        }
        return performed
    }
}
