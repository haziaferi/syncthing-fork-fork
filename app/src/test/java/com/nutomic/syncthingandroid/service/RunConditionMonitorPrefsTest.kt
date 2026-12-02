package com.nutomic.syncthingandroid.service

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RunConditionMonitorPrefsTest {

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
}
