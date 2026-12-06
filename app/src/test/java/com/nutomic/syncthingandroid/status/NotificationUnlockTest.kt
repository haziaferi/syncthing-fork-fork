package com.nutomic.syncthingandroid.status

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.NotificationHandler
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import com.nutomic.syncthingandroid.service.SyncthingService
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The persistent notification's buttons can show on the lock screen, so each must ask a locked
 * phone to unlock first: an activity launch does that on every API level, and API 31+ also marks
 * the action as needing authentication.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class NotificationUnlockTest {

    class FakeService : SyncthingService() {
        override fun getCurrentState(): State = State.DISABLED
    }

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LiveRunState.resetForTest()
    }

    @After
    fun tearDown() {
        LiveRunState.resetForTest()
    }

    private fun postPausedByRules(): Notification {
        LiveRunState.onServiceState(SyncthingService.State.DISABLED)
        LiveRunState.onDecision(Decision(false, listOf(Reason.MOBILE_DATA_DISALLOWED), false, 0, true))
        val service = Robolectric.buildService(FakeService::class.java).get()
        NotificationHandler(context, PreferenceManager.getDefaultSharedPreferences(context))
            .updatePersistentNotification(service)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager).allNotifications.single()
    }

    private fun assertOpensAnActivity(action: Notification.Action, target: Class<*>) {
        val pending = shadowOf(action.actionIntent)
        assertThat(pending.isActivityIntent).isTrue()
        assertThat(pending.savedIntent.component?.className).isEqualTo(target.name)
    }

    // SPEC:ui-design:R24
    @Test
    fun stateButton_goesThroughAnActivity_andNeedsUnlock() {
        val n = postPausedByRules()
        assertOpensAnActivity(n.actions[0], ShortcutActivity::class.java)
        assertThat(RunShortcuts.actionOf(shadowOf(n.actions[0].actionIntent).savedIntent
            .getStringExtra(RunShortcuts.EXTRA_SHORTCUT))).isNotNull()
        assertThat(n.actions[0].isAuthenticationRequired).isTrue()
    }

    // SPEC:ui-design:R24
    @Test
    fun exit_needsUnlock() {
        val n = postPausedByRules()
        assertOpensAnActivity(n.actions[1], MainActivity::class.java)
        assertThat(n.actions[1].isAuthenticationRequired).isTrue()
    }

    /** Below API 31 there is no authentication flag; the activity launch alone asks to unlock. */
    // SPEC:ui-design:R24
    @Test
    @Config(sdk = [30])
    fun stateButton_api30_goesThroughAnActivity() {
        val n = postPausedByRules()
        assertOpensAnActivity(n.actions[0], ShortcutActivity::class.java)
    }
}
