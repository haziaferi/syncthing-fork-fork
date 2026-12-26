package com.nutomic.syncthingandroid.settings

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.model.Gui
import org.junit.Test

/**
 * The options screen sends every option back when one of them changes. The Web GUI address the user
 * set must survive that, and nothing but the "Web UI remote access" switch may open it to the network.
 */
class WebGuiAddressTest {

    private fun gui(address: String?) = Gui().apply { this.address = address }

    /** What the screen does when the user changes some other option. */
    private fun saved(address: String?): String? {
        val gui = gui(address)
        return webGuiAddress(gui, webGuiAllowsRemote(gui), webGuiPort(gui))
    }

    @Test
    fun loopbackAddresses_areNotRemoteAccess() {
        for (address in listOf("127.0.0.1:8384", "localhost:8384", "LocalHost:8384", "gui.localhost:8384",
            "127.0.0.2:8384", "[::1]:8384")) {
            assertWithMessage(address).that(webGuiAllowsRemote(gui(address))).isFalse()
        }
    }

    @Test
    fun otherAddresses_areRemoteAccess() {
        for (address in listOf("0.0.0.0:8384", "[::]:8384", ":8384", "192.168.1.5:8384", "example.com:8384",
            "localhost.example.com:8384", "")) {
            assertWithMessage(address).that(webGuiAllowsRemote(gui(address))).isTrue()
        }
    }

    @Test
    fun port_isReadFromEveryAddressForm() {
        for (address in listOf("127.0.0.1:9000", "localhost:9000", "[::1]:9000", ":9000")) {
            assertWithMessage(address).that(webGuiPort(gui(address))).isEqualTo(9000)
        }
        assertThat(webGuiPort(gui("localhost"))).isEqualTo(8384)
        assertThat(webGuiPort(gui("[::1]"))).isEqualTo(8384)
        assertThat(webGuiPort(gui(null))).isEqualTo(8384)
    }

    @Test
    fun changingAnotherOption_keepsTheAddress() {
        for (address in listOf("127.0.0.1:8384", "localhost:8384", "localhost:9000", "localhost", "[::1]:9000",
            "0.0.0.0:8384", ":9000", "192.168.1.5:8384", "/run/syncthing.sock")) {
            assertWithMessage(address).that(saved(address)).isEqualTo(address)
        }
    }

    @Test
    fun switchingRemoteAccess_setsTheAddress() {
        assertThat(webGuiAddress(gui("127.0.0.1:8384"), true, 8384)).isEqualTo("0.0.0.0:8384")
        assertThat(webGuiAddress(gui("localhost:9000"), true, 9000)).isEqualTo("0.0.0.0:9000")
        assertThat(webGuiAddress(gui("0.0.0.0:8384"), false, 8384)).isEqualTo("127.0.0.1:8384")
        assertThat(webGuiAddress(gui("192.168.1.5:9000"), false, 9000)).isEqualTo("127.0.0.1:9000")
    }

    @Test
    fun changingThePort_keepsTheHost() {
        assertThat(webGuiAddress(gui("127.0.0.1:8384"), false, 9000)).isEqualTo("127.0.0.1:9000")
        assertThat(webGuiAddress(gui("localhost:8384"), false, 9000)).isEqualTo("localhost:9000")
        assertThat(webGuiAddress(gui("localhost"), false, 9000)).isEqualTo("localhost:9000")
        assertThat(webGuiAddress(gui("[::1]:8384"), false, 9000)).isEqualTo("[::1]:9000")
        assertThat(webGuiAddress(gui("0.0.0.0:8384"), true, 9000)).isEqualTo("0.0.0.0:9000")
        assertThat(webGuiAddress(gui("192.168.1.5:8384"), true, 9000)).isEqualTo("192.168.1.5:9000")
    }
}
