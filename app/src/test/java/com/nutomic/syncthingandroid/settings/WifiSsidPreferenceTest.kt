package com.nutomic.syncthingandroid.settings

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.permissions.PermissionPrompt
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.util.LocalActivityScope
import kotlinx.coroutines.flow.MutableStateFlow
import me.zhanghai.compose.preference.Preferences
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers

/**
 * Choosing "Selected Wi-Fi networks". With location allowed it names what is off, read at that
 * moment, since the user can turn it on from the quick settings without leaving. With location
 * allowed only while the app is open, it asks for "all the time": Android otherwise hides the
 * Wi-Fi name once the app leaves the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "en")
class WifiSsidPreferenceTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val location = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
    private val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val background = Manifest.permission.ACCESS_BACKGROUND_LOCATION

    @Before
    fun grantLocation() {
        ShadowDialog.reset()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, background,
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
        val denied = listOf(Manifest.permission.ACCESS_FINE_LOCATION, background).map { "denied_$it" }
        denials.edit().apply { denied.forEach { putBoolean(it, true) } }.commit()
        show(known = emptySet())
        assertThat(denials.all.keys).containsNoneIn(denied)
    }

    private fun dialogWords(): List<String> =
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.let { ComposeTree.words(it.window!!) }.orEmpty()

    private fun press(label: String) = ComposeTree.click(ShadowDialog.getLatestDialog().window!!, label)

    private fun asked(activity: ComponentActivity) = shadowOf(activity).lastRequestedPermission

    private fun answer(activity: ComponentActivity, vararg results: Int) {
        val request = asked(activity)
        activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, results)
        ComposeTree.settle()
    }

    /** Location allowed, but not "all the time": the network "Home" is saved, and location is on. */
    private fun allowedOnlyWhileOpen(): ComponentActivity {
        shadowOf(app).denyPermissions(background)
        location.setLocationEnabled(true)
        return show(known = setOf("Home"))
    }

    // SPEC:ui-design:R44
    @Test
    fun allowedOnlyWhileOpen_explainsThenAsksForAllTheTime() {
        val activity = allowedOnlyWhileOpen()
        choose(activity)
        assertThat(asked(activity)).isNull()
        assertThat(dialogWords()).contains("Allow location all the time?")

        press("Continue")
        assertThat(asked(activity).requestedPermissions).asList().containsExactly(background)

        shadowOf(app).grantPermissions(background)
        answer(activity, PackageManager.PERMISSION_GRANTED)
        assertThat(dialogWords()).contains("Home")
    }

    /** The user came to choose networks, and the list works while the app is open. */
    // SPEC:ui-design:R44
    @Test
    fun allTheTime_notNow_stillOffersTheNetworks() {
        val activity = allowedOnlyWhileOpen()
        choose(activity)
        press("Not now")
        assertThat(asked(activity)).isNull()
        assertThat(dialogWords()).contains("Home")
    }

    /** Whether Android would still ask for [permission] after a refusal. */
    private fun androidStillAsks(permission: String, asks: Boolean) =
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(permission, asks)

    /** Chooses the row in a new activity, which allows one request at a time, and refuses "all the time". */
    private fun refuseAllTheTime(): ComponentActivity {
        val activity = allowedOnlyWhileOpen()
        choose(activity)
        press("Continue")
        answer(activity, PackageManager.PERMISSION_DENIED)
        return activity
    }

    // SPEC:ui-design:R44
    @Test
    fun allTheTime_refusedTwice_offersAndroidsSettings() {
        androidStillAsks(background, true)
        refuseAllTheTime()
        assertThat(dialogWords()).contains("Home")
        press("Cancel")

        androidStillAsks(background, false)
        val activity = refuseAllTheTime()
        assertThat(dialogWords()).containsAtLeast(
            "Location is allowed only while the app is open",
            "Android hides the Wi-Fi network's name once you leave the app, and Syncthing pauses. " +
                "In Android settings, set location for Syncthing-Fork to \"Allow all the time\".",
        )

        press("Open settings")
        assertThat(shadowOf(activity).nextStartedActivity.action)
            .isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    /** Onboarding asks for it too. After two refusals there, Android opens nothing on "Continue". */
    // SPEC:ui-design:R44
    @Test
    fun allTheTime_androidNoLongerAsks_offersAndroidsSettingsAtOnce() {
        refuseAllTheTime()
        assertThat(dialogWords()).contains("Location is allowed only while the app is open")
    }

    /** Android answers a request it dropped with an empty result, which is no refusal. */
    // SPEC:ui-design:R44
    @Test
    fun allTheTime_interrupted_opensNothing() {
        val activity = allowedOnlyWhileOpen()
        choose(activity)
        press("Continue")
        activity.onRequestPermissionsResult(asked(activity).requestCode, emptyArray(), intArrayOf())
        ComposeTree.settle()
        assertThat(dialogWords()).isEmpty()
    }

    // SPEC:ui-design:R44
    @Test
    fun locationRefusedBefore_explainsThenAsksForLocationItself() {
        val fine = Manifest.permission.ACCESS_FINE_LOCATION
        val coarse = Manifest.permission.ACCESS_COARSE_LOCATION
        shadowOf(app).denyPermissions(fine, coarse, background)
        androidStillAsks(fine, true)
        val activity = show(known = setOf("Home"))
        choose(activity)
        assertThat(dialogWords()).contains("Allow location access?")

        press("Continue")
        assertThat(asked(activity).requestedPermissions).asList().containsExactly(fine, coarse)
    }

    /**
     * Android does not send the Wi-Fi name again when location is allowed, so the card on this
     * screen would keep the old reason: back from Android's page, the service looks again.
     */
    // SPEC:run-conditions:R08
    @Test
    fun backFromAndroidsPage_theServiceLooksAgain() {
        var looks = 0
        val service = object : SyncthingService() {
            override fun evaluateRunConditions() {
                looks++
            }
        }
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        val screen = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val scope = screen.get().lifecycleScope
        val flow = createPreferenceFlow(prefs, scope)
        screen.get().setContent {
            CompositionLocalProvider(
                LocalActivityScope provides scope,
                LocalSettingsNavigator provides NoNavigator,
                LocalSyncthingService provides service,
            ) {
                ProvidePreferenceLocals(flow = flow) { SettingsRunConditionsScreen() }
            }
        }
        ComposeTree.settle()
        screen.pause()
        looks = 0
        screen.resume()
        assertThat(looks).isEqualTo(1)
    }

    private object NoNavigator : Navigator<SettingsRoute> {
        override fun navigateTo(route: SettingsRoute) = Unit
        override fun navigateBack() = Unit
        override fun navigateUp() = Unit
    }

    /** Android 11 and later ignore a request for both at once, so one follows the other. */
    // SPEC:ui-design:R44
    @Test
    fun locationJustAllowed_goesOnToAllTheTime() {
        val fine = Manifest.permission.ACCESS_FINE_LOCATION
        val coarse = Manifest.permission.ACCESS_COARSE_LOCATION
        shadowOf(app).denyPermissions(fine, coarse, background)
        val activity = show(known = setOf("Home"))
        choose(activity)
        assertThat(asked(activity).requestedPermissions).asList().containsExactly(fine, coarse)
        assertThat(dialogWords()).isEmpty()

        shadowOf(app).grantPermissions(fine, coarse)
        answer(activity, PackageManager.PERMISSION_GRANTED, PackageManager.PERMISSION_GRANTED)
        assertThat(dialogWords()).contains("Allow location all the time?")
    }

    /** Native graphics, so text has its real width. */
    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "it-w320dp-h568dp-xhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun allTheTime_largeText_theReasonScrolls_andBothButtonsAreReachable() {
        RuntimeEnvironment.setFontScale(2f)
        choose(allowedOnlyWhileOpen())
        val window = ShadowDialog.getLatestDialog().window!!
        val reason = ComposeTree.find(window, app.getString(
            R.string.fork_perm_background_body, PermissionPrompt.allTheTimeLabel(app)))
        val hidden = generateSequence(reason) { it.parent }
            .firstNotNullOf { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
        assertThat(hidden.maxValue()).isGreaterThan(0f)
        ComposeTree.assertReachable(window, app.getString(R.string.fork_perm_not_now))
        ComposeTree.assertReachable(window, app.getString(R.string.cont))
    }

    /** Before Android 10 location has no "only while the app is open". */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [24])
    fun beforeAndroid10_doesNotAskForAllTheTime() {
        val activity = allowedOnlyWhileOpen()
        choose(activity)
        assertThat(asked(activity)).isNull()
        assertThat(dialogWords()).contains("Home")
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
