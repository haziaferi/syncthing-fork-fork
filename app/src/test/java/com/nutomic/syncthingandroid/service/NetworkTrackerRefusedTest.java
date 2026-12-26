package com.nutomic.syncthingandroid.service;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.service.DeviceConditions.Transport;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowConnectivityManager;
import org.robolectric.shadows.ShadowNetwork;
import org.robolectric.shadows.ShadowNetworkCapabilities;
import org.robolectric.shadows.ShadowNetworkInfo;
import org.robolectric.shadows.ShadowWifiInfo;

import java.util.List;

/**
 * Android refuses to answer about networks. Android 11 can throw "Package android does not belong
 * to ..." from getNetworkCapabilities() and from the callback's registration. That neither crashes
 * the app nor reads as flight mode (spec R05).
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = {24, 30},
        shadows = NetworkTrackerRefusedTest.RefusingConnectivityManager.class)
public class NetworkTrackerRefusedTest {

    /** Throws from the calls a test names. */
    @Implements(ConnectivityManager.class)
    public static class RefusingConnectivityManager extends ShadowConnectivityManager {
        static boolean refuseAllNetworks;
        static boolean refuseCapabilities;
        static boolean refuseActiveNetwork;
        static boolean refuseNetworkInfo;
        static boolean activeMetered;

        private static void check(boolean refuse) {
            if (refuse) {
                throw new SecurityException("Package android does not belong to 10123");
            }
        }

        @Implementation
        @Override
        protected Network[] getAllNetworks() {
            check(refuseAllNetworks);
            return super.getAllNetworks();
        }

        @Implementation
        @Override
        protected NetworkCapabilities getNetworkCapabilities(Network network) {
            check(refuseCapabilities);
            return super.getNetworkCapabilities(network);
        }

        @Implementation
        @Override
        protected Network getActiveNetwork() {
            check(refuseActiveNetwork);
            return super.getActiveNetwork();
        }

        @Implementation
        @Override
        protected NetworkInfo getNetworkInfo(Network network) {
            check(refuseNetworkInfo);
            return super.getNetworkInfo(network);
        }

        @Implementation
        @Override
        protected boolean isActiveNetworkMetered() {
            return activeMetered;
        }
    }

    private Context context;
    private ConnectivityManager cm;
    private NetworkTracker tracker;

    @Before
    public void setUp() {
        RefusingConnectivityManager.refuseAllNetworks = false;
        RefusingConnectivityManager.refuseCapabilities = false;
        RefusingConnectivityManager.refuseActiveNetwork = false;
        RefusingConnectivityManager.refuseNetworkInfo = false;
        RefusingConnectivityManager.activeMetered = false;
        context = ApplicationProvider.getApplicationContext();
        cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        shadowOf(cm).clearAllNetworks();
        // Not started: on the phones that refuse the capabilities, no callback is registered.
        tracker = new NetworkTracker(context, () -> { });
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

    /** The network's id is its legacy type: that is how Robolectric's getActiveNetwork() finds it. */
    @SuppressWarnings("deprecation")
    private Network connected(int legacyType, NetworkCapabilities caps) {
        Network network = ShadowNetwork.newInstance(legacyType);
        shadowOf(cm).addNetwork(network, ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                legacyType, 0, true, NetworkInfo.State.CONNECTED));
        shadowOf(cm).setNetworkCapabilities(network, caps);
        return network;
    }

    @SuppressWarnings("deprecation")
    private void makeActive(int legacyType) {
        shadowOf(cm).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                legacyType, 0, true, NetworkInfo.State.CONNECTED));
    }

    private Network wifi() {
        return connected(ConnectivityManager.TYPE_WIFI, caps(NetworkCapabilities.TRANSPORT_WIFI,
                NetworkCapabilities.NET_CAPABILITY_VALIDATED, NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
    }

    // SPEC:run-conditions:R05
    @Test
    @SuppressWarnings("deprecation")
    public void capabilitiesRefused_wifiStillCounts() {
        wifi();
        makeActive(ConnectivityManager.TYPE_WIFI);
        WifiInfo wifiInfo = ShadowWifiInfo.newInstance();
        shadowOf(wifiInfo).setSSID("Home");
        WifiManager wifiManager = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        shadowOf(wifiManager).setConnectionInfo(wifiInfo);
        RefusingConnectivityManager.refuseCapabilities = true;

        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).kind).isEqualTo(Transport.WIFI);
        assertThat(snapshot.get(0).isDefault).isTrue();
        assertThat(snapshot.get(0).metered).isFalse();
        assertThat(snapshot.get(0).wifiSsid).isEqualTo("\"Home\"");

        RefusingConnectivityManager.activeMetered = true;
        assertThat(tracker.snapshot().get(0).metered).isTrue();
    }

    // SPEC:run-conditions:R05 — mobile data is still mobile data, not flight mode, so "run without
    // a network" does not start Syncthing over it; the VPN is still left out.
    @Test
    public void capabilitiesRefused_mobileDataUnderAVpn_isNotFlightMode() {
        connected(ConnectivityManager.TYPE_MOBILE, caps(NetworkCapabilities.TRANSPORT_CELLULAR));
        connected(ConnectivityManager.TYPE_VPN, caps(NetworkCapabilities.TRANSPORT_VPN));
        makeActive(ConnectivityManager.TYPE_VPN);
        RefusingConnectivityManager.refuseCapabilities = true;

        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).kind).isEqualTo(Transport.MOBILE);
        // The default network is the VPN, so nothing says this one is unmetered.
        assertThat(snapshot.get(0).metered).isTrue();
    }

    // SPEC:run-conditions:R05 — what the callback delivered says more than NetworkInfo.
    @Test
    public void capabilitiesRefused_usesTheCallbacksOwn() {
        tracker.start();
        Network wifi = wifi();
        for (ConnectivityManager.NetworkCallback c : shadowOf(cm).getNetworkCallbacks()) {
            if (!(c instanceof NetworkTracker.DefaultCallback)) {
                c.onCapabilitiesChanged(wifi, cm.getNetworkCapabilities(wifi));
            }
        }
        RefusingConnectivityManager.refuseCapabilities = true;
        RefusingConnectivityManager.refuseNetworkInfo = true;

        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).validated).isTrue();
        assertThat(snapshot.get(0).metered).isFalse();
    }

    /** Whether Syncthing runs when the user allows it without a network, and on none. */
    private boolean runsWithoutANetwork() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().clear()
                .putBoolean(Constants.PREF_RUN_ON_WIFI, false)
                .putBoolean(Constants.PREF_RUN_IN_FLIGHT_MODE, true)
                .commit();
        DeviceConditions.Builder b = new DeviceConditions.Builder();
        NetworkSnapshot.fill(b, tracker.snapshot());
        return RunConditionEvaluator.decide(prefs, b.build(), 0, true).shouldRun;
    }

    // SPEC:run-conditions:R07 — flight mode means no physical network is connected. One that
    // Android lists but says nothing about is connected, and may be mobile data.
    @Test
    public void everythingRefused_isNotFlightMode() {
        assertThat(runsWithoutANetwork()).isTrue();

        connected(ConnectivityManager.TYPE_MOBILE, caps(NetworkCapabilities.TRANSPORT_CELLULAR));
        makeActive(ConnectivityManager.TYPE_MOBILE);
        RefusingConnectivityManager.refuseCapabilities = true;
        RefusingConnectivityManager.refuseNetworkInfo = true;
        assertThat(runsWithoutANetwork()).isFalse();
        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).kind).isEqualTo(Transport.OTHER);
    }

    // SPEC:run-conditions:R07 — a refused list of networks does not mean there is none.
    @Test
    public void networkListRefused_isNotFlightMode() {
        connected(ConnectivityManager.TYPE_MOBILE, caps(NetworkCapabilities.TRANSPORT_CELLULAR));
        makeActive(ConnectivityManager.TYPE_MOBILE);
        RefusingConnectivityManager.refuseAllNetworks = true;
        assertThat(runsWithoutANetwork()).isFalse();
    }

    // SPEC:run-conditions:R05 — a network Android has nothing on any more is gone, not unknown.
    @Test
    public void capabilitiesRefused_networkGone_isLeftOut() {
        shadowOf(cm).addNetwork(ShadowNetwork.newInstance(9), null);
        RefusingConnectivityManager.refuseCapabilities = true;
        assertThat(tracker.snapshot()).isEmpty();
    }

    // SPEC:run-conditions:R05
    @Test
    public void activeNetworkRefused_marksNoDefault() {
        wifi();
        makeActive(ConnectivityManager.TYPE_WIFI);
        RefusingConnectivityManager.refuseActiveNetwork = true;

        List<NetworkState> snapshot = tracker.snapshot();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).isDefault).isFalse();
        assertThat(snapshot.get(0).validated).isTrue();
    }

    // SPEC:run-conditions:R08 — below API 28 roaming comes from NetworkInfo; unknown is roaming.
    @Test
    @Config(sdk = 24)
    public void networkInfoRefused_countsAsRoaming() {
        connected(ConnectivityManager.TYPE_MOBILE, caps(NetworkCapabilities.TRANSPORT_CELLULAR));
        RefusingConnectivityManager.refuseNetworkInfo = true;
        assertThat(tracker.snapshot().get(0).roaming).isTrue();
    }
}
