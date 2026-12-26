package com.nutomic.syncthingandroid.status

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons

/**
 * Performs the widget's state button (SPEC:ui-design:R25). The notification's button goes through
 * ShortcutActivity instead ([notificationAction]). Registered in the manifest as not exported, so
 * only this app's pending intents reach it.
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

        /** Opens the app as its launcher icon does, so onboarding runs when it is not finished. */
        fun launchIntent(context: Context): Intent =
            (context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(context, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** [launchIntent] for the widget's text and the tile while the app is exited. */
        fun launchPendingIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context, REQUEST_OPEN_APP, launchIntent(context),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        /**
         * The notification's state button. The notification can show on the lock screen, and a
         * broadcast would run there without unlocking, so the button starts ShortcutActivity
         * instead: Android asks a locked phone to unlock before it starts an activity. API 31+
         * also marks the action as needing authentication (SPEC:ui-design:R24).
         */
        @JvmStatic
        fun notificationAction(context: Context, action: StateAction): NotificationCompat.Action {
            val pending = if (action == StateAction.OPEN_STATUS) {
                pendingIntent(context, action)
            } else {
                val perform = Intent(context, ShortcutActivity::class.java)
                    .setAction(context.packageName + ".NOTIFICATION_ACTION")
                    .putExtra(RunShortcuts.EXTRA_SHORTCUT, RunShortcuts.idOf(action))
                PendingIntent.getActivity(
                    context, REQUEST_NOTIFICATION + action.ordinal, perform,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            }
            return NotificationCompat.Action.Builder(0, context.getString(action.label), pending)
                .setAuthenticationRequired(true)
                .build()
        }

        private const val REQUEST_OPEN_STATUS = 1
        private const val REQUEST_OPEN_APP = 10

        /** Past the broadcasts' 2 + ordinal, so no two pending intents share a code. */
        private const val REQUEST_NOTIFICATION = 20
    }
}
