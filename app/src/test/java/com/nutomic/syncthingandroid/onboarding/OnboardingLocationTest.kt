package com.nutomic.syncthingandroid.onboarding

import android.Manifest
import android.os.Bundle
import androidx.compose.ui.semantics.SemanticsActions
import androidx.core.os.BundleCompat
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeSemantics
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * Onboarding's location page: reading the Wi-Fi network's name needs precise location from
 * Android 10, and Android 12 ignores a request for it made without approximate location.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class OnboardingLocationTest {

    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()
    private val stateKey = "onboarding_ui_state"

    @Before
    fun setUp() {
        ShadowEnvironment.addExternalDir("sdcard")
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    /** Onboarding opened on its location page. */
    private fun openLocationPage(): ActivityController<OnboardingActivity> {
        val state = Bundle()
        state.putSerializable(stateKey, OnboardingUiState(pages = listOf(OnboardingPage.LOCATION_PERMISSION)))
        return Robolectric.buildActivity(OnboardingActivity::class.java).setup(state)
    }

    private fun locationCountsAsGranted(vararg permissions: String): Boolean {
        shadowOf(app).grantPermissions(*permissions)
        val saved = Bundle()
        openLocationPage().saveInstanceState(saved)
        return BundleCompat.getSerializable(saved, stateKey, OnboardingUiState::class.java)!!.hasLocationPermission
    }

    @Test
    fun grantButton_asksForPreciseAndApproximateTogether() {
        val activity = openLocationPage().get()

        ComposeSemantics.withText(activity, activity.getString(R.string.grant_permission))
            .config[SemanticsActions.OnClick].action!!.invoke()

        assertThat(shadowOf(activity).lastRequestedPermission.requestedPermissions).asList().containsExactly(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    // SPEC:run-conditions:R08
    @Test
    fun approximateLocation_doesNotCount() {
        assertThat(locationCountsAsGranted(
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)).isFalse()
    }

    // SPEC:run-conditions:R08
    @Test
    fun preciseLocationAllTheTime_counts() {
        assertThat(locationCountsAsGranted(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)).isTrue()
    }

    // SPEC:run-conditions:R08
    @Test
    fun preciseLocationOnlyWhileOpen_doesNotCount() {
        assertThat(locationCountsAsGranted(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)).isFalse()
    }
}
