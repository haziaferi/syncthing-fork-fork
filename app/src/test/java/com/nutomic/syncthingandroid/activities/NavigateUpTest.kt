package com.nutomic.syncthingandroid.activities

import android.app.Application
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.appcompat.widget.Toolbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.recentchanges.RecentChangesScreen
import com.nutomic.syncthingandroid.settings.LicensesScreen
import com.nutomic.syncthingandroid.settings.LocalSettingsNavigator
import com.nutomic.syncthingandroid.settings.Navigator
import com.nutomic.syncthingandroid.settings.SettingsRoute
import com.nutomic.syncthingandroid.settings.SettingsScaffold
import com.nutomic.syncthingandroid.webgui.WebGuiScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What TalkBack says for the arrow in each top bar: "Navigate up", on XML and Compose screens alike. */
@RunWith(RobolectricTestRunner::class)
// With a region, as phones have: a bare "en" picks AppCompat's en-XC pseudo-locale.
@Config(application = Application::class, sdk = [37], qualifiers = "en-rUS")
class NavigateUpTest {

    class XmlScreen : SyncthingActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_SyncthingFork)
            super.onCreate(savedInstanceState)
            setContentView(R.layout.activity_log)
        }
    }

    private object NoNavigator : Navigator<SettingsRoute> {
        override fun navigateTo(route: SettingsRoute) = Unit
        override fun navigateBack() = Unit
        override fun navigateUp() = Unit
    }

    private fun words(content: @Composable () -> Unit): List<String> {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            CompositionLocalProvider(LocalSettingsNavigator provides NoNavigator) { content() }
        }
        ComposeTree.settle()
        return ComposeTree.words(activity.window)
    }

    // SPEC:ui-design:R13
    @Test
    fun xmlScreen() {
        val toolbar = Robolectric.buildActivity(XmlScreen::class.java).create().start().postCreate(null).get()
            .findViewById<Toolbar>(R.id.toolbar)
        assertThat(toolbar.navigationContentDescription.toString()).isEqualTo("Navigate up")
    }

    // SPEC:ui-design:R13
    @Test
    fun settingsScreens() {
        assertThat(words { SettingsScaffold(title = "Any") }).contains("Navigate up")
        assertThat(words { LicensesScreen() }).contains("Navigate up")
    }

    // SPEC:ui-design:R13
    @Test
    fun recentChanges() {
        val words = words {
            RecentChangesScreen(
                changes = emptyList(), isRefreshing = false, showExactTimes = false,
                onNavigateBack = {}, onRefresh = {}, onToggleExactTimes = {}, onItemClick = {},
            )
        }
        assertThat(words).contains("Navigate up")
    }

    // SPEC:ui-design:R13
    @Test
    fun webGui() {
        val words = words {
            // Not loading: the spinner's endless animation would keep the test's clock busy for ever.
            WebGuiScreen(loading = false, error = null, onNavigateBack = {}, webViewFactory = { WebView(it) })
        }
        assertThat(words).contains("Navigate up")
    }

    /** The main screen's button opens the drawer, so it keeps its own name. */
    // SPEC:ui-design:R13
    @Test
    @Config(application = SyncthingApp::class)
    fun mainScreen_drawerButtonIsTheMainMenu() {
        val main = Robolectric.buildActivity(MainActivity::class.java).create().start().postCreate(null).get()
        val toolbar = main.findViewById<Toolbar>(R.id.toolbar)
        assertThat(toolbar.navigationContentDescription.toString()).isEqualTo("Main Menu")
    }
}
