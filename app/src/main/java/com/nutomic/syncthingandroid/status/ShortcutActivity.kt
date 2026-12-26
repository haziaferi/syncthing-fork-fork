package com.nutomic.syncthingandroid.status

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import com.nutomic.syncthingandroid.activities.DeviceActivity
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.onboarding.OnboardingActivity
import com.nutomic.syncthingandroid.permissions.PermissionPrompt
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.util.ConfigXml
import com.nutomic.syncthingandroid.util.PermissionUtil

/**
 * Runs a launcher shortcut from [RunShortcuts] (SPEC:ui-design:R27), or the persistent
 * notification's state button (R24, so a locked phone unlocks first), then finishes; it shows
 * nothing itself. Not exported, so only this app's shortcuts and notification reach it.
 */
class ShortcutActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shortcut = shortcutFor(intent.getStringExtra(RunShortcuts.EXTRA_SHORTCUT))
        if (shortcut != null) {
            if (onboardingDone()) {
                shortcut()
            } else {
                startActivity(Intent(this, OnboardingActivity::class.java))
            }
        }
        finish()
    }

    /** What the shortcut [id] does, or null for an id no shortcut has. */
    private fun shortcutFor(id: String?): (() -> Unit)? = when (id) {
        RunShortcuts.ID_DEVICE_ID -> {
            {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_SHOW_DEVICE_ID, true)
                )
            }
        }
        RunShortcuts.ID_ADD_DEVICE -> {
            {
                // A task of its own: this activity's task ends when it finishes.
                startActivity(
                    DeviceActivity.createIntent(this)
                        .putExtra(DeviceActivity.EXTRA_SCAN_QR, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        else -> RunShortcuts.actionOf(id)?.let { action -> { perform(action) } }
    }

    /**
     * Stores the force choice. "Run anyway" and "Follow rules" also start the service, as
     * MainActivity does on every create (a started service ignores a repeated start), so
     * Syncthing runs if allowed; "Pause" starts nothing.
     */
    private fun perform(action: StateAction) {
        StateButtons.perform(action, this)
        val starts = action == StateAction.RUN_ANYWAY || action == StateAction.FOLLOW_RULES
        if (starts) {
            // The start request also starts Syncthing after a fault (SPEC:ui-design:R20).
            val service = Intent(this, SyncthingService::class.java)
                .setAction(SyncthingService.ACTION_START_IF_ALLOWED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(service)
            } else {
                startService(service)
            }
        }
    }

    /**
     * The check the launcher activity uses to skip onboarding (OnboardingActivity.onCreate,
     * shouldSkipToMain): storage permission, local network and notification permissions granted
     * or left out by the user, and a config that parses.
     */
    private fun onboardingDone(): Boolean =
        // A running service means onboarding is finished; the config check can rewrite config.xml.
        LiveRunState.current().serviceRunning ||
            PermissionUtil.haveStoragePermission(this) &&
            (haveLocalNetworkPermission() ||
                PermissionPrompt.declined(this, Manifest.permission.ACCESS_LOCAL_NETWORK)) &&
            (haveNotificationPermission() ||
                PermissionPrompt.declined(this, Manifest.permission.POST_NOTIFICATIONS)) &&
            haveParseableConfig()

    private fun haveLocalNetworkPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_LOCAL_NETWORK) ==
            PackageManager.PERMISSION_GRANTED

    private fun haveNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun haveParseableConfig(): Boolean {
        if (!Constants.getConfigFile(this).exists()) {
            return false
        }
        return try {
            ConfigXml(this).loadConfig()
            true
        } catch (_: ConfigXml.OpenConfigException) {
            Log.d(TAG, "The config does not parse; onboarding creates one")
            false
        }
    }

    private companion object {
        const val TAG = "ShortcutActivity"
    }
}
