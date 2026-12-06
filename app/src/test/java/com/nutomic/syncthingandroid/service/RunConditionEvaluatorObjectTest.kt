package com.nutomic.syncthingandroid.service

import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.service.DeviceConditions.Transport
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RunConditionEvaluatorObjectTest {

    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
        prefs.edit().clear().commit()
    }

    // Copied from RunConditionEvaluatorTest.
    private fun device(): DeviceConditions.Builder = DeviceConditions.Builder()
        .charging(true)
        .powerSaving(false)
        .masterSyncEnabled(true)
        .transport(Transport.NO_ACTIVE_NETWORK)

    private fun wifi(): DeviceConditions = device().transport(Transport.WIFI).wifiConnected(true).wifiValidated(true)
        .wifiInfoAvailable(true).wifiSsid("\"Home\"").build()

    private fun unvalidatedWifi(): DeviceConditions.Builder =
        device().wifiConnected(true).wifiValidated(false).wifiInfoAvailable(true).wifiSsid("\"Lan\"")

    private class Case(
        val name: String,
        val obj: String,
        val device: DeviceConditions,
        val expected: Boolean,
        val setup: SharedPreferences.Editor.(String) -> Unit = {},
    )

    private val folder = Constants.PREF_OBJECT_PREFIX_FOLDER + "abc"
    private val device = Constants.PREF_OBJECT_PREFIX_DEVICE + "wired"
    private val homeOnly = setOf("\"Home\"")

    /** The checkObjectConditions cases of RunConditionEvaluatorTest, one row each. */
    private fun cases(): List<Case> = listOf(
        Case("usesObjectPrefNames, on", folder, wifi(), true) {
            putBoolean(Constants.PREF_RUN_ON_WIFI, false)
            putBoolean(Constants.DYN_PREF_OBJECT_SYNC_ON_WIFI(it), true)
        },
        Case("usesObjectPrefNames, off", folder, wifi(), false) {
            putBoolean(Constants.PREF_RUN_ON_WIFI, false)
            putBoolean(Constants.DYN_PREF_OBJECT_SYNC_ON_WIFI(it), false)
        },
        Case("unvalidatedWifi carries traffic, roaming data in the background", folder,
            unvalidatedWifi().transport(Transport.WIFI).mobileConnected(true).roaming(true).build(), true) {
            putBoolean(Constants.PREF_RUN_ON_MOBILE_DATA, true)
            putBoolean(Constants.PREF_RUN_ON_ROAMING, false)
            putBoolean(Constants.DYN_PREF_OBJECT_SYNC_ON_MOBILE_DATA(it), true)
        },
        Case("unvalidatedWifi, object mobile pref", folder,
            unvalidatedWifi().transport(Transport.MOBILE).mobileConnected(true).build(), true) {
            putBoolean(Constants.PREF_RUN_ON_MOBILE_DATA, false)
            putBoolean(Constants.DYN_PREF_OBJECT_SYNC_ON_MOBILE_DATA(it), true)
        },
        Case("ethernet, Wi-Fi list on, folder", folder,
            device().transport(Transport.ETHERNET).ethernetConnected(true).build(), true) {
            putBoolean(Constants.DYN_PREF_OBJECT_USE_WIFI_SSID_WHITELIST(it), true)
            putStringSet(Constants.DYN_PREF_OBJECT_SELECTED_WHITELIST_SSID(it), homeOnly)
        },
        Case("unlisted Wi-Fi, Wi-Fi list on, folder", folder,
            device().transport(Transport.WIFI).wifiConnected(true).wifiValidated(true)
                .wifiInfoAvailable(true).wifiSsid("\"Work\"").build(), false) {
            putBoolean(Constants.DYN_PREF_OBJECT_USE_WIFI_SSID_WHITELIST(it), true)
            putStringSet(Constants.DYN_PREF_OBJECT_SELECTED_WHITELIST_SSID(it), homeOnly)
        },
        Case("ethernet, Wi-Fi list on, device", device,
            device().transport(Transport.ETHERNET).ethernetConnected(true).build(), true) {
            putBoolean(Constants.DYN_PREF_OBJECT_USE_WIFI_SSID_WHITELIST(it), true)
            putStringSet(Constants.DYN_PREF_OBJECT_SELECTED_WHITELIST_SSID(it), homeOnly)
        },
        Case("unlisted Wi-Fi, Wi-Fi list on, device", device,
            device().transport(Transport.WIFI).wifiConnected(true).wifiValidated(true)
                .wifiInfoAvailable(true).wifiSsid("\"Work\"").build(), false) {
            putBoolean(Constants.DYN_PREF_OBJECT_USE_WIFI_SSID_WHITELIST(it), true)
            putStringSet(Constants.DYN_PREF_OBJECT_SELECTED_WHITELIST_SSID(it), homeOnly)
        },
        Case("R07 row 1", folder,
            device().transport(Transport.WIFI).wifiConnected(true).wifiValidated(true).mobileConnected(true).build(),
            true),
        Case("R07 row 2", folder, unvalidatedWifi().transport(Transport.WIFI).build(), true),
        Case("R07 row 3", folder, unvalidatedWifi().transport(Transport.MOBILE).mobileConnected(true).build(), false),
        Case("R07 row 3, validated Wi-Fi beside mobile", folder,
            device().transport(Transport.MOBILE).mobileConnected(true).wifiConnected(true).wifiValidated(true).build(),
            false),
        Case("R07 row 1, mobile in the background", folder,
            unvalidatedWifi().transport(Transport.WIFI).mobileConnected(true).build(), true),
        Case("R07 row 4", folder,
            device().transport(Transport.ETHERNET).ethernetConnected(true).wifiConnected(true).wifiValidated(true)
                .wifiMetered(true).build(), true),
        Case("R07 row 5, mobile off", folder, device().transport(Transport.MOBILE).mobileConnected(true).build(),
            false),
        Case("R07 row 5, mobile on", folder, device().transport(Transport.MOBILE).mobileConnected(true).build(),
            true) {
            putBoolean(Constants.DYN_PREF_OBJECT_SYNC_ON_MOBILE_DATA(it), true)
        },
        Case("R07 row 6", folder, device().transport(Transport.NO_ACTIVE_NETWORK).build(), false),
    )

    @Test
    fun decideObject_agreesWithCheckObjectConditions() {
        for (case in cases()) {
            prefs.edit().clear().commit()
            prefs.edit().apply { case.setup(this, case.obj) }.commit()
            val checked = RunConditionEvaluator.checkObjectConditions(prefs, case.device, case.obj)
            val decision = RunConditionEvaluator.decideObject(prefs, case.device, case.obj)
            assertWithMessage("${case.name}: checkObjectConditions").that(checked).isEqualTo(case.expected)
            assertWithMessage("${case.name}: decideObject").that(decision.shouldRun).isEqualTo(checked)
            assertWithMessage("${case.name}: onEthernet").that(decision.onEthernet)
                .isEqualTo(case.device.transport == Transport.ETHERNET)
            assertWithMessage("${case.name}: onMobileData").that(decision.onMobileData)
                .isEqualTo(case.device.transport == Transport.MOBILE)
        }
    }

    // SPEC:ui-design:R43
    @Test
    fun decideObject_mobileNotAllowed_onMobile_reasonMobileDataDisallowed() {
        val d = device().transport(Transport.MOBILE).mobileConnected(true).build()

        val decision = RunConditionEvaluator.decideObject(prefs, d, folder)

        assertThat(decision.shouldRun).isFalse()
        assertThat(decision.onMobileData).isTrue()
        assertThat(decision.reasons).containsExactly(Reason.MOBILE_DATA_DISALLOWED, Reason.NOT_ON_WIFI).inOrder()
    }

    @Test
    fun decideObject_notCharging_reasonNotCharging() {
        prefs.edit().putString(Constants.DYN_PREF_OBJECT_SYNC_ON_POWER_SOURCE(folder), Constants.PowerSource.CHARGER)
            .commit()

        val decision = RunConditionEvaluator.decideObject(prefs, device().charging(false).build(), folder)

        assertThat(decision.shouldRun).isFalse()
        assertThat(decision.reasons).containsExactly(Reason.NOT_CHARGING)
    }
}
