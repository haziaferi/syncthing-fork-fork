package com.nutomic.syncthingandroid.status

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Looper
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.RunConditionMonitor
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class StateActionReceiverTest {

    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private val decisionRequests = mutableListOf<Intent>()
    private val capture = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            decisionRequests.add(intent)
        }
    }

    // LocalBroadcastManager is deprecated, but it is how the app asks for a new run decision.
    @Suppress("DEPRECATION")
    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
        LocalBroadcastManager.getInstance(context).registerReceiver(
            capture,
            IntentFilter(RunConditionMonitor.ACTION_UPDATE_SHOULDRUN_DECISION)
        )
    }

    @Suppress("DEPRECATION")
    @After
    fun tearDown() {
        LocalBroadcastManager.getInstance(context).unregisterReceiver(capture)
    }

    private fun force() = prefs.getInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, -1)

    private fun receive(intent: Intent) {
        StateActionReceiver().onReceive(context, intent)
        shadowOf(Looper.getMainLooper()).idle()
    }

    // SPEC:ui-design:R25
    @Test
    fun pause_writesForceStop() {
        val intent = StateActionReceiver.intent(context, StateAction.PAUSE)
        assertThat(intent.action).isEqualTo(context.packageName + ".STATE_ACTION")
        assertThat(intent.getStringExtra("action")).isEqualTo("PAUSE")

        receive(intent)

        assertThat(force()).isEqualTo(Constants.BTNSTATE_FORCE_STOP)
        assertThat(decisionRequests).hasSize(1)
    }

    @Test
    fun unknownExtra_doesNothing() {
        val intent = StateActionReceiver.intent(context, StateAction.PAUSE)
            .putExtra("action", "NOT_AN_ACTION")

        receive(intent)
        receive(Intent(intent).apply { removeExtra("action") })

        assertThat(force()).isEqualTo(-1)
        assertThat(decisionRequests).isEmpty()
    }

    // SPEC:ui-design:R25
    @Test
    fun pendingIntents_differPerAction() {
        val pause = StateActionReceiver.pendingIntent(context, StateAction.PAUSE)
        val runAnyway = StateActionReceiver.pendingIntent(context, StateAction.RUN_ANYWAY)
        val follow = StateActionReceiver.pendingIntent(context, StateAction.FOLLOW_RULES)

        assertThat(pause).isNotEqualTo(runAnyway)
        assertThat(pause).isNotEqualTo(follow)
        assertThat(runAnyway).isNotEqualTo(follow)
    }
}
