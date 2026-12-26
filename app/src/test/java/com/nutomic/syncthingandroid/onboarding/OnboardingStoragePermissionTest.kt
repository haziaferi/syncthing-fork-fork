package com.nutomic.syncthingandroid.onboarding

import android.Manifest
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.DialogInterface
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.core.os.BundleCompat
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeSemantics
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowEnvironment

/**
 * Syncthing cannot run without storage, so onboarding requires it. Up to Android 10, once Android
 * no longer asks, the Grant button leads to its settings instead of doing nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [29], qualifiers = "en")
class OnboardingStoragePermissionTest {

    private val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()

    @Before
    fun setUp() {
        ShadowDialog.reset()
        ShadowEnvironment.addExternalDir("sdcard")
        ConfigXmlTestSupport.installFixture(app, "basic.xml")
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    /** Onboarding on the storage page, with another page after it. */
    private fun open(): ActivityController<OnboardingActivity> {
        val state = Bundle()
        state.putSerializable("onboarding_ui_state", OnboardingUiState(
            pages = listOf(OnboardingPage.STORAGE_PERMISSION, OnboardingPage.BATTERY_OPTIMIZATION)))
        return Robolectric.buildActivity(OnboardingActivity::class.java).setup(state)
    }

    private fun openPage(): OnboardingActivity = open().get()

    private fun currentPage(controller: ActivityController<OnboardingActivity>): Int {
        val saved = Bundle()
        controller.saveInstanceState(saved)
        return BundleCompat.getSerializable(saved, "onboarding_ui_state", OnboardingUiState::class.java)!!.currentPage
    }

    private fun button(activity: OnboardingActivity, label: Int) =
        ComposeSemantics.withText(activity, activity.getString(label)).config

    private fun pressGrant(activity: OnboardingActivity) {
        val grant = button(activity, R.string.grant_permission)
        assertThat(grant.contains(SemanticsProperties.Disabled)).isFalse()
        grant[SemanticsActions.OnClick].action!!.invoke()
    }

    /** Presses Grant and returns the request's code; once per activity, which allows one request at a time. */
    private fun ask(activity: OnboardingActivity): Int {
        pressGrant(activity)
        val asked = shadowOf(activity).lastRequestedPermission
        assertThat(asked.requestedPermissions).asList().containsExactly(permission)
        return asked.requestCode
    }

    /** Presses Grant and refuses; [askedAgain] is false after "Don't ask again". */
    private fun refuse(activity: OnboardingActivity, askedAgain: Boolean) {
        val code = ask(activity)
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(permission, askedAgain)
        activity.onRequestPermissionsResult(
            code, arrayOf(permission), intArrayOf(PackageManager.PERMISSION_DENIED))
    }

    private fun dialog(): AlertDialog? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing } as AlertDialog?

    private fun title(): String? =
        dialog()?.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString()

    private fun answer(button: Int) {
        dialog()!!.getButton(button).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun assertContinueIsDisabled(activity: OnboardingActivity) =
        assertThat(button(activity, R.string.cont).contains(SemanticsProperties.Disabled)).isTrue()

    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [24, 29])
    fun refusedForGood_offersAndroidsSettings() {
        refuse(openPage(), askedAgain = true)
        assertThat(dialog()).isNull()

        val activity = openPage()
        refuse(activity, askedAgain = false)
        assertThat(title()).isEqualTo("Storage access is off")

        answer(DialogInterface.BUTTON_POSITIVE)
        val opened = shadowOf(activity).nextStartedActivity
        assertThat(opened.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(opened.data.toString()).isEqualTo("package:" + app.packageName)
        assertThat(activity.isFinishing).isFalse()
    }

    /**
     * Refused for good in an older version, which recorded nothing. Android then refuses by itself,
     * without a prompt: every press must lead somewhere, the first one too.
     */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [24, 29])
    fun alreadyRefusedForGood_everyPressOffersTheSettings() {
        refuse(openPage(), askedAgain = false)
        assertThat(title()).isEqualTo("Storage access is off")
        answer(DialogInterface.BUTTON_NEGATIVE)
        assertThat(dialog()).isNull()

        refuse(openPage(), askedAgain = false)
        assertThat(title()).isEqualTo("Storage access is off")
    }

    // SPEC:ui-design:R44
    @Test
    fun refusedWhileAndroidStillAsks_showsNoDialog() {
        refuse(openPage(), askedAgain = true)
        refuse(openPage(), askedAgain = true)
        assertThat(dialog()).isNull()
    }

    /** Unlike notifications and local network access, storage cannot be left out. */
    // SPEC:ui-design:R44
    @Test
    fun refusedForGood_storageStaysRequired() {
        val activity = openPage()
        assertContinueIsDisabled(activity)

        refuse(activity, askedAgain = false)
        answer(DialogInterface.BUTTON_NEGATIVE)
        assertContinueIsDisabled(activity)
        assertThat(activity.isFinishing).isFalse()
    }

    // SPEC:ui-design:R44
    @Test
    fun allowedInAndroidsSettings_movesOn() {
        val onboarding = open()
        refuse(onboarding.get(), askedAgain = false)
        answer(DialogInterface.BUTTON_POSITIVE)
        assertThat(currentPage(onboarding)).isEqualTo(0)

        onboarding.pause()
        shadowOf(app).grantPermissions(permission)
        onboarding.resume()
        assertThat(currentPage(onboarding)).isEqualTo(1)
        assertThat(onboarding.get().isFinishing).isFalse()
    }

    /** Android answers a request it dropped, such as one made during another, with an empty result. */
    // SPEC:ui-design:R44
    @Test
    fun interruptedPrompt_isNoRefusal() {
        val interrupted = openPage()
        interrupted.onRequestPermissionsResult(ask(interrupted), emptyArray(), intArrayOf())
        assertThat(dialog()).isNull()
    }

    /** From Android 11 the page opens Android's all-files access page, which nothing can block. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [30])
    fun android11_grantOpensAllFilesAccess() {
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

        val activity = openPage()
        repeat(2) {
            pressGrant(activity)
            assertThat(shadowOf(activity).nextStartedActivity?.action)
                .isEqualTo(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
        }
        assertThat(shadowOf(activity).lastRequestedPermission).isNull()
        assertThat(dialog()).isNull()
        assertContinueIsDisabled(activity)
    }
}
