package com.nutomic.syncthingandroid.settings.backup

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.DialogInterface
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.activities.SyncthingActivity
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupScheduler
import com.nutomic.syncthingandroid.onboarding.OnboardingActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.settings.SettingsActivity
import com.nutomic.syncthingandroid.status.ForkStatusFragment
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowEnvironment
import kotlin.concurrent.thread

/**
 * "Allow storage access" beside a failed backup. Up to Android 10, once Android no longer asks,
 * the button leads to its settings instead of doing nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [29], qualifiers = "en")
class StorageFixTest {

    private val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
    private val button = "Allow storage access"
    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()

    /** The last automatic backup failed because storage is off. */
    @Before
    fun setUp() {
        ShadowDialog.reset()
        ShadowEnvironment.addExternalDir("sdcard")
        // Robolectric would connect a service that is not there.
        shadowOf(app).declareComponentUnbindable(ComponentName(app, SyncthingService::class.java))
        AutoBackupPrefs.recordFailure(PreferenceManager.getDefaultSharedPreferences(app),
            System.currentTimeMillis(), AutoBackupPrefs.FailureReason.NO_STORAGE_ACCESS)
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    /** "Backup and restore", once its rows, which a background thread reads, are there. */
    private fun openBackupScreen(): SettingsActivity {
        val intent = Intent(app, SettingsActivity::class.java)
            .putExtra(SettingsActivity.EXTRA_START_DESTINATION, "ImportExport")
        val activity = Robolectric.buildActivity(SettingsActivity::class.java, intent).setup().get()
        repeat(100) {
            ComposeTree.settle()
            if (button in ComposeTree.words(activity.window)) return activity
            Thread.sleep(20)
        }
        error("no \"$button\" among ${ComposeTree.words(activity.window)}")
    }

    /** Presses the button and returns the request's code; once per activity, which allows one request at a time. */
    private fun ask(activity: Activity): Int {
        ComposeTree.click(activity.window, button)
        val asked = shadowOf(activity).lastRequestedPermission
        assertThat(asked.requestedPermissions).asList().containsExactly(permission)
        return asked.requestCode
    }

    /** Presses the button and refuses; [askedAgain] is false after "Don't ask again". */
    private fun refuse(activity: Activity, askedAgain: Boolean) = refuse(activity, ask(activity), askedAgain)

    private fun refuse(activity: Activity, requestCode: Int, askedAgain: Boolean) {
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(permission, askedAgain)
        activity.onRequestPermissionsResult(
            requestCode, arrayOf(permission), intArrayOf(PackageManager.PERMISSION_DENIED))
    }

    private fun dialog(): AlertDialog? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing } as AlertDialog?

    private fun title(): String? =
        dialog()?.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString()

    private fun answer(button: Int) {
        dialog()!!.getButton(button).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [24, 29])
    fun refusedForGood_offersAndroidsSettings() {
        val activity = openBackupScreen()
        refuse(activity, askedAgain = false)
        assertThat(title()).isEqualTo("Storage access is off")

        answer(DialogInterface.BUTTON_POSITIVE)
        val opened = shadowOf(activity).nextStartedActivity
        assertThat(opened.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(opened.data.toString()).isEqualTo("package:" + app.packageName)
        assertThat(activity.isFinishing).isFalse()
    }

    /** Storage turned off in Android's settings: every press must lead somewhere. */
    // SPEC:ui-design:R44
    @Test
    fun refusedForGood_everyPressOffersTheSettings() {
        refuse(openBackupScreen(), askedAgain = false)
        answer(DialogInterface.BUTTON_NEGATIVE)
        assertThat(dialog()).isNull()

        refuse(openBackupScreen(), askedAgain = false)
        assertThat(title()).isEqualTo("Storage access is off")
    }

    // SPEC:ui-design:R44
    @Test
    fun refusedWhileAndroidStillAsks_showsNoDialog() {
        refuse(openBackupScreen(), askedAgain = true)
        refuse(openBackupScreen(), askedAgain = true)
        assertThat(dialog()).isNull()
    }

    /** Android answers a request it dropped, such as one made during another, with an empty result. */
    // SPEC:ui-design:R44
    @Test
    fun interruptedPrompt_isNoRefusal() {
        val activity = openBackupScreen()
        activity.onRequestPermissionsResult(ask(activity), emptyArray(), intArrayOf())
        assertThat(dialog()).isNull()
    }

    // SPEC:ui-design:R44
    @Test
    fun allowed_showsNoDialog() {
        val activity = openBackupScreen()
        val code = ask(activity)
        shadowOf(app).grantPermissions(permission)
        activity.onRequestPermissionsResult(
            code, arrayOf(permission), intArrayOf(PackageManager.PERMISSION_GRANTED))
        assertThat(dialog()).isNull()
    }

    /** Turning the phone while Android's prompt is open makes a new activity, which gets the answer. */
    // SPEC:ui-design:R44
    @Test
    fun phoneTurnedDuringThePrompt_stillOffersTheSettings() {
        val code = ask(openBackupScreen())
        refuse(openBackupScreen(), code, askedAgain = false)
        assertThat(title()).isEqualTo("Storage access is off")
    }

    /** Stands in for the main screen, which shows Status in the same way. */
    class StatusHost : SyncthingActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_SyncthingFork)
            super.onCreate(savedInstanceState)
            supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, ForkStatusFragment()).commitNow()
        }
    }

    // SPEC:ui-design:R44
    @Test
    fun buttonOnStatus_refusedForGood_offersAndroidsSettings() {
        val activity = Robolectric.buildActivity(StatusHost::class.java).setup().get()
        ComposeTree.settle()
        refuse(activity, askedAgain = false)
        assertThat(title()).isEqualTo("Storage access is off")
    }

    /** Turns automatic backup on, with the failure still the last thing that happened, and no job waiting. */
    private fun turnOnBackup(): SharedPreferences {
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "pw").commit()
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isTrue()
        app.getSystemService(JobScheduler::class.java).cancelAll()
        return prefs
    }

    /** The delays of the waiting backups: at most one, and 0 for one that runs at once. */
    private fun backupDelays(): List<Long> = app.getSystemService(JobScheduler::class.java).allPendingJobs
        .filter { it.id == AutoBackupScheduler.JOB_ID }.map { it.minLatencyMillis }

    /** The main screen opens on Folders, so this must not depend on the Status tab. */
    // SPEC:auto-config-backup:R13
    @Test
    fun appOpenedAgain_storageAllowed_backsUpAtOnce() {
        turnOnBackup()
        val without = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertThat(shadowOf(without).nextStartedActivity.component)
            .isEqualTo(ComponentName(app, OnboardingActivity::class.java))
        assertThat(backupDelays()).isEmpty()

        // Allowed in onboarding, which then opens the main screen anew.
        shadowOf(app).grantPermissions(permission)
        Robolectric.buildActivity(MainActivity::class.java).setup()
        assertThat(backupDelays()).containsExactly(0L)
    }

    // SPEC:auto-config-backup:R13
    @Test
    fun backupScreen_storageAllowed_backsUpAtOnce() {
        turnOnBackup()
        shadowOf(app).grantPermissions(permission)
        openBackupScreen()
        assertThat(backupDelays()).containsExactly(0L)
    }

    /** The backup job records its result on its own thread. */
    private fun recordSuccess(prefs: SharedPreferences) {
        thread { AutoBackupPrefs.recordSuccess(prefs, System.currentTimeMillis(), "hash") }.join()
    }

    /** Syncthing is stopped here, so nothing polls. */
    // SPEC:ui-design:R34
    @Test
    fun statusOpen_backupSucceeds_cardGoesAway() {
        val prefs = turnOnBackup()
        val activity = Robolectric.buildActivity(StatusHost::class.java).setup().get()
        ComposeTree.settle()
        assertThat(ComposeTree.words(activity.window)).contains(button)

        recordSuccess(prefs)
        ComposeTree.settle()
        assertThat(ComposeTree.words(activity.window)).doesNotContain(button)
    }

    // SPEC:ui-design:R34
    @Test
    fun statusInTheBackground_backupSucceeds_cardIsGoneOnReturn() {
        val prefs = turnOnBackup()
        val status = Robolectric.buildActivity(StatusHost::class.java).setup()
        ComposeTree.settle()
        assertThat(ComposeTree.words(status.get().window)).contains(button)

        status.pause()
        recordSuccess(prefs)
        ComposeTree.settle()
        status.resume()
        ComposeTree.settle()
        assertThat(ComposeTree.words(status.get().window)).doesNotContain(button)
    }

    /** From Android 11 the button opens Android's all-files access page, which nothing can block. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [30])
    fun android11_opensAllFilesAccess() {
        // Robolectric allows every app op by default, which would count as all-files access.
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode("android:manage_external_storage",
            app.applicationInfo.uid, app.packageName, AppOpsManager.MODE_DEFAULT)
        val settings = ComponentName("com.android.settings", "AllFilesAccess")
        shadowOf(app.packageManager).addActivityIfNotPresent(settings)
        shadowOf(app.packageManager).addIntentFilterForActivity(settings,
            IntentFilter(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("package")
            })

        val activity = openBackupScreen()
        repeat(2) {
            ComposeTree.click(activity.window, button)
            assertThat(shadowOf(activity).nextStartedActivity?.action)
                .isEqualTo(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
        }
        assertThat(shadowOf(activity).lastRequestedPermission).isNull()
        assertThat(dialog()).isNull()
    }
}
