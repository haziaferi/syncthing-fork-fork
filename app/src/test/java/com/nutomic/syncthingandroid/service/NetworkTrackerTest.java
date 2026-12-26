package com.nutomic.syncthingandroid.service;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.Context;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Looper;

import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.service.DeviceConditions.Transport;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowNetwork;
import org.robolectric.shadows.ShadowNetworkCapabilities;
import org.robolectric.shadows.ShadowNetworkInfo;
import org.robolectric.shadows.ShadowWifiInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class NetworkTrackerTest {

    private ConnectivityManager cm;
    private NetworkTracker tracker;
    private int notified;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        cm = context.getSystemService(ConnectivityManager.class);
        shadowOf(cm).clearAllNetworks();
        tracker = new NetworkTracker(context, () -> notified++);
    }

    @After
    public void tearDown() {
        tracker.stop();
    }

    private static NetworkCapabilities caps(int transport, int... capabilities) {
        NetworkCapabilities caps = ShadowNetworkCapabilities.newInstance();
        shadowOf(caps).addTransportType(transport);
        for (int c : capabilities) {
            shadowOf(caps).addCapability(c);
        }
        return caps;
    }

    /** Makes Android know the network, as it does before any callback. */
    @SuppressWarnings("deprecation")
    private void connected(Network network, int legacyType, NetworkCapabilities caps) {
        shadowOf(cm).addNetwork(network, ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                legacyType, 0, true, NetworkInfo.State.CONNECTED));
        shadowOf(cm).setNetworkCapabilities(network, caps);
    }

    /**
     * Makes the network of this legacy type the default one. Robolectric's getActiveNetwork()
     * returns the network whose id equals the active NetworkInfo's type, so tests that use this
     * give each network its legacy type as its id.
     */
    @SuppressWarnings("deprecation")
    private void makeActive(int legacyType) {
        shadowOf(cm).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                legacyType, 0, true, NetworkInfo.State.CONNECTED));
    }

    /** Connects a network whose id is its legacy type, see {@link #makeActive}. */
    private void connectedAs(int legacyType, NetworkCapabilities caps) {
        connected(ShadowNetwork.newInstance(legacyType), legacyType, caps);
    }

    /** A validated Wi-Fi, mobile data, and a VPN as the default network with these transports beneath it. */
    private void vpnOver(int... transports) {
        connectedAs(ConnectivityManager.TYPE_WIFI,
                caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        connectedAs(ConnectivityManager.TYPE_MOBILE,
                caps(NetworkCapabilities.TRANSPORT_CELLULAR, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        NetworkCapabilities vpn = caps(NetworkCapabilities.TRANSPORT_VPN, NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        for (int t : transports) {
            shadowOf(vpn).addTransportType(t);
        }
        connectedAs(ConnectivityManager.TYPE_VPN, vpn);
        makeActive(ConnectivityManager.TYPE_VPN);
    }

    /** The kinds of the networks the snapshot marks as the default one. */
    private List<Transport> defaultKinds() {
        List<Transport> kinds = new ArrayList<>();
        for (NetworkState n : tracker.snapshot()) {
            if (n.isDefault) {
                kinds.add(n.kind);
            }
        }
        return kinds;
    }

    /** What the run conditions see as the network that carries the traffic. */
    private Transport countedTransport() {
        DeviceConditions.Builder b = new DeviceConditions.Builder();
        NetworkSnapshot.fill(b, tracker.snapshot());
        return b.build().transport;
    }

    /** The callback for every network; the default-network one is left out. */
    private ConnectivityManager.NetworkCallback callback() {
        List<ConnectivityManager.NetworkCallback> callbacks = new ArrayList<>();
        for (ConnectivityManager.NetworkCallback c : shadowOf(cm).getNetworkCallbacks()) {
            if (!(c instanceof NetworkTracker.DefaultCallback)) {
                callbacks.add(c);
            }
        }
        assertThat(callbacks).hasSize(1);
        return callbacks.get(0);
    }

    private NetworkTracker.DefaultCallback defaultCallback() {
        for (ConnectivityManager.NetworkCallback c : shadowOf(cm).getNetworkCallbacks()) {
            if (c instanceof NetworkTracker.DefaultCallback) {
                return (NetworkTracker.DefaultCallback) c;
            }
        }
        throw new AssertionError("no default-network callback registered");
    }

    // SPEC:run-conditions:R05
    @Test
    public void kindOf_mapsTransports() {
        assertThat(NetworkTracker.kindOf(caps(NetworkCapabilities.TRANSPORT_WIFI))).isEqualTo(Transport.WIFI);
        assertThat(NetworkTracker.kindOf(caps(NetworkCapabilities.TRANSPORT_ETHERNET))).isEqualTo(Transport.ETHERNET);
        assertThat(NetworkTracker.kindOf(caps(NetworkCapabilities.TRANSPORT_CELLULAR))).isEqualTo(Transport.MOBILE);
        assertThat(NetworkTracker.kindOf(caps(NetworkCapabilities.TRANSPORT_BLUETOOTH))).isEqualTo(Transport.MOBILE);
        assertThat(NetworkTracker.kindOf(caps(NetworkCapabilities.TRANSPORT_LOWPAN))).isEqualTo(Transport.OTHER);
    }

    // SPEC:run-conditions:R03
    @Test
    public void start_registersEveryNetworkAndDefaultCallbacks_stopUnregisters() {
        tracker.start();
        tracker.start();
        assertThat(shadowOf(cm).getNetworkCallbacks()).hasSize(2);
        defaultCallback();
        tracker.stop();
        assertThat(shadowOf(cm).getNetworkCallbacks()).isEmpty();
        tracker.stop();
    }

    /**
     * Android can move the traffic from a Wi-Fi that stays connected and validated to mobile
     * data (a weak signal) with no network appearing and no capability changing. Which network
     * carries the traffic decides Wi-Fi (R07), so the switch alone must re-evaluate.
     */
    // SPEC:run-conditions:R03
    @Test
    public void defaultNetworkSwitch_alone_notifies() {
        tracker.start();
        shadowOf(Looper.getMainLooper()).idle();
        int before = notified;
        defaultCallback().onAvailable(ShadowNetwork.newInstance(5));
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(notified).isEqualTo(before + 1);
    }

    // SPEC:run-conditions:R05
    @Test
    public void snapshot_readsConnectedNetworks_skipsVpn() {
        connected(ShadowNetwork.newInstance(7), ConnectivityManager.TYPE_WIFI,
                caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        connected(ShadowNetwork.newInstance(8), ConnectivityManager.TYPE_VPN,
                caps(NetworkCapabilities.TRANSPORT_VPN));
        tracker.start();
        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).kind).isEqualTo(Transport.WIFI);
        assertThat(notified).isEqualTo(0);
    }

    // SPEC:run-conditions:R07 — the default network is the one Android names, not the first or
    // the best-looking one.
    @Test
    public void snapshot_marksTheActiveNetworkAsDefault() {
        connectedAs(ConnectivityManager.TYPE_WIFI,
                caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        connectedAs(ConnectivityManager.TYPE_MOBILE,
                caps(NetworkCapabilities.TRANSPORT_CELLULAR, NetworkCapabilities.NET_CAPABILITY_VALIDATED));

        makeActive(ConnectivityManager.TYPE_MOBILE);
        assertThat(defaultKinds()).containsExactly(Transport.MOBILE);
        assertThat(countedTransport()).isEqualTo(Transport.MOBILE);

        makeActive(ConnectivityManager.TYPE_WIFI);
        assertThat(defaultKinds()).containsExactly(Transport.WIFI);
        assertThat(countedTransport()).isEqualTo(Transport.WIFI);
    }

    // SPEC:run-conditions:R07 — with a VPN, the physical network it runs over counts: mobile data
    // carries the traffic although a validated Wi-Fi is connected.
    @Test
    public void vpnOverMobileData_besideAValidatedWifi_countsAsMobileData() {
        vpnOver(NetworkCapabilities.TRANSPORT_CELLULAR);
        assertThat(defaultKinds()).containsExactly(Transport.MOBILE);
        assertThat(countedTransport()).isEqualTo(Transport.MOBILE);
    }

    // SPEC:run-conditions:R07
    @Test
    public void vpnOverWifi_marksTheWifi() {
        vpnOver(NetworkCapabilities.TRANSPORT_WIFI);
        assertThat(defaultKinds()).containsExactly(Transport.WIFI);
        assertThat(countedTransport()).isEqualTo(Transport.WIFI);
    }

    // SPEC:run-conditions:R07 — a VPN that shows no transport beneath it, or several kinds, names
    // no network: the order in NetworkSnapshot decides, as before.
    @Test
    public void vpnThatNamesNoSingleKind_leavesTheOrderToDecide() {
        vpnOver();
        assertThat(defaultKinds()).isEmpty();
        assertThat(countedTransport()).isEqualTo(Transport.WIFI);

        vpnOver(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_CELLULAR);
        assertThat(defaultKinds()).isEmpty();
        assertThat(countedTransport()).isEqualTo(Transport.WIFI);
    }

    // SPEC:run-conditions:R07 — the VPN's transport names a network that is gone.
    @Test
    public void vpnOverANetworkNoLongerConnected_leavesTheOrderToDecide() {
        vpnOver(NetworkCapabilities.TRANSPORT_CELLULAR);
        shadowOf(cm).removeNetwork(ShadowNetwork.newInstance(ConnectivityManager.TYPE_MOBILE));
        assertThat(defaultKinds()).isEmpty();
        assertThat(countedTransport()).isEqualTo(Transport.WIFI);
    }

    // SPEC:run-conditions:R07 — a Wi-Fi that carries the traffic counts, validated or not, also
    // beneath a VPN and beside mobile data with internet.
    @Test
    public void vpnOverWifiWithoutInternet_besideMobileData_countsAsWifi() {
        vpnOver(NetworkCapabilities.TRANSPORT_WIFI);
        shadowOf(cm).setNetworkCapabilities(ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI),
                caps(NetworkCapabilities.TRANSPORT_WIFI));
        assertThat(defaultKinds()).containsExactly(Transport.WIFI);
        assertThat(countedTransport()).isEqualTo(Transport.WIFI);
    }

    // SPEC:run-conditions:R08 — of two Wi-Fi networks a VPN can run over, the validated one counts.
    @Test
    public void vpnOverWifi_withTwoWifi_marksTheValidatedOne() {
        vpnOver(NetworkCapabilities.TRANSPORT_WIFI);
        // The validated one is neither the first nor the last Android lists.
        shadowOf(cm).setNetworkCapabilities(ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI),
                caps(NetworkCapabilities.TRANSPORT_WIFI));
        connected(ShadowNetwork.newInstance(2), ConnectivityManager.TYPE_WIFI,
                caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        connected(ShadowNetwork.newInstance(3), ConnectivityManager.TYPE_WIFI, caps(NetworkCapabilities.TRANSPORT_WIFI));
        int marked = 0;
        for (NetworkState n : tracker.snapshot()) {
            if (n.isDefault) {
                marked++;
                assertThat(n.validated).isTrue();
            }
        }
        assertThat(marked).isEqualTo(1);
    }

    // SPEC:run-conditions:R03
    @Test
    public void capabilitiesChanged_notifies_snapshotReadsNetwork() {
        tracker.start();
        Network wifi = ShadowNetwork.newInstance(1);
        NetworkCapabilities wifiCaps = caps(NetworkCapabilities.TRANSPORT_WIFI,
                NetworkCapabilities.NET_CAPABILITY_VALIDATED, NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
                NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING);
        connected(wifi, ConnectivityManager.TYPE_WIFI, wifiCaps);
        callback().onCapabilitiesChanged(wifi, wifiCaps);
        shadowOf(Looper.getMainLooper()).idle();

        assertThat(notified).isEqualTo(1);
        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        NetworkState state = snapshot.get(0);
        assertThat(state.kind).isEqualTo(Transport.WIFI);
        assertThat(state.validated).isTrue();
        assertThat(state.metered).isFalse();
        assertThat(state.roaming).isFalse();
    }

    // SPEC:run-conditions:R03 — a Wi-Fi connect fires several callbacks in a row; the listener,
    // which reads the networks afresh, is told once.
    @Test
    public void callbackBurst_notifiesOnce() {
        tracker.start();
        shadowOf(Looper.getMainLooper()).idle();
        int before = notified;
        Network wifi = ShadowNetwork.newInstance(3);
        NetworkCapabilities wifiCaps = caps(NetworkCapabilities.TRANSPORT_WIFI);
        connected(wifi, ConnectivityManager.TYPE_WIFI, wifiCaps);
        callback().onCapabilitiesChanged(wifi, wifiCaps);
        callback().onCapabilitiesChanged(wifi, caps(NetworkCapabilities.TRANSPORT_WIFI,
                NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        defaultCallback().onAvailable(wifi);
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(notified).isEqualTo(before + 1);
    }

    @Test
    public void lost_notifies_snapshotDropsNetwork() {
        tracker.start();
        Network mobile = ShadowNetwork.newInstance(2);
        connected(mobile, ConnectivityManager.TYPE_MOBILE, caps(NetworkCapabilities.TRANSPORT_CELLULAR));
        callback().onCapabilitiesChanged(mobile, caps(NetworkCapabilities.TRANSPORT_CELLULAR));
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(tracker.snapshot()).hasSize(1);
        assertThat(tracker.snapshot().get(0).metered).isTrue();
        assertThat(tracker.snapshot().get(0).roaming).isTrue();

        shadowOf(cm).removeNetwork(mobile);
        callback().onLost(mobile);
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(tracker.snapshot()).isEmpty();
        assertThat(notified).isEqualTo(2);
    }

    // SPEC:run-conditions:R03
    @Test
    public void lostBeforeAndroidDropsIt_snapshotSkipsIt() {
        // Seen on a OnePlus LE2123 (Android 14): onLost arrives while getAllNetworks() still
        // lists the network being torn down, and no later callback follows.
        tracker.start();
        Network wifi = ShadowNetwork.newInstance(5);
        NetworkCapabilities wifiCaps = caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        connected(wifi, ConnectivityManager.TYPE_WIFI, wifiCaps);
        callback().onCapabilitiesChanged(wifi, wifiCaps);
        callback().onLost(wifi);
        assertThat(tracker.snapshot()).isEmpty();
    }

    // SPEC:run-conditions:R04
    @Test
    public void snapshot_dropsNetworkAfterMissedLost() {
        tracker.start();
        Network wifi = ShadowNetwork.newInstance(3);
        NetworkCapabilities wifiCaps = caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        connected(wifi, ConnectivityManager.TYPE_WIFI, wifiCaps);
        callback().onCapabilitiesChanged(wifi, wifiCaps);
        // Android drops the Wi-Fi, but onLost never arrives.
        shadowOf(cm).removeNetwork(wifi);
        assertThat(tracker.snapshot()).isEmpty();
    }

    // SPEC:run-conditions:R08
    @Test
    public void snapshot_takesMeteredFromAndroidNow() {
        tracker.start();
        Network wifi = ShadowNetwork.newInstance(4);
        NetworkCapabilities unmetered = caps(NetworkCapabilities.TRANSPORT_WIFI,
                NetworkCapabilities.NET_CAPABILITY_VALIDATED, NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        connected(wifi, ConnectivityManager.TYPE_WIFI, unmetered);
        callback().onCapabilitiesChanged(wifi, unmetered);
        // The user marks the Wi-Fi metered; the callback for it is missed.
        shadowOf(cm).setNetworkCapabilities(wifi,
                caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        assertThat(tracker.snapshot().get(0).metered).isTrue();
    }

    private static NetworkCapabilities namedWifi(String ssid) {
        NetworkCapabilities caps = caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        WifiInfo info = ShadowWifiInfo.newInstance();
        shadowOf(info).setSSID(ssid);
        shadowOf(caps).setTransportInfo(info);
        return caps;
    }

    // SPEC:run-conditions:R08 — a network's first callback can land before Android lists it;
    // a snapshot taken then must not drop the Wi-Fi name the callback carried.
    @Test
    public void callbackBeforeAndroidListsTheNetwork_keepsItsWifiName() {
        tracker.start();
        Network wifi = ShadowNetwork.newInstance(6);
        callback().onCapabilitiesChanged(wifi, namedWifi("Home"));
        assertThat(tracker.snapshot()).isEmpty();

        // From API 31 Android's own capabilities carry no Wi-Fi name.
        connected(wifi, ConnectivityManager.TYPE_WIFI,
                caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).wifiSsid).isEqualTo("\"Home\"");
    }

    private static void location(boolean allowed, boolean on) {
        Application app = ApplicationProvider.getApplicationContext();
        if (allowed) {
            shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        } else {
            shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        shadowOf(app.getSystemService(LocationManager.class)).setLocationEnabled(on);
    }

    /** A connected Wi-Fi whose name Android hid from the callback. */
    private Network wifiWithHiddenName() {
        Network wifi = ShadowNetwork.newInstance(9);
        NetworkCapabilities caps = caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        shadowOf(caps).setTransportInfo(ShadowWifiInfo.newInstance());
        connected(wifi, ConnectivityManager.TYPE_WIFI, caps);
        callback().onCapabilitiesChanged(wifi, caps);
        assertThat(tracker.snapshot().get(0).wifiSsid).isEqualTo(WifiManager.UNKNOWN_SSID);
        return wifi;
    }

    // SPEC:run-conditions:R08 — from API 31 Android tells the name only to a callback, and tells it
    // nothing new when location is allowed or turned on: a new callback has to ask.
    @Test
    public void hiddenWifiName_isAskedAgainOnceLocationIsAllowedAndOn() {
        location(false, true);
        tracker.start();
        Network wifi = wifiWithHiddenName();
        ConnectivityManager.NetworkCallback first = callback();

        tracker.refreshHiddenWifiName();
        assertThat(callback()).isSameInstanceAs(first);
        location(true, false);
        tracker.refreshHiddenWifiName();
        assertThat(callback()).isSameInstanceAs(first);

        location(true, true);
        tracker.refreshHiddenWifiName();
        // Exactly one callback is registered, a new one.
        ConnectivityManager.NetworkCallback second = callback();
        assertThat(second).isNotSameInstanceAs(first);
        assertThat(tracker.snapshot()).hasSize(1);

        // Android tells a new callback every connected network at once.
        second.onAvailable(wifi);
        second.onCapabilitiesChanged(wifi, namedWifi("Home"));
        assertThat(tracker.snapshot().get(0).wifiSsid).isEqualTo("\"Home\"");

        // The name is known: nothing to ask.
        tracker.refreshHiddenWifiName();
        assertThat(callback()).isSameInstanceAs(second);
    }

    // SPEC:run-conditions:R03 — a network lost before the callback is replaced stays lost while
    // Android still lists it.
    @Test
    public void askingAgainForTheName_keepsLostNetworksLost() {
        location(true, true);
        tracker.start();
        wifiWithHiddenName();
        Network mobile = ShadowNetwork.newInstance(10);
        connected(mobile, ConnectivityManager.TYPE_MOBILE, caps(NetworkCapabilities.TRANSPORT_CELLULAR));
        callback().onLost(mobile);

        ConnectivityManager.NetworkCallback first = callback();
        tracker.refreshHiddenWifiName();
        assertThat(callback()).isNotSameInstanceAs(first);
        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).kind).isEqualTo(Transport.WIFI);
    }

    // A tracker that is stopped, or was never started, registers nothing.
    @Test
    public void askingAgainForTheName_whenStopped_registersNothing() {
        location(true, true);
        tracker.refreshHiddenWifiName();
        assertThat(shadowOf(cm).getNetworkCallbacks()).isEmpty();
        tracker.start();
        wifiWithHiddenName();
        tracker.stop();
        tracker.refreshHiddenWifiName();
        assertThat(shadowOf(cm).getNetworkCallbacks()).isEmpty();
    }

    // SPEC:run-conditions:R04 — the name cache still forgets a network whose onLost was missed.
    @Test
    public void networkMissingFromTwoSnapshots_isForgotten() {
        tracker.start();
        Network wifi = ShadowNetwork.newInstance(7);
        callback().onCapabilitiesChanged(wifi, namedWifi("Home"));
        tracker.snapshot();
        tracker.snapshot();

        connected(wifi, ConnectivityManager.TYPE_WIFI,
                caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        assertThat(tracker.snapshot().get(0).wifiSsid).isNull();
    }

    // SPEC:run-conditions:R03 — a network that stopped matching and matches again counts again,
    // even when no onCapabilitiesChanged follows (before API 26).
    @Test
    public void availableAgainAfterLost_isCountedAgain() {
        tracker.start();
        Network wifi = ShadowNetwork.newInstance(8);
        NetworkCapabilities wifiCaps = caps(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        connected(wifi, ConnectivityManager.TYPE_WIFI, wifiCaps);
        callback().onCapabilitiesChanged(wifi, wifiCaps);
        callback().onLost(wifi);
        assertThat(tracker.snapshot()).isEmpty();

        callback().onAvailable(wifi);
        assertThat(tracker.snapshot()).hasSize(1);
    }
}
