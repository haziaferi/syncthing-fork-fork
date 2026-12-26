package com.nutomic.syncthingandroid.settings

import com.google.common.net.InetAddresses
import com.nutomic.syncthingandroid.model.Gui
import com.nutomic.syncthingandroid.service.Constants

private const val BIND_ALL = "0.0.0.0"
private const val BIND_LOCALHOST = "127.0.0.1"

internal fun webGuiPort(gui: Gui): Int = gui.bindPort.toIntOrNull() ?: Constants.DEFAULT_WEBGUI_TCP_PORT

/** Whether other devices can reach the Web GUI. The same test as Syncthing's addressIsLocalhost. */
internal fun webGuiAllowsRemote(gui: Gui): Boolean {
    val host = gui.bindAddress.removeSurrounding("[", "]").lowercase()
    val loopback = host == "localhost" || host == "localhost." || host.endsWith(".localhost") ||
            (InetAddresses.isInetAddress(host) && InetAddresses.forString(host).isLoopbackAddress)
    return !loopback
}

/**
 * The listen address for the values on the options screen. The screen saves every option when one of
 * them changes, so an address the user set in the Web GUI stays as it is until remote access or the
 * port changes.
 */
internal fun webGuiAddress(gui: Gui, remoteAccess: Boolean, port: Int): String? {
    val sameAccess = remoteAccess == webGuiAllowsRemote(gui)
    if (sameAccess && port == webGuiPort(gui)) {
        return gui.address
    }
    val host = when {
        sameAccess -> gui.bindAddress
        remoteAccess -> BIND_ALL
        else -> BIND_LOCALHOST
    }
    return "$host:$port"
}
