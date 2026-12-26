package com.nutomic.syncthingandroid.settings

import android.app.Application
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.activities.SyncConditionsActivity
import com.nutomic.syncthingandroid.activities.ThemedAppCompatActivity
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.util.LocalActivityScope
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * A restored configuration can hold a theme or power source this build does not know, because the
 * restore checks neither the value nor that it has the type its key needs. Each screen then shows
 * the default entry.
 */
@RunWith(RobolectricTestRunner::class)
// Tall, so the lists compose every row.
@Config(application = Application::class, sdk = [37], qualifiers = "en-w411dp-h4000dp")
class UnknownListValueTest {

    class ThemedScreen : ThemedAppCompatActivity()

    private object NoNavigator : Navigator<SettingsRoute> {
        override fun navigateTo(route: SettingsRoute) = Unit
        override fun navigateBack() = Unit
        override fun navigateUp() = Unit
    }

    private val prefs: SharedPreferences
        get() = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext<Application>())

    /** A change of theme makes AppCompat recreate every open screen, also those other tests left open. */
    @Before
    fun forgetScreensOfOtherTests() = ReflectionHelpers
        .getStaticField<MutableCollection<*>>(AppCompatDelegate::class.java, "sActivityDelegates").clear()

    /** Puts back what every other test starts with; AppCompat's own setter refuses this value. */
    @After
    fun resetNightMode() = ReflectionHelpers.setStaticField(
        AppCompatDelegate::class.java, "sDefaultNightMode", AppCompatDelegate.MODE_NIGHT_UNSPECIFIED)

    private fun words(content: @Composable () -> Unit): List<String> {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val flow = createPreferenceFlow(prefs, activity.lifecycleScope)
        activity.setContent {
            CompositionLocalProvider(
                LocalActivityScope provides activity.lifecycleScope,
                LocalSettingsNavigator provides NoNavigator,
            ) {
                ProvidePreferenceLocals(flow = flow) { content() }
            }
        }
        ComposeTree.settle()
        return ComposeTree.words(activity.window)
    }

    @Test
    fun userInterface_unknownTheme_showsFollowSystem() {
        prefs.edit().putString(Constants.PREF_APP_THEME, "7").commit()
        assertThat(words { SettingsUserInterfaceScreen() }).contains("Follow system")
    }

    @Test
    fun runConditions_unknownPowerSource_showsAnySource() {
        prefs.edit().putString(Constants.PREF_POWER_SOURCE, "solar").commit()
        val any = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.power_source_ac_and_battery_power)
        assertThat(words { SettingsRunConditionsScreen() }).contains(any)
    }

    private fun openAnyScreen() {
        val screen = Robolectric.buildActivity(ThemedScreen::class.java)
        screen.get().setTheme(R.style.Theme_SyncthingFork)
        screen.setup()
    }

    @Test
    fun anyScreen_themeThatIsNoNumber_opens() {
        prefs.edit().putString(Constants.PREF_APP_THEME, "sepia").commit()
        openAnyScreen()
        assertThat(AppCompatDelegate.getDefaultNightMode()).isEqualTo(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    @Test
    fun themeStoredAsNumber_isUsedAndShown() {
        val dark = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.preference_app_theme_follow_dark)
        // The restore accepts both kinds of number.
        for (store in listOf<SharedPreferences.Editor.() -> Unit>(
            { putInt(Constants.PREF_APP_THEME, AppCompatDelegate.MODE_NIGHT_YES) },
            { putLong(Constants.PREF_APP_THEME, AppCompatDelegate.MODE_NIGHT_YES.toLong()) },
        )) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            prefs.edit().apply(store).commit()
            openAnyScreen()
            assertThat(AppCompatDelegate.getDefaultNightMode()).isEqualTo(AppCompatDelegate.MODE_NIGHT_YES)
            assertThat(words { SettingsUserInterfaceScreen() }).contains(dark)
        }
    }

    @Test
    fun anyScreen_themeOfAnotherType_followsTheSystem() {
        prefs.edit().putBoolean(Constants.PREF_APP_THEME, true).commit()
        openAnyScreen()
        assertThat(AppCompatDelegate.getDefaultNightMode()).isEqualTo(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    private val objectPowerSource = Constants.DYN_PREF_OBJECT_SYNC_ON_POWER_SOURCE("folder-photos")

    /** Opens and leaves a folder's conditions, which saves them, with an unknown app-wide power source. */
    private fun openObjectConditions() {
        prefs.edit().putString(Constants.PREF_POWER_SOURCE, "solar").commit()
        val intent = SyncConditionsActivity.createIntent(
            ApplicationProvider.getApplicationContext(), "folder-photos", "Photos")
        Robolectric.buildActivity(SyncConditionsActivity::class.java, intent)
            .create().start().postCreate(null).pause()
    }

    @Test
    @Config(application = SyncthingApp::class)
    fun objectConditions_unknownPowerSource_savesAnySource() {
        openObjectConditions()
        assertThat(prefs.getString(objectPowerSource, null)).isEqualTo(Constants.PowerSource.CHARGER_BATTERY)
    }

    /** An unknown app-wide value counts as any source, so the folder's own rule still applies. */
    @Test
    @Config(application = SyncthingApp::class)
    fun objectConditions_unknownPowerSource_keepsTheObjectsOwnRule() {
        prefs.edit().putString(objectPowerSource, Constants.PowerSource.CHARGER).commit()
        openObjectConditions()
        assertThat(prefs.getString(objectPowerSource, null)).isEqualTo(Constants.PowerSource.CHARGER)
    }
}
