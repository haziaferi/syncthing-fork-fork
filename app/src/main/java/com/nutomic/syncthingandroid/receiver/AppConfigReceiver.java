package com.nutomic.syncthingandroid.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.preference.PreferenceManager;

import com.nutomic.syncthingandroid.SyncthingApp;
import com.nutomic.syncthingandroid.service.NotificationHandler;
import com.nutomic.syncthingandroid.service.Constants;
import com.nutomic.syncthingandroid.service.SyncthingService;

import javax.inject.Inject;

import static com.nutomic.syncthingandroid.service.RunConditionMonitor.ACTION_UPDATE_SHOULDRUN_DECISION;

/**
 * Broadcast-receiver to control and configure Syncthing remotely.
 */
public class AppConfigReceiver extends BroadcastReceiver {

    private static final String TAG = "AppConfigReceiver";

    /**
     * Let Syncthing-Service follow run conditions
     */
    private static final String ACTION_FOLLOW = ".action.FOLLOW";

    /**
     * Start the Syncthing-Service
     */
    private static final String ACTION_START = ".action.START";

    /**
     * Stop the Syncthing-Service
     * If startServiceOnBoot is enabled the service must not be stopped. Instead a
     * notification is presented to the user.
     */
    private static final String ACTION_STOP  = ".action.STOP";

    @Inject NotificationHandler mNotificationHandler;

    @Override
    public void onReceive(Context context, Intent intent) {
        // The receiver is exported, so any app can send it an intent with no action or a foreign one.
        String intentAction = actionSuffix(intent.getAction(), context.getPackageName());
        if (intentAction == null) {
            Log.w(TAG, "Ignored intent with action \"" + intent.getAction() + "\"");
            return;
        }
        ((SyncthingApp) context.getApplicationContext()).component().inject(this);
        if (!getPrefBroadcastServiceControl(context)) {
            switch (intentAction) {
                case ACTION_FOLLOW:
                case ACTION_START:
                case ACTION_STOP:
                    Log.w(TAG, "Ignored intent action \"" + intentAction +
                                "\". Enable Settings > Behaviour > Service Control by Broadcast if you like to control syncthing remotely.");
                    break;
            }
            return;
        }

        switch (intentAction) {
            case ACTION_FOLLOW:
                Log.d(TAG, "followRunConditions by intent");
                setPrefBtnStateForceStartStopAndNotify(context, Constants.BTNSTATE_NO_FORCE_START_STOP);
                startServiceFromBroadcast(context);
                break;
            case ACTION_START:
                Log.d(TAG, "forceStart by intent");
                setPrefBtnStateForceStartStopAndNotify(context, Constants.BTNSTATE_FORCE_START);
                startServiceFromBroadcast(context);
                break;
            case ACTION_STOP:
                Log.d(TAG, "forceStop by intent");
                setPrefBtnStateForceStartStopAndNotify(context, Constants.BTNSTATE_FORCE_STOP);
                break;
            default:
                Log.w(TAG, "invalid intent action: " + intentAction);
        }
    }

    /**
     * Starts the service with the shortcuts' start request, as a plain start leaves a Syncthing that
     * ended by itself stopped, or logs why Android refused. From Android 12 an app in the background may
     * start a foreground service only with an exemption, such as ignoring battery optimisation; without
     * one the start throws, and the receiver would crash the app. The force choice is already saved,
     * so the service applies it the next time it starts.
     */
    static boolean startServiceFromBroadcast(Context context) {
        try {
            ContextCompat.startForegroundService(context, new Intent(context, SyncthingService.class)
                    .setAction(SyncthingService.ACTION_START_IF_ALLOWED));
            return true;
        } catch (IllegalStateException e) {
            Log.w(TAG, "Android did not let the broadcast start the service", e);
            return false;
        }
    }

    /** The part of {@code action} after this app's package name, or null when it does not start with it. */
    static String actionSuffix(String action, String packageName) {
        if (action == null || !action.startsWith(packageName)) {
            return null;
        }
        return action.substring(packageName.length());
    }

    private static boolean getPrefBroadcastServiceControl(Context context) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        return sp.getBoolean(Constants.PREF_BROADCAST_SERVICE_CONTROL, false);
    }

    private static boolean getPrefStartServiceOnBoot(Context context) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        return sp.getBoolean(Constants.PREF_START_SERVICE_ON_BOOT, false);
    }

    private static void setPrefBtnStateForceStartStopAndNotify (final Context context, 
                                                                        final Integer newState) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, newState);
        editor.apply();

        // Notify {@link RunConditionMonitor} that the button's state changed.
        LocalBroadcastManager localBroadcastManager = LocalBroadcastManager.getInstance(context);
        Intent intent = new Intent(ACTION_UPDATE_SHOULDRUN_DECISION);
        localBroadcastManager.sendBroadcast(intent);
    }
}
