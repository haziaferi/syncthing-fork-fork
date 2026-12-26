package com.nutomic.syncthingandroid.onboarding

import android.Manifest
import android.app.Activity
import android.content.DialogInterface
import android.content.pm.PackageManager
import android.os.Build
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
import org.robolectric.util.ReflectionHelpers

/**
 * Location is optional, for running on selected Wi-Fi networks. Android asks for it in one step up
 * to Android 10 and in two from Android 11: precise location, then all the time. Once Android no
 * longer asks for a step, the Grant button leads to its settings instead of doing nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37], qualifiers = "en")
class OnboardingLocationPermissionTest {

    private val fine = Manifest.permission.ACCESS_FINE_LOCATION
    private val coarse = Manifest.permission.ACCESS_COARSE_LOCATION
    private val background = Manifest.permission.ACCESS_BACKGROUND_LOCATION
    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()

    /** What the page asks for first on this Android. */
    private val firstRequest = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> listOf(fine, coarse)
        Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> listOf(fine, background)
        else -> listOf(coarse)
    }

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

    /** Onboarding on the location page, with another page after it. */
    private fun open(): ActivityController<OnboardingActivity> {
        val state = Bundle()
        state.putSerializable("onboarding_ui_state", OnboardingUiState(
            pages = listOf(OnboardingPage.LOCATION_PERMISSION, OnboardingPage.BATTERY_OPTIMIZATION)))
        return Robolectric.buildActivity(OnboardingActivity::class.java).setup(state)
    }

    private fun openPage(): OnboardingActivity = open().get()

    private fun currentPage(controller: ActivityController<OnboardingActivity>): Int {
        val saved = Bundle()
        controller.saveInstanceState(saved)
        return BundleCompat.getSerializable(saved, "onboarding_ui_state", OnboardingUiState::class.java)!!.currentPage
    }

    private fun press(activity: OnboardingActivity, label: Int) {
        val button = ComposeSemantics.withText(activity, activity.getString(label)).config
        assertThat(button.contains(SemanticsProperties.Disabled)).isFalse()
        button[SemanticsActions.OnClick].action!!.invoke()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun allow(vararg permissions: String) = shadowOf(app).grantPermissions(*permissions)

    /** Whether Android would still ask for [permission] after a refusal. */
    private fun androidStillAsks(permission: String, asks: Boolean) =
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(permission, asks)

    /** Presses Grant and answers the [expected] request; once per activity, which allows one request at a time. */
    private fun answerRequest(activity: OnboardingActivity, expected: List<String>, allowed: Set<String>) {
        press(activity, R.string.grant_permission)
        val asked = shadowOf(activity).lastRequestedPermission
        assertThat(asked.requestedPermissions).asList().containsExactlyElementsIn(expected)
        allow(*allowed.toTypedArray())
        activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions,
            asked.requestedPermissions.map {
                if (it in allowed) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
            }.toIntArray())
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Refuses the first request; [askedAgain] is false once Android no longer asks. */
    private fun refuse(activity: OnboardingActivity, askedAgain: Boolean) {
        firstRequest.forEach { androidStillAsks(it, askedAgain) }
        answerRequest(activity, firstRequest, allowed = emptySet())
    }

    /** From Android 11: location is allowed while the app is open, and "all the time" is refused. */
    private fun refuseAllTheTime(activity: OnboardingActivity, askedAgain: Boolean) {
        allow(fine, coarse)
        androidStillAsks(background, askedAgain)
        answerRequest(activity, listOf(background), allowed = emptySet())
    }

    private fun interrupt(activity: OnboardingActivity) {
        press(activity, R.string.grant_permission)
        activity.onRequestPermissionsResult(
            shadowOf(activity).lastRequestedPermission.requestCode, emptyArray(), intArrayOf())
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun dialog(): AlertDialog? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing } as AlertDialog?

    private fun title(): String? =
        dialog()?.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString()

    private fun message(): String? = dialog()?.findViewById<TextView>(android.R.id.message)?.text?.toString()

    private fun answer(button: Int) {
        dialog()!!.getButton(button).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun assertOpenSettingsWorks(activity: OnboardingActivity) {
        answer(DialogInterface.BUTTON_POSITIVE)
        val opened = shadowOf(activity).nextStartedActivity
        assertThat(opened.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(opened.data.toString()).isEqualTo("package:" + app.packageName)
        assertThat(activity.isFinishing).isFalse()
    }

    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [28, 29, 30, 37])
    fun refusedForGood_offersAndroidsSettings() {
        refuse(openPage(), askedAgain = true)
        assertThat(dialog()).isNull()

        val activity = openPage()
        refuse(activity, askedAgain = false)
        assertThat(title()).isEqualTo("Location access is off")
        assertThat(message()).isEqualTo("Turn on location access for Syncthing-Fork in Android settings.")
        assertOpenSettingsWorks(activity)
    }

    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [28, 29, 37])
    fun refusedWhileAndroidStillAsks_showsNoDialog() {
        refuse(openPage(), askedAgain = true)
        refuse(openPage(), askedAgain = true)
        assertThat(dialog()).isNull()
    }

    /** From Android 12 the prompt can allow approximate location, which does not show the network's name. */
    // SPEC:ui-design:R44
    @Test
    fun approximateOnly_refusedForGood_saysPreciseLocationIsOff() {
        // Choosing approximate leaves no rationale for precise location, so it looks like a closed prompt.
        androidStillAsks(fine, false)
        answerRequest(openPage(), firstRequest, allowed = setOf(coarse))
        assertThat(dialog()).isNull()

        val activity = openPage()
        answerRequest(activity, firstRequest, allowed = setOf(coarse))
        assertThat(title()).isEqualTo("Precise location is off")
        assertOpenSettingsWorks(activity)
    }

    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [30, 37])
    fun allTheTime_refusedForGood_offersAndroidsSettings() {
        refuseAllTheTime(openPage(), askedAgain = true)
        assertThat(dialog()).isNull()

        val activity = openPage()
        refuseAllTheTime(activity, askedAgain = false)
        assertAllTheTimeIsOff()
        assertOpenSettingsWorks(activity)
    }

    /** Nobody has chosen networks yet in onboarding, so the words must not say that Syncthing pauses anyway. */
    private fun assertAllTheTimeIsOff() {
        assertThat(title()).isEqualTo("Location is allowed only while the app is open")
        assertThat(message()).isEqualTo(
            "Android hides the Wi-Fi network's name once you leave the app. If you run Syncthing only on selected " +
                "Wi-Fi networks, it then pauses. In Android settings, set location for Syncthing-Fork to " +
                "\"Allow all the time\".")
    }

    /** Refused for good in the Wi-Fi networks row or in an older version: Android opens nothing. */
    // SPEC:ui-design:R44
    @Test
    fun allTheTime_androidNoLongerAsks_offersAndroidsSettingsAtOnce() {
        refuseAllTheTime(openPage(), askedAgain = false)
        assertAllTheTimeIsOff()
    }

    /** Android 10 asks for both at once, and "only while using the app" was always enough to go on. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [29])
    fun android10_onlyWhileUsingTheApp_goesOn_untilAndroidNoLongerAsks() {
        androidStillAsks(background, true)
        val first = open()
        answerRequest(first.get(), firstRequest, allowed = setOf(fine))
        assertThat(dialog()).isNull()
        assertThat(currentPage(first)).isEqualTo(1)

        // Back on the page: the button must not report a success and go on when nothing changed.
        androidStillAsks(background, false)
        val again = open()
        answerRequest(again.get(), firstRequest, allowed = setOf(fine))
        assertAllTheTimeIsOff()
        assertThat(currentPage(again)).isEqualTo(0)
    }

    /**
     * Location refused for good, then allowed only while the app is open on the page the dialog
     * opens. Android 10 still refuses "all the time" by itself, and nothing was recorded for it.
     */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [29])
    fun android10_allowedOnlyWhileUsingTheAppInTheSettings_saysAllTheTimeIsOff() {
        refuse(openPage(), askedAgain = false)
        answer(DialogInterface.BUTTON_POSITIVE)
        allow(fine, coarse)

        val onboarding = open()
        answerRequest(onboarding.get(), firstRequest, allowed = setOf(fine))
        assertAllTheTimeIsOff()
        assertThat(currentPage(onboarding)).isEqualTo(0)
    }

    /** Refused for good in an older version, which recorded nothing: the first press must lead somewhere. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [24, 28, 29])
    fun upToAndroid10_alreadyRefusedForGood_theFirstPressOffersTheSettings() {
        refuse(openPage(), askedAgain = false)
        assertThat(title()).isEqualTo("Location access is off")
    }

    /** Android answers a request it dropped, such as one made during another, with an empty result. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [28, 29, 37])
    fun interruptedPrompt_isNoRefusal() {
        interrupt(openPage())
        assertThat(dialog()).isNull()
    }

    /** From Android 11 a prompt closed without an answer also gives no reason, so the first one never counts. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [30, 37])
    fun interruptedPrompt_theNextRefusalCountsAsTheFirst() {
        interrupt(openPage())
        refuse(openPage(), askedAgain = false)
        assertThat(dialog()).isNull()
    }

    // SPEC:ui-design:R44
    @Test
    fun allTheTime_interrupted_isNoRefusal() {
        allow(fine, coarse)
        interrupt(openPage())
        assertThat(dialog()).isNull()
    }

    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [28, 29, 37])
    fun allowedInAndroidsSettings_movesOn() {
        refuse(openPage(), askedAgain = true)
        val onboarding = open()
        refuse(onboarding.get(), askedAgain = false)
        answer(DialogInterface.BUTTON_POSITIVE)
        assertThat(currentPage(onboarding)).isEqualTo(0)

        onboarding.pause()
        allow(fine, coarse, background)
        onboarding.resume()
        assertThat(currentPage(onboarding)).isEqualTo(1)
    }

    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [28, 29, 37])
    fun refusedForGood_continueStillWorks() {
        refuse(openPage(), askedAgain = true)
        val onboarding = open()
        refuse(onboarding.get(), askedAgain = false)
        answer(DialogInterface.BUTTON_NEGATIVE)
        press(onboarding.get(), R.string.cont)
        assertThat(dialog()).isNull()
        assertThat(currentPage(onboarding)).isEqualTo(1)
    }

    /** Android can take a grant back (an unused app) and then prompts as if for the first time. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [30, 37])
    fun refusedThenGranted_theNextRefusalCountsAsTheFirst() {
        refuse(openPage(), askedAgain = true)
        allow(fine, coarse, background)
        openPage()
        shadowOf(app).denyPermissions(fine, coarse, background)

        refuse(openPage(), askedAgain = false)
        assertThat(dialog()).isNull()
    }

    @Test
    @Config(sdk = [28, 29])
    fun allowed_movesOn() {
        val onboarding = open()
        answerRequest(onboarding.get(), firstRequest, allowed = firstRequest.toSet())
        assertThat(currentPage(onboarding)).isEqualTo(1)
    }

    /** From Android 11 the second request follows the first by itself. */
    @Test
    @Config(sdk = [30, 37])
    fun allowed_asksForAllTheTimeNext() {
        val onboarding = open()
        val activity = onboarding.get()
        press(activity, R.string.grant_permission)
        val first = shadowOf(activity).lastRequestedPermission
        allow(fine, coarse)
        // Android ends a request before it delivers the answer.
        ReflectionHelpers.setField(Activity::class.java, activity, "mHasCurrentPermissionsRequest", false)
        activity.onRequestPermissionsResult(first.requestCode, first.requestedPermissions,
            IntArray(first.requestedPermissions.size) { PackageManager.PERMISSION_GRANTED })
        shadowOf(Looper.getMainLooper()).idle()

        val second = shadowOf(activity).lastRequestedPermission
        assertThat(second.requestedPermissions).asList().containsExactly(background)
        assertThat(currentPage(onboarding)).isEqualTo(0)
    }

    @Test
    fun allowedAllTheTime_movesOn() {
        allow(fine, coarse)
        val onboarding = open()
        answerRequest(onboarding.get(), listOf(background), allowed = setOf(background))
        assertThat(currentPage(onboarding)).isEqualTo(1)
    }
}
