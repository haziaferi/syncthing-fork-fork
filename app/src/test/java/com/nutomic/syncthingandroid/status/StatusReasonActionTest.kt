package com.nutomic.syncthingandroid.status

import android.app.Application
import android.provider.Settings
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import com.nutomic.syncthingandroid.service.SyncthingService
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The button of a reason on Status leads to where the user can change it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "en")
class StatusReasonActionTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @After
    fun tearDown() = LiveRunState.resetForTest()

    // SPEC:ui-design:R21
    @Test
    fun locationOnlyWhileOpen_opensTheAppsPageInAndroidsSettings() {
        LiveRunState.onServiceState(SyncthingService.State.DISABLED)
        LiveRunState.onDecision(Decision(false, listOf(Reason.LOCATION_ONLY_WHILE_OPEN), false, 0))
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        activity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, ForkStatusFragment()).commitNow()
        ComposeTree.settle()

        ComposeTree.click(activity.window, "Open settings")
        val opened = shadowOf(activity).nextStartedActivity
        assertThat(opened.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(opened.data.toString()).isEqualTo("package:" + app.packageName)
    }
}
