package com.nutomic.syncthingandroid.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nutomic.syncthingandroid.R

/**
 * Asking for a runtime permission again after a denial (SPEC:ui-design:R44): explain first when
 * Android allows another ask, and offer the app's settings once Android blocks the prompt.
 */
object PermissionPrompt {

    /** What the permission is for; picks the dialogs' words. */
    enum class Use(
        @param:StringRes val explainTitle: Int,
        @param:StringRes val explainBody: Int,
        @param:StringRes val blockedTitle: Int,
        @param:StringRes val blockedBody: Int,
    ) {
        CAMERA_QR(
            R.string.fork_perm_camera_title, R.string.fork_perm_camera_qr_body,
            R.string.fork_perm_camera_off_title, R.string.fork_perm_camera_off_body,
        ),
        CAMERA_PHOTO(
            R.string.fork_perm_camera_title, R.string.fork_perm_camera_photo_body,
            R.string.fork_perm_camera_off_title, R.string.fork_perm_camera_off_body,
        ),
        LOCATION_WIFI(
            R.string.fork_perm_location_title, R.string.fork_perm_location_body,
            R.string.fork_perm_location_off_title, R.string.fork_perm_location_off_body,
        ),
        /** The Wi-Fi row when only approximate location is allowed. */
        PRECISE_LOCATION_WIFI(
            R.string.fork_perm_precise_title, R.string.fork_perm_precise_body,
            R.string.fork_perm_precise_off_title, R.string.fork_perm_precise_off_body,
        ),
        /** The Wi-Fi row when location is allowed only while the app is open. Bodies take [allTheTimeLabel]. */
        BACKGROUND_LOCATION_WIFI(
            R.string.fork_perm_background_title, R.string.fork_perm_background_body,
            R.string.fork_perm_background_off_title, R.string.fork_perm_background_off_body,
        ),
        /**
         * Onboarding's location page, where no networks are chosen yet; [LOCATION_WIFI] and
         * [PRECISE_LOCATION_WIFI] fit it as they are. The page gives the reason, so the first pair is not shown.
         */
        BACKGROUND_LOCATION_ONBOARDING(
            R.string.fork_perm_background_title, R.string.fork_perm_background_body,
            R.string.fork_perm_background_off_title, R.string.fork_perm_background_onboarding_off_body,
        ),
        /** Onboarding. Its page gives the reason, so the first pair is the notice of [continueWithout]. */
        NOTIFICATIONS(
            R.string.fork_perm_notifications_without_title, R.string.fork_perm_notifications_without_body,
            R.string.fork_perm_notifications_off_title, R.string.fork_perm_notifications_off_body,
        ),
        /** Onboarding, as [NOTIFICATIONS]. */
        LOCAL_NETWORK(
            R.string.fork_perm_local_network_without_title, R.string.fork_perm_local_network_without_body,
            R.string.fork_perm_local_network_off_title, R.string.fork_perm_local_network_off_body,
        ),
        STORAGE(
            R.string.fork_perm_storage_title, R.string.fork_perm_storage_body,
            R.string.fork_perm_storage_off_title, R.string.fork_perm_storage_off_body,
        ),
    }

    /** What to do when the user asks for something that needs the permission. */
    enum class Step { GO, ASK, EXPLAIN }

    /** Granted: go on. Denied once and Android allows another ask: explain first. Else ask. */
    @JvmStatic
    fun step(granted: Boolean, showRationale: Boolean): Step = when {
        granted -> Step.GO
        showRationale -> Step.EXPLAIN
        else -> Step.ASK
    }

    /**
     * After a denied request: Android shows no rationale once it will not prompt again
     * ("Don't ask again", or a second denial since Android 11). From Android 11 it shows none
     * either when the first prompt was closed without an answer, so there a denial counts as
     * blocked only after an earlier one ([deniedBefore]).
     */
    @JvmStatic
    fun blocked(granted: Boolean, showRationale: Boolean, deniedBefore: Boolean): Boolean =
        !granted && !showRationale && deniedBefore

    @JvmStatic
    fun step(activity: Activity, permission: String): Step {
        forgetDenialIfGranted(activity, permission)
        return step(isGranted(activity, permission),
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission))
    }

    /**
     * Forgets the recorded denial of a permission that is granted now, and the choice to go on
     * without it. Android can take the grant back (an unused app, "ask every time") and then
     * prompts as if for the first time.
     */
    @JvmStatic
    fun forgetDenialIfGranted(context: Context, permission: String) {
        if (isGranted(context, permission)) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(DENIED_KEY_PREFIX + permission)
                .remove(DECLINED_KEY_PREFIX + permission).apply()
        }
    }

    /**
     * Call once per denied request (a non-empty result): records the denial and says whether
     * Android has stopped prompting. Up to Android 10 that needs no earlier denial: the prompt
     * cannot be closed without an answer, and an older version may have been refused without
     * recording it. From Android 11 location all the time needs none either: it is asked on a
     * settings page, and Android shows a rationale for it until it is blocked.
     */
    @JvmStatic
    fun blockedAfterDenial(activity: Activity, permission: String): Boolean {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = DENIED_KEY_PREFIX + permission
        val deniedBefore = prefs.getBoolean(key, false) ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            permission == Manifest.permission.ACCESS_BACKGROUND_LOCATION
        prefs.edit().putBoolean(key, true).apply()
        return blocked(isGranted(activity, permission),
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission), deniedBefore)
    }

    private const val PREFS = "permission_prompt"
    private const val DENIED_KEY_PREFIX = "denied_"
    private const val DECLINED_KEY_PREFIX = "declined_"

    private fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Whether the user chose to go on without [permission] ([continueWithout]). */
    @JvmStatic
    fun declined(context: Context, permission: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(DECLINED_KEY_PREFIX + permission, false)

    /**
     * Says what won't work without [permission], with "Cancel" and "Continue"; Continue remembers
     * the choice and runs [onContinue]. Said once: after that choice, [onContinue] runs at once.
     */
    @JvmStatic
    fun continueWithout(activity: Activity, use: Use, permission: String, onContinue: Runnable) {
        if (declined(activity, permission)) {
            onContinue.run()
            return
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(use.explainTitle)
            .setMessage(use.explainBody)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.cont) { _, _ ->
                // It can have been allowed in Android's settings while this was open.
                if (!isGranted(activity, permission)) {
                    activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putBoolean(DECLINED_KEY_PREFIX + permission, true).apply()
                }
                onContinue.run()
            }
            .show()
    }

    /** What this phone calls the choice that allows location in the background. */
    @JvmStatic
    fun allTheTimeLabel(context: Context): String {
        val label = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.backgroundPermissionOptionLabel.toString()
        } else {
            ""
        }
        return label.ifBlank { context.getString(R.string.fork_perm_all_the_time) }
    }

    /** The app's page in Android settings, where its permissions are turned on. */
    @JvmStatic
    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** "Allow … access?" with "Not now" and "Continue"; Continue runs [onContinue]. */
    @JvmStatic
    fun explain(activity: Activity, use: Use, onContinue: Runnable, onNotNow: Runnable?) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(use.explainTitle)
            .setMessage(use.explainBody)
            .setNegativeButton(R.string.fork_perm_not_now) { _, _ -> onNotNow?.run() }
            .setPositiveButton(R.string.cont) { _, _ -> onContinue.run() }
            .setOnCancelListener { onNotNow?.run() }
            .show()
    }

    /** "… access is off" with "Cancel" and "Open settings"; either ends with [onClose]. */
    @JvmStatic
    fun blockedDialog(activity: Activity, use: Use, onClose: Runnable?) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(use.blockedTitle)
            // Only the texts about location all the time have a place for the label.
            .setMessage(activity.getString(use.blockedBody, allTheTimeLabel(activity)))
            .setNegativeButton(android.R.string.cancel) { _, _ -> onClose?.run() }
            .setPositiveButton(R.string.fork_perm_open_settings) { _, _ ->
                activity.startActivity(appSettingsIntent(activity))
                onClose?.run()
            }
            .setOnCancelListener { onClose?.run() }
            .show()
    }
}
