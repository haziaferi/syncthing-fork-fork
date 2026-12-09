package com.nutomic.syncthingandroid.permissions

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
     * After a denied request: Android shows no rationale only when it will not prompt again
     * ("Don't ask again", or a second denial since Android 11), so the settings are the way left.
     */
    @JvmStatic
    fun blocked(granted: Boolean, showRationale: Boolean): Boolean = !granted && !showRationale

    @JvmStatic
    fun step(activity: Activity, permission: String): Step =
        step(isGranted(activity, permission),
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission))

    @JvmStatic
    fun blockedAfterDenial(activity: Activity, permission: String): Boolean =
        blocked(isGranted(activity, permission),
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission))

    private fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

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
            .setMessage(use.blockedBody)
            .setNegativeButton(android.R.string.cancel) { _, _ -> onClose?.run() }
            .setPositiveButton(R.string.fork_perm_open_settings) { _, _ ->
                activity.startActivity(appSettingsIntent(activity))
                onClose?.run()
            }
            .setOnCancelListener { onClose?.run() }
            .show()
    }
}
