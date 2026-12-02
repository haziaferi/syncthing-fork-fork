package com.nutomic.syncthingandroid.status

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons

/**
 * Performs the persistent notification's state button (SPEC:ui-design:R25). Registered in the
 * manifest as not exported, so only this app's pending intents reach it.
 */
class StateActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(EXTRA_ACTION) ?: return
        val action = StateAction.entries.firstOrNull { it.name == name } ?: return
        StateButtons.perform(action, context)
    }

    companion object {
        private const val EXTRA_ACTION = "action"

        @JvmStatic
        fun intent(context: Context, action: StateAction): Intent =
            Intent(context, StateActionReceiver::class.java)
                .setAction(context.packageName + ".STATE_ACTION")
                .putExtra(EXTRA_ACTION, action.name)

        /**
         * What pressing [action] in the notification sends: a broadcast to this receiver, or for
         * [StateAction.OPEN_STATUS] MainActivity on its Status page.
         */
        @JvmStatic
        fun pendingIntent(context: Context, action: StateAction): PendingIntent {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            if (action == StateAction.OPEN_STATUS) {
                val open = Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN_STATUS, true)
                // Its own request code: extras do not tell pending intents apart, and the
                // notification's plain "open the app" intent uses 0.
                return PendingIntent.getActivity(context, REQUEST_OPEN_STATUS, open, flags)
            }
            // One request code per action, past 0 and 1: extras do not tell pending intents apart,
            // so with one shared code FLAG_UPDATE_CURRENT would rewrite every action's intent.
            return PendingIntent.getBroadcast(context, action.ordinal + 2, intent(context, action), flags)
        }

        private const val REQUEST_OPEN_STATUS = 1
    }
}
