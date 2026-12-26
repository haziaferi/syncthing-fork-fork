package com.nutomic.syncthingandroid.settings

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.model.Device
import com.nutomic.syncthingandroid.model.Gui
import com.nutomic.syncthingandroid.model.Options
import com.nutomic.syncthingandroid.service.RestApi
import me.zhanghai.compose.preference.MapPreferences
import me.zhanghai.compose.preference.Preferences
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.URL

/**
 * What the options screen reads from Syncthing's config and writes back when one option changes.
 * [WebGuiAddressTest] covers the address on its own; this checks that the screen uses it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class SyncthingOptionsSaveTest {

    /** A config in memory: nothing is sent, because Volley cannot load in a unit test. */
    private class FakeApi : RestApi(ApplicationProvider.getApplicationContext(), URL("https://127.0.0.1:8384"),
        "key", {}, {}) {
        override fun getLocalDevice() = Device().apply { name = "phone" }
        override fun updateDevice(newDevice: Device) = Unit
    }

    private fun api(address: String): RestApi = FakeApi().apply {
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
}
