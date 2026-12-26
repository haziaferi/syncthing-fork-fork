package com.nutomic.syncthingandroid.theme

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.activities.ThemedAppCompatActivity
import com.nutomic.syncthingandroid.service.Constants
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * The first screen of a new process, opened from the notification or a share, with the app's own
 * theme set against the phone's. The window reads the status bar and its background from the theme
 * once, when it is built; Android 14 and older never read the bar again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [28, 30, 34])
class StartScreenThemeTest {

    class Screen : ThemedAppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_SyncthingFork)
            super.onCreate(savedInstanceState)
        }
    }

    // The mode is static: a new process follows the phone until a screen has read the setting. It has
    // no other screens either: AppCompat would recreate those that other tests left open.
    @Before
    @After
    fun newProcess() {
        ReflectionHelpers.getStaticField<MutableCollection<*>>(AppCompatDelegate::class.java, "sActivityDelegates")
            .clear()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    @Suppress("DEPRECATION")
    private fun check(appTheme: String, surface: Int, darkIcons: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
            .edit().putString(Constants.PREF_APP_THEME, appTheme).commit()
        val window = Robolectric.buildActivity(Screen::class.java).setup().get().window
        assertWithMessage("status bar").that(Integer.toHexString(window.statusBarColor))
            .isEqualTo(Integer.toHexString(surface))
        assertWithMessage("dark status bar icons")
            .that(WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
            .isEqualTo(darkIcons)
        assertWithMessage("window background")
            .that(Integer.toHexString((window.decorView.background as ColorDrawable).color))
            .isEqualTo(Integer.toHexString(surface))
    }

    // SPEC:ui-design:R10
    @Test
    @Config(qualifiers = "notnight")
    fun darkApp_onLightPhone() = check("2", 0xff0f1416.toInt(), darkIcons = false)

    // SPEC:ui-design:R10
    @Test
    @Config(qualifiers = "night")
    fun lightApp_onDarkPhone() = check("1", 0xfff6fafd.toInt(), darkIcons = true)
}
