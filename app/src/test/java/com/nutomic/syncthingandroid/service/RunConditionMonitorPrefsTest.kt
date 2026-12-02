package com.nutomic.syncthingandroid.service

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunState
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RunConditionMonitorPrefsTest {

    private lateinit var prefs: SharedPreferences
    private lateinit var monitor: RunConditionMonitor
    private var shutDown = false

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
        LiveRunState.resetForTest()
        monitor = RunConditionMonitor(context, prefs, { }, { })
        idle()
    }

    @After
    fun tearDown() {
        if (!shutDown) {
            monitor.shutdown()
        }
        LiveRunState.resetForTest()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    // SPEC:ui-design:R43
    @Test
    fun isRunConditionKey_appWideKeys() {
        val keys = listOf(
            Constants.PREF_RUN_ON_MOBILE_DATA,
            Constants.PREF_RUN_ON_ROAMING,
            Constants.PREF_RUN_ON_WIFI,
            Constants.PREF_RUN_ON_METERED_WIFI,
            Constants.PREF_USE_WIFI_SSID_WHITELIST,
            Constants.PREF_WIFI_SSID_WHITELIST,
            Constants.PREF_POWER_SOURCE,
            Constants.PREF_RESPECT_BATTERY_SAVING,
            Constants.PREF_RESPECT_MASTER_SYNC,
            Constants.PREF_RUN_IN_FLIGHT_MODE,
            Constants.PREF_RUN_ON_TIME_SCHEDULE,
            Constants.PREF_SYNC_DURATION_MINUTES,
            Constants.PREF_SLEEP_INTERVAL_MINUTES,
            Constants.DYN_PREF_OBJECT_SYNC_ON_WIFI(Constants.PREF_OBJECT_PREFIX_FOLDER + "abcd-1234"),
            Constants.DYN_PREF_OBJECT_SYNC_ON_POWER_SOURCE(Constants.PREF_OBJECT_PREFIX_DEVICE + "DEVICE-ID"),
            Constants.PREF_OBJECT_PREFIX_FOLDER + "abcd-1234_custom_sync_conditions_enabled",
            Constants.PREF_OBJECT_PREFIX_DEVICE + "DEVICE-ID_run_on_mobile_data"
        )
        for (key in keys) {
            assertWithMessage(key).that(RunConditionMonitor.isRunConditionKey(key)).isTrue()
        }
    }

    @Test
    fun isRunConditionKey_otherKeys_false() {
        for (key in listOf(Constants.PREF_APP_THEME, "backup_password", null)) {
            assertWithMessage(key.toString()).that(RunConditionMonitor.isRunConditionKey(key)).isFalse()
        }
    }

    // SPEC:ui-design:R43
    @Test
    fun runConditionKeyChange_redecides() {
        val before = monitor.lastDecision
        assertThat(before).isNotNull()

        prefs.edit().putBoolean(Constants.PREF_RUN_ON_MOBILE_DATA, true).commit()
        idle()
        val afterAppWide = monitor.lastDecision
        assertThat(afterAppWide).isNotSameInstanceAs(before)
        assertThat(LiveRunState.current().decision).isNotNull()

        prefs.edit().putBoolean(
            Constants.DYN_PREF_OBJECT_SYNC_ON_WIFI(Constants.PREF_OBJECT_PREFIX_FOLDER + "abcd-1234"), false
        ).commit()
        idle()
        assertThat(monitor.lastDecision).isNotSameInstanceAs(afterAppWide)

        val afterObject = monitor.lastDecision
        prefs.edit().putString(Constants.PREF_APP_THEME, "1").commit()
        idle()
        assertThat(monitor.lastDecision).isSameInstanceAs(afterObject)
    }

    @Test
    fun afterShutdown_keyChange_ignored() {
        monitor.shutdown()
        shutDown = true
        val before = monitor.lastDecision

        prefs.edit().putBoolean(Constants.PREF_RUN_ON_MOBILE_DATA, true).commit()
        idle()

        assertThat(monitor.lastDecision).isSameInstanceAs(before)

        // The half above also passes from mShutdown alone. This half is the proof that the
        // listener is unregistered: a force change no longer reaches the live state.
        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        prefs.edit().putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_STOP).commit()
        idle()
        assertThat(LiveRunState.current().state).isEqualTo(RunState.RUNNING)
    }

    @Test
    fun forcePrefChange_updatesLiveState() {
        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.RUNNING)

        prefs.edit().putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_STOP).commit()
        idle()

        assertThat(LiveRunState.current().state).isEqualTo(RunState.PAUSED_BY_YOU)
    }
}
