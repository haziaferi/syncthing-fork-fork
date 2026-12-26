package com.nutomic.syncthingandroid.settings

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.model.Device
import com.nutomic.syncthingandroid.model.Gui
import com.nutomic.syncthingandroid.model.Options
import com.nutomic.syncthingandroid.service.RestApi
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.util.LocalActivityScope
import me.zhanghai.compose.preference.MapPreferences
import me.zhanghai.compose.preference.Preferences
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers
import java.net.URL
import java.time.Duration
import kotlin.coroutines.ContinuationInterceptor

/**
 * What the options screen reads from Syncthing's config and writes back when one option changes.
 * [WebGuiAddressTest] covers the address on its own; this checks that the screen uses it.
 */
@RunWith(RobolectricTestRunner::class)
// Tall, so the list composes every row.
@Config(application = SyncthingApp::class, sdk = [37], qualifiers = "en-w411dp-h4000dp")
class SyncthingOptionsSaveTest {

    /** A config in memory: nothing is sent, because Volley cannot load in a unit test. */
    private class FakeApi : RestApi(ApplicationProvider.getApplicationContext(), URL("https://127.0.0.1:8384"),
        "key", {}, {}) {
        var saves = 0
        override fun getLocalDevice() = Device().apply { name = "phone" }
        override fun updateDevice(newDevice: Device) {
            saves++
        }
    }

    private fun api(address: String) = FakeApi().apply {
        setField("mUrVersionMax", 3)
        setField("mConfig", com.nutomic.syncthingandroid.model.Config())
        editSettings(Gui().apply { this.address = address; user = "me" }, Options().apply {
            listenAddresses = arrayOf("default")
            globalAnnounceServers = arrayOf("default")
        })
    }

    private fun RestApi.setField(name: String, value: Any) =
        RestApi::class.java.getDeclaredField(name).apply { isAccessible = true }.set(this, value)

    private val screen = Class.forName("com.nutomic.syncthingandroid.settings.SettingsSyncthingOptionsScreenKt")

    private fun read(api: RestApi) = screen.getDeclaredMethod("getPreferences", RestApi::class.java)
        .apply { isAccessible = true }.invoke(null, api) as Preferences

    private fun change(api: RestApi, option: String, value: Any) {
        screen.getDeclaredMethod("setPreferences", RestApi::class.java, Preferences::class.java)
            .apply { isAccessible = true }.invoke(null, api, MapPreferences(read(api).asMap() + (option to value)))
    }

    @Test
    fun changingAnotherOption_doesNotOpenTheWebGuiToTheNetwork() {
        for (address in listOf("127.0.0.1:8384", "localhost:8384", "[::1]:9000", "192.168.1.5:8384", "0.0.0.0:8384")) {
            val api = api(address)
            change(api, "relaying", false)
            assertWithMessage(address).that(api.options.relaysEnabled).isFalse()
            assertWithMessage(address).that(api.gui.address).isEqualTo(address)
        }
    }

    @Test
    fun theRemoteAccessSwitch_stillSetsTheAddress() {
        val api = api("localhost:9000")
        assertThat(read(api).asMap()["web_gui_remote_access"]).isEqualTo(false)
        change(api, "web_gui_remote_access", true)
        assertThat(api.gui.address).isEqualTo("0.0.0.0:9000")
        change(api, "web_gui_remote_access", false)
        assertThat(api.gui.address).isEqualTo("127.0.0.1:9000")
    }

    private object NoNavigator : Navigator<SettingsRoute> {
        override fun navigateTo(route: SettingsRoute) = Unit
        override fun navigateBack() = Unit
        override fun navigateUp() = Unit
    }

    /** The options screen itself, connected to a service that runs with [api]. */
    private fun open(api: RestApi): ComponentActivity {
        val service = Robolectric.buildService(SyncthingService::class.java).get()
        ReflectionHelpers.setField(service, "mRestApi", api)
        ReflectionHelpers.setField(service, "mCurrentState", SyncthingService.State.ACTIVE)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val prefs = createPreferenceFlow(PreferenceManager.getDefaultSharedPreferences(activity), activity.lifecycleScope)
        activity.setContent {
            CompositionLocalProvider(
                LocalActivityScope provides activity.lifecycleScope,
                LocalSettingsNavigator provides NoNavigator,
                LocalSyncthingService provides service,
            ) {
                ProvidePreferenceLocals(flow = prefs) { SettingsSyncthingOptionsScreen() }
            }
        }
        settle()
        return activity
    }

    /** Runs composition and layout to their end. */
    private fun settle() {
        // Robolectric can drop the message or the frame that Compose's one dispatcher per process
        // waits for when it empties the main looper between tests. Without them nothing recomposes any
        // more. The dispatcher's frame callback does the work of both.
        val dispatcher = AndroidUiDispatcher.Main[ContinuationInterceptor]!!
        val callback = ReflectionHelpers.getField<Choreographer.FrameCallback>(dispatcher, "dispatchCallback")
        Handler(Looper.getMainLooper()).post { callback.doFrame(SystemClock.uptimeMillis() * 1_000_000) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    private fun nodes(window: Window): List<SemanticsNode> {
        fun roots(view: View): List<RootForTest> = when (view) {
            is RootForTest -> listOf(view)
            is ViewGroup -> (0 until view.childCount).flatMap { roots(view.getChildAt(it)) }
            else -> emptyList()
        }
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        return roots(window.decorView).flatMap { all(it.semanticsOwner.rootSemanticsNode) }
    }

    private fun click(window: Window, text: String) {
        nodes(window).first { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    /** Makes a change on the screen, then waits for its save: half a second later, in real time. */
    private fun FakeApi.savedAfter(change: () -> Unit) {
        val before = saves
        change()
        val end = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (saves == before && System.nanoTime() < end) {
            Thread.sleep(20)
            settle()
        }
        assertWithMessage("saves").that(saves).isEqualTo(before + 1)
    }

    private fun FakeApi.switch(screen: ComponentActivity, row: Int) =
        savedAfter { click(screen.window, screen.getString(row)) }

    private fun FakeApi.enterPort(screen: ComponentActivity, port: String) = savedAfter {
        click(screen.window, screen.getString(R.string.webui_tcp_port_title))
        val dialog = ShadowDialog.getLatestDialog().window!!
        nodes(dialog).firstNotNullOf { it.config.getOrNull(SemanticsActions.SetText) }
            .action!!.invoke(AnnotatedString(port))
        settle()
        click(dialog, screen.getString(android.R.string.ok))
    }

    /** What a change in the Web GUI does while the screen is open: the app loads the new config. */
    private fun RestApi.addressChangesTo(address: String) =
        editSettings(gui.apply { this.address = address }, options)

    @Test
    fun anAddressChangedWhileTheScreenIsOpen_isKept() {
        val api = api("0.0.0.0:8384")
        val screen = open(api)
        api.addressChangesTo("localhost:8384")

        val relaying = api.options.relaysEnabled
        api.switch(screen, R.string.enable_relaying)
        assertThat(api.options.relaysEnabled).isEqualTo(!relaying)
        assertThat(api.gui.address).isEqualTo("localhost:8384")

        api.switch(screen, R.string.enable_relaying)
        assertThat(api.options.relaysEnabled).isEqualTo(relaying)
        assertThat(api.gui.address).isEqualTo("localhost:8384")
    }

    @Test
    fun aNewPortOnly_doesNotOpenAnAddressChangedWhileTheScreenIsOpen() {
        val api = api("0.0.0.0:8384")
        val screen = open(api)
        api.addressChangesTo("localhost:8384")
        api.enterPort(screen, "9000")
        assertThat(api.gui.address).isEqualTo("localhost:9000")
    }

    @Test
    fun remoteAccessAndThePort_areSavedEachTimeTheyChange() {
        val api = api("127.0.0.1:8384")
        val screen = open(api)
        api.switch(screen, R.string.webui_remote_access_title)
        assertThat(api.gui.address).isEqualTo("0.0.0.0:8384")
        api.enterPort(screen, "9000")
        assertThat(api.gui.address).isEqualTo("0.0.0.0:9000")
        api.switch(screen, R.string.webui_remote_access_title)
        assertThat(api.gui.address).isEqualTo("127.0.0.1:9000")
        api.enterPort(screen, "8384")
        assertThat(api.gui.address).isEqualTo("127.0.0.1:8384")
    }
}
