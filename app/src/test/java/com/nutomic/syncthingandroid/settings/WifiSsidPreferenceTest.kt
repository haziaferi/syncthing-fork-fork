package com.nutomic.syncthingandroid.settings

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.LocationManager
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import me.zhanghai.compose.preference.Preferences
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers

/**
 * Choosing "Selected Wi-Fi networks" with the location permission granted: it names what is off,
 * read at that moment, since the user can turn it on from the quick settings without leaving.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "en")
class WifiSsidPreferenceTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val location = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
    private val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager

    @Before
    fun grantLocation() {
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }

    @Suppress("DEPRECATION")
    private fun connectTo(ssid: String) {
        val info = ReflectionHelpers.callConstructor(WifiInfo::class.java)
        shadowOf(info).setSSID(ssid)
        shadowOf(wifi).setConnectionInfo(info)
    }

    private fun show(known: Set<String>): ComponentActivity {
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        prefs.edit().putStringSet(Constants.PREF_KNOWN_WIFI_SSIDS, known).commit()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            ProvidePreferenceLocals(flow = createPreferenceFlow(prefs, activity.lifecycleScope)) {
                WifiSsidPreference(enabled = true, setPendingEvaluation = {})
            }
        }
        ComposeTree.settle()
        return activity
    }

    private fun choose(activity: ComponentActivity) =
        ComposeTree.click(activity.window, app.getString(R.string.specify_wifi_ssid_whitelist))

    @Test
    fun locationOff_noNetworkSaved_asksForLocation() {
        location.setLocationEnabled(false)
        choose(show(known = emptySet()))
        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(app.getString(R.string.sync_only_wifi_ssids_wifi_turn_on_location))
    }

    @Test
    fun locationOn_noNetworkFound_asksForWifi() {
        location.setLocationEnabled(true)
        choose(show(known = emptySet()))
        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(app.getString(R.string.sync_only_wifi_ssids_wifi_turn_on_wifi))
        assertThat(ShadowDialog.getLatestDialog()).isNull()
    }

    @Test
    fun locationTurnedOnMeanwhile_offersTheCurrentNetwork() {
        location.setLocationEnabled(false)
        val activity = show(known = emptySet())
        choose(activity)
        location.setLocationEnabled(true)
        connectTo("Home")
        choose(activity)
        assertThat(ShadowToast.shownToastCount()).isEqualTo(1)
        assertThat(ComposeTree.words(ShadowDialog.getLatestDialog().window!!)).contains("Home")
    }

    /** Android can take the grant back later, and then prompts as if for the first time (R44). */
    @Test
    fun permissionGranted_forgetsAnEarlierRefusal() {
        val denials = app.getSharedPreferences("permission_prompt", Context.MODE_PRIVATE)
        val denied = "denied_" + Manifest.permission.ACCESS_FINE_LOCATION
        denials.edit().putBoolean(denied, true).commit()
        show(known = emptySet())
        assertThat(denials.contains(denied)).isFalse()
    }

    /** The Wi-Fi networks row alone, made again when Android recreates the screen. */
    class Screen : ComponentActivity() {
        lateinit var flow: MutableStateFlow<Preferences>
        /** The settings as they were before the row was shown. */
        lateinit var stored: Preferences

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            flow = createPreferenceFlow(PreferenceManager.getDefaultSharedPreferences(this), lifecycleScope)
            stored = flow.value
            setContent {
                ProvidePreferenceLocals(flow = flow) {
                    WifiSsidPreference(enabled = true, setPendingEvaluation = {})
                }
            }
        }
    }

    /** The late report of a needless save could undo the change the user makes right after. */
    @Test
    fun opening_withNothingChanged_savesNothing() {
        PreferenceManager.getDefaultSharedPreferences(app).edit()
            .putStringSet(Constants.PREF_KNOWN_WIFI_SSIDS, setOf("Home")).commit()
        val screen = Robolectric.buildActivity(Screen::class.java).setup().get()
        ComposeTree.settle()
        assertThat(ComposeTree.words(screen.window))
            .contains(app.getString(R.string.specify_wifi_ssid_whitelist))
        assertThat(screen.flow.value).isSameInstanceAs(screen.stored)
    }
}
