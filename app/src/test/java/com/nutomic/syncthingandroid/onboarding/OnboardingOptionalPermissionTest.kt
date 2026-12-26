package com.nutomic.syncthingandroid.onboarding

import android.Manifest
import android.content.ComponentName
import android.content.DialogInterface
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
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowEnvironment

/**
 * Onboarding never locks the user out over notifications or local network access: both can be
 * left out, what then stops working is said once, and once Android no longer asks, the Grant
 * button leads to its settings.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37], qualifiers = "en")
class OnboardingOptionalPermissionTest(private val case: Case) {

    enum class Case(val permission: String, val page: OnboardingPage, val without: String, val off: String) {
        NOTIFICATIONS(
            Manifest.permission.POST_NOTIFICATIONS, OnboardingPage.NOTIFICATION_PERMISSION,
            "Continue without notifications?", "Notifications are off",
        ),
        LOCAL_NETWORK(
            Manifest.permission.ACCESS_LOCAL_NETWORK, OnboardingPage.LOCAL_NETWORK_PERMISSION,
            "Continue without local network access?", "Local network access is off",
        ),
    }

    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()

    /** Everything onboarding needs is there, except the permission under test. */
    @Before
    fun setUp() {
        ShadowDialog.reset()
        ShadowEnvironment.addExternalDir("sdcard")
        ConfigXmlTestSupport.installFixture(app, "basic.xml")
        val others = Case.values().map { it.permission } - case.permission
        shadowOf(app).grantPermissions(Manifest.permission.MANAGE_EXTERNAL_STORAGE, *others.toTypedArray())
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    /** The app opened from its launcher icon. */
    private fun launch(): OnboardingActivity =
        Robolectric.buildActivity(OnboardingActivity::class.java).setup().get()

    /** Onboarding on the permission's page, followed by [next]. */
    private fun open(vararg next: OnboardingPage): ActivityController<OnboardingActivity> {
        val state = Bundle()
        state.putSerializable("onboarding_ui_state", OnboardingUiState(pages = listOf(case.page, *next)))
        return Robolectric.buildActivity(OnboardingActivity::class.java).setup(state)
    }

    private fun openPage(): OnboardingActivity = open().get()

    private fun savedState(controller: ActivityController<OnboardingActivity>): OnboardingUiState {
        val saved = Bundle()
        controller.saveInstanceState(saved)
        return BundleCompat.getSerializable(saved, "onboarding_ui_state", OnboardingUiState::class.java)!!
    }

    private fun press(activity: OnboardingActivity, label: Int) {
        val button = ComposeSemantics.withText(activity, activity.getString(label))
        assertThat(button.config.contains(SemanticsProperties.Disabled)).isFalse()
        button.config[SemanticsActions.OnClick].action!!.invoke()
    }

    /** Presses Grant and returns the request's code; once per activity, which allows one request at a time. */
    private fun ask(activity: OnboardingActivity): Int {
        press(activity, R.string.grant_permission)
        val asked = shadowOf(activity).lastRequestedPermission
        assertThat(asked.requestedPermissions).asList().containsExactly(case.permission)
        return asked.requestCode
    }

    /** Presses Grant and refuses Android's prompt. */
    private fun refuse(activity: OnboardingActivity) = activity.onRequestPermissionsResult(
        ask(activity), arrayOf(case.permission), intArrayOf(PackageManager.PERMISSION_DENIED))

    private fun dialog(): AlertDialog? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing } as AlertDialog?

    private fun title(): String? =
        dialog()?.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString()

    private fun answer(button: Int) {
        dialog()!!.getButton(button).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun assertInTheApp(activity: OnboardingActivity) {
        assertThat(shadowOf(activity).nextStartedActivity?.component)
            .isEqualTo(ComponentName(app, MainActivity::class.java))
        assertThat(shadowOf(activity).nextStartedActivity).isNull()
        assertThat(activity.isFinishing).isTrue()
    }

    /** Continues without the permission. Ends with the app opened, so the next start is a new one. */
    private fun continueWithoutIt() {
        val activity = openPage()
        press(activity, R.string.cont)
        answer(DialogInterface.BUTTON_POSITIVE)
        assertInTheApp(activity)
    }

    // SPEC:ui-design:R44
    @Test
    fun continueWithoutIt_saysWhatIsLost_thenOpensTheApp() {
        val activity = openPage()

        press(activity, R.string.cont)
        assertThat(title()).isEqualTo(case.without)
        assertThat(activity.isFinishing).isFalse()

        answer(DialogInterface.BUTTON_POSITIVE)
        assertInTheApp(activity)
    }

    // SPEC:ui-design:R44
    @Test
    fun continuedWithoutItBefore_theLauncherIconOpensTheApp() {
        continueWithoutIt()

        assertInTheApp(launch())
    }

    // SPEC:ui-design:R44
    @Test
    fun continuedWithoutItBefore_isNotToldAgain() {
        continueWithoutIt()

        val again = openPage()
        press(again, R.string.cont)
        assertThat(dialog()).isNull()
        assertInTheApp(again)
    }

    /** Someone who updates to a version or an Android that needs the permission still sees its page. */
    // SPEC:ui-design:R44
    @Test
    fun neverDecided_theLauncherIconShowsOnboarding() {
        val activity = launch()
        assertThat(shadowOf(activity).nextStartedActivity).isNull()
        assertThat(activity.isFinishing).isFalse()
    }

    // SPEC:ui-design:R44
    @Test
    fun cancelledNotice_staysOnThePage_andIsNotADecision() {
        val activity = openPage()
        press(activity, R.string.cont)
        answer(DialogInterface.BUTTON_NEGATIVE)
        assertThat(activity.isFinishing).isFalse()

        assertThat(shadowOf(launch()).nextStartedActivity).isNull()
    }

    // SPEC:ui-design:R44
    @Test
    fun granted_continuesWithoutANotice() {
        shadowOf(app).grantPermissions(case.permission)
        val activity = openPage()
        press(activity, R.string.cont)
        assertThat(dialog()).isNull()
        assertInTheApp(activity)
    }

    /** Onboarding is needed again, for its missing configuration: it asks for that only. */
    // SPEC:ui-design:R44
    @Test
    fun continuedWithoutItBefore_onboardingLeavesItsPageOut() {
        continueWithoutIt()
        assertThat(Constants.getConfigFile(app).delete()).isTrue()

        val pages = savedState(Robolectric.buildActivity(OnboardingActivity::class.java).setup()).pages
        assertThat(pages).contains(OnboardingPage.KEY_GENERATION)
        assertThat(pages).doesNotContain(case.page)
    }

    /** Android can take a grant back (an unused app) and then prompts as if for the first time. */
    // SPEC:ui-design:R44
    @Test
    fun refusedThenGranted_theNextRefusalCountsAsTheFirst() {
        refuse(openPage())
        shadowOf(app).grantPermissions(case.permission)
        launch()
        shadowOf(app).denyPermissions(case.permission)

        refuse(openPage())
        assertThat(dialog()).isNull()
    }

    // SPEC:ui-design:R44
    @Test
    fun refusedTwice_offersAndroidsSettings() {
        refuse(openPage())
        // Closing the first prompt without an answer looks the same, and Android would ask again.
        assertThat(dialog()).isNull()

        val activity = openPage()
        refuse(activity)
        assertThat(title()).isEqualTo(case.off)

        answer(DialogInterface.BUTTON_POSITIVE)
        val opened = shadowOf(activity).nextStartedActivity
        assertThat(opened.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(opened.data.toString()).isEqualTo("package:" + app.packageName)
        assertThat(activity.isFinishing).isFalse()
    }

    /** Android answers a request it dropped, such as one made during another, with an empty result. */
    // SPEC:ui-design:R44
    @Test
    fun interruptedPrompt_isNoRefusal() {
        val interrupted = openPage()
        interrupted.onRequestPermissionsResult(ask(interrupted), emptyArray(), intArrayOf())

        refuse(openPage())
        assertThat(dialog()).isNull()
    }

    // SPEC:ui-design:R44
    @Test
    fun continueWithoutIt_goesToTheNextPage() {
        val onboarding = open(OnboardingPage.BATTERY_OPTIMIZATION)
        press(onboarding.get(), R.string.cont)
        answer(DialogInterface.BUTTON_POSITIVE)

        assertThat(savedState(onboarding).currentPage).isEqualTo(1)
        assertThat(onboarding.get().isFinishing).isFalse()
    }

    /** Coming back from Android's settings with the permission already moves on by itself. */
    // SPEC:ui-design:R44
    @Test
    fun allowedInAndroidsSettingsMeanwhile_theOpenNoticeSkipsNothing() {
        val onboarding = open(OnboardingPage.BATTERY_OPTIMIZATION)
        press(onboarding.get(), R.string.cont)
        onboarding.pause()
        shadowOf(app).grantPermissions(case.permission)
        onboarding.resume()
        assertThat(savedState(onboarding).currentPage).isEqualTo(1)

        answer(DialogInterface.BUTTON_POSITIVE)
        assertThat(savedState(onboarding).currentPage).isEqualTo(1)
        assertThat(onboarding.get().isFinishing).isFalse()
    }

    /** Whoever allows it after all has changed their mind: if Android takes it back, they are asked again. */
    // SPEC:ui-design:R44
    @Test
    fun continuedWithoutIt_thenAllowed_theChoiceIsForgotten() {
        continueWithoutIt()
        shadowOf(app).grantPermissions(case.permission)
        assertInTheApp(launch())

        shadowOf(app).denyPermissions(case.permission)
        assertThat(shadowOf(launch()).nextStartedActivity).isNull()
    }

    /** The page must not contradict the notice, which says what still works without it. */
    // SPEC:ui-design:R44
    @Test
    fun page_doesNotCallThePermissionRequired() {
        assertThat(ComposeTree.words(openPage().window).filter { it.startsWith("Required") }).isEmpty()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases() = Case.values().toList()
    }
}
