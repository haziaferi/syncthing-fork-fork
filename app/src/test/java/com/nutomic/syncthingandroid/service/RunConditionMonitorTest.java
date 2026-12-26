package com.nutomic.syncthingandroid.service;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.os.Looper;
import android.os.PowerManager;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.runstate.RunReasons;
import com.nutomic.syncthingandroid.runstate.RunState;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowNetwork;
import org.robolectric.shadows.ShadowNetworkCapabilities;
import org.robolectric.shadows.ShadowNetworkInfo;
import org.robolectric.shadows.ShadowWifiInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class RunConditionMonitorTest {

    private static final Network WIFI = ShadowNetwork.newInstance(11);
    private static final Network MOBILE = ShadowNetwork.newInstance(12);

    private Context context;
    private SharedPreferences prefs;
    private ConnectivityManager cm;
    private final List<Boolean> decisions = new ArrayList<>();
    private RunConditionMonitor monitor;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().clear().commit();
        cm = context.getSystemService(ConnectivityManager.class);
        shadowOf(cm).clearAllNetworks();
        monitor = new RunConditionMonitor(context, prefs, decisions::add, m -> { });
        idle();
    }

    @After
    public void tearDown() {
        monitor.shutdown();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static void idleFor(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS);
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

    /** Connects a network the way a device does: Android knows it, then the callback reports it. */
    @SuppressWarnings("deprecation")
    private void up(Network network, int transport, int legacyType, int... capabilities) {
        NetworkCapabilities caps = ShadowNetworkCapabilities.newInstance();
        shadowOf(caps).addTransportType(transport);
        for (int c : capabilities) {
            shadowOf(caps).addCapability(c);
        }
        shadowOf(cm).addNetwork(network, ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                legacyType, 0, true, NetworkInfo.State.CONNECTED));
        shadowOf(cm).setNetworkCapabilities(network, caps);
        callback().onCapabilitiesChanged(network, caps);
        idle();
    }

    private void wifiUp() {
        up(WIFI, NetworkCapabilities.TRANSPORT_WIFI, ConnectivityManager.TYPE_WIFI,
                NetworkCapabilities.NET_CAPABILITY_VALIDATED, NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
                NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING);
    }

    private void mobileUp() {
        up(MOBILE, NetworkCapabilities.TRANSPORT_CELLULAR, ConnectivityManager.TYPE_MOBILE,
                NetworkCapabilities.NET_CAPABILITY_VALIDATED, NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING);
    }

    private void wifiLost() {
        shadowOf(cm).removeNetwork(WIFI);
        callback().onLost(WIFI);
        idle();
    }

    private void powerSave(boolean on) {
        shadowOf(context.getSystemService(PowerManager.class)).setIsPowerSaveMode(on);
        monitor.updateShouldRunDecision();
        idle();
    }

    private void forceStopSilently() {
        prefs.edit().putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_STOP).commit();
    }

    // SPEC:run-conditions:R03
    @Test
    public void wifiAppears_decisionTurnsTrue() {
        assertThat(decisions).isEmpty();
        wifiUp();
        assertThat(decisions).containsExactly(true);
    }

    // SPEC:run-conditions:R03
    @Test
    public void shutdown_unregistersCallback() {
        wifiUp();
        monitor.shutdown();
        assertThat(shadowOf(cm).getNetworkCallbacks()).isEmpty();
        forceStopSilently();
        idleFor(TimeUnit.MINUTES.toMillis(20));
        assertThat(decisions).containsExactly(true);
    }

    // SPEC:run-conditions:R04
    @Test
    public void recheck_after15Minutes() {
        wifiUp();
        forceStopSilently();
        idleFor(TimeUnit.MINUTES.toMillis(14));
        assertThat(decisions).containsExactly(true);
        idleFor(TimeUnit.MINUTES.toMillis(1));
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R04
    @Test
    public void screenOn_rechecks() {
        wifiUp();
        forceStopSilently();
        context.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        idle();
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R09
    @Test
    public void wifiDrop5s_keepsRunning() {
        wifiUp();
        wifiLost();
        idleFor(5_000);
        wifiUp();
        idleFor(30_000);
        assertThat(decisions).containsExactly(true);
    }

    // SPEC:run-conditions:R09
    @Test
    public void wifiDrop11s_stops() {
        wifiUp();
        wifiLost();
        idleFor(9_000);
        assertThat(decisions).containsExactly(true);
        idleFor(2_000);
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R09
    @Test
    public void forceStop_actsAtOnce() {
        wifiUp();
        forceStopSilently();
        monitor.updateShouldRunDecision();
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R09
    @Test
    public void objectConditions_heldDuringShortDrop() {
        String folder = Constants.PREF_OBJECT_PREFIX_FOLDER + "abc";
        wifiUp();
        assertThat(monitor.checkObjectSyncConditions(folder)).isTrue();
        wifiLost();
        assertThat(monitor.checkObjectSyncConditions(folder)).isTrue();
        idleFor(11_000);
        assertThat(monitor.checkObjectSyncConditions(folder)).isFalse();
    }

    // SPEC:run-conditions:R09
    @Test
    public void objectHold_notCarriedOverAStop() {
        // App runs on Wi-Fi or mobile data; the folder on Wi-Fi only.
        prefs.edit().putBoolean(Constants.PREF_RUN_ON_MOBILE_DATA, true).commit();
        String folder = Constants.PREF_OBJECT_PREFIX_FOLDER + "abc";
        wifiUp();
        assertThat(monitor.checkObjectSyncConditions(folder)).isTrue();

        powerSave(true);
        idleFor(11_000);
        assertThat(decisions).containsExactly(true, false).inOrder();

        wifiLost();
        mobileUp();
        powerSave(false);
        assertThat(decisions).containsExactly(true, false, true).inOrder();
        assertThat(monitor.checkObjectSyncConditions(folder)).isFalse();
    }

    // SPEC:run-conditions:R09
    @Test
    public void timeWindowEnd_stopsAtOnce() {
        wifiUp();
        prefs.edit()
                .putBoolean(Constants.PREF_RUN_ON_TIME_SCHEDULE, true)
                .putLong(Constants.PREF_LAST_RUN_TIME, android.os.SystemClock.elapsedRealtime())
                .commit();
        Intent windowEnd = new Intent(RunConditionMonitor.ACTION_SYNC_TRIGGER_FIRED)
                .putExtra(RunConditionMonitor.EXTRA_BEGIN_ACTIVE_TIME_WINDOW, false);
        androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(context).sendBroadcast(windowEnd);
        idle();
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    /**
     * A VPN as the default network, listing the transport it runs over too, as on the A6013
     * (Android 11). Metered, unlike the Wi-Fi of {@link #wifiUp}. Its id is its legacy type:
     * that is how Robolectric's getActiveNetwork() finds it.
     */
    @SuppressWarnings("deprecation")
    private void vpnOver(int transport) {
        Network vpn = ShadowNetwork.newInstance(ConnectivityManager.TYPE_VPN);
        NetworkCapabilities vpnCaps = ShadowNetworkCapabilities.newInstance();
        shadowOf(vpnCaps).addTransportType(NetworkCapabilities.TRANSPORT_VPN);
        shadowOf(vpnCaps).addTransportType(transport);
        shadowOf(vpnCaps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        NetworkInfo info = ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                ConnectivityManager.TYPE_VPN, 0, true, NetworkInfo.State.CONNECTED);
        shadowOf(cm).setActiveNetworkInfo(info);
        shadowOf(cm).addNetwork(vpn, info);
        shadowOf(cm).setNetworkCapabilities(vpn, vpnCaps);
        for (ConnectivityManager.NetworkCallback c : shadowOf(cm).getNetworkCallbacks()) {
            if (c instanceof NetworkTracker.DefaultCallback) {
                c.onCapabilitiesChanged(vpn, vpnCaps);
            }
        }
        idle();
    }

    // SPEC:run-conditions:R05
    @Test
    public void vpnOverWifi_decidesOnTheWifi() {
        // "Unmetered Wi-Fi only" (the default): counting the metered VPN as a Wi-Fi would stop it.
        vpnOver(NetworkCapabilities.TRANSPORT_WIFI);
        assertThat(decisions).isEmpty();
        wifiUp();
        assertThat(decisions).containsExactly(true);
        wifiLost();
        idleFor(11_000);
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R07 — Android moves the VPN's traffic to mobile data while the Wi-Fi
    // stays connected and validated: under "Wi-Fi only" Syncthing stops.
    @Test
    public void vpnMovesFromWifiToMobileData_stops() {
        wifiUp();
        mobileUp();
        vpnOver(NetworkCapabilities.TRANSPORT_WIFI);
        assertThat(decisions).containsExactly(true);

        vpnOver(NetworkCapabilities.TRANSPORT_CELLULAR);
        idleFor(11_000);
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R04
    @Test
    public void screenOn_catchesMissedWifiLoss() {
        wifiUp();
        // The vendor drops the onLost callback: Android no longer has the Wi-Fi.
        shadowOf(cm).removeNetwork(WIFI);
        context.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        idle();
        idleFor(11_000);
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R09 — Follow rules after Run anyway, with the rules unmet, stops at
    // once: the 10-second hold is for brief network drops, not for the user's own choice.
    @Test
    public void followRulesAfterRunAnyway_actsAtOnce() {
        prefs.edit().putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_START).commit();
        monitor.updateShouldRunDecision();
        assertThat(decisions).containsExactly(true);

        prefs.edit().putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_NO_FORCE_START_STOP).commit();
        monitor.updateShouldRunDecision();
        assertThat(decisions).containsExactly(true, false).inOrder();
    }

    // SPEC:run-conditions:R09 — after a crash, Exit or restore stops Syncthing, a folder's hold
    // from before does not keep it unpaused after the next start.
    @Test
    public void clearObjectHolds_endsAHoldAtOnce() {
        String folder = Constants.PREF_OBJECT_PREFIX_FOLDER + "abc";
        wifiUp();
        assertThat(monitor.checkObjectSyncConditions(folder)).isTrue();
        monitor.clearObjectHolds();
        wifiLost();
        assertThat(monitor.checkObjectSyncConditions(folder)).isFalse();
    }

    /** What the callback is told about the Wi-Fi; Android hides its name when ssid is null. */
    private static NetworkCapabilities namedWifi(String ssid) {
        NetworkCapabilities caps = ShadowNetworkCapabilities.newInstance();
        shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_WIFI);
        WifiInfo info = ShadowWifiInfo.newInstance();
        if (ssid != null) {
            shadowOf(info).setSSID(ssid);
        }
        shadowOf(caps).setTransportInfo(info);
        return caps;
    }

    /** Syncthing may run on the Wi-Fi "Home" only; it is connected, but location is off. */
    private void onListedWifiWithoutLocation() {
        prefs.edit()
                .putBoolean(Constants.PREF_USE_WIFI_SSID_WHITELIST, true)
                .putStringSet(Constants.PREF_WIFI_SSID_WHITELIST, Collections.singleton("\"Home\""))
                .commit();
        Application app = (Application) context;
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        shadowOf(app.getSystemService(LocationManager.class)).setLocationEnabled(false);
        wifiUp();
        callback().onCapabilitiesChanged(WIFI, namedWifi(null));
        idle();
        assertThat(decisions).isEmpty();
        assertThat(monitor.getLastDecision().reasons).contains(RunConditionEvaluator.Reason.LOCATION_UNAVAILABLE);
    }

    /** Location goes on. The broadcast about it arrives with the next {@link #idle()}. */
    private void turnOnLocation() {
        shadowOf(context.getSystemService(LocationManager.class)).setLocationEnabled(true);
    }

    /** Android tells a newly registered callback every connected network at once. */
    private void answerNewCallback(ConnectivityManager.NetworkCallback previous) {
        assertThat(callback()).isNotSameInstanceAs(previous);
        callback().onCapabilitiesChanged(WIFI, namedWifi("Home"));
        idle();
    }

    // SPEC:run-conditions:R08 — back in the app after turning location on, the Wi-Fi name is
    // read again and Syncthing starts, with no change of the network itself.
    @Test
    public void locationTurnedOn_openingTheAppBringsTheWifiNameBack() throws Exception {
        onListedWifiWithoutLocation();
        ConnectivityManager.NetworkCallback before = callback();
        turnOnLocation();

        SyncthingService service = Robolectric.buildService(SyncthingService.class).get();
        set(service, "mRunConditionMonitor", monitor);
        service.evaluateRunConditions();
        answerNewCallback(before);
        assertThat(decisions).containsExactly(true);
    }

    // SPEC:run-conditions:R08 — location turned on from the quick settings, which leaves the app
    // open and the network as it is: Android's broadcast alone brings the name back.
    @Test
    public void locationTurnedOn_theBroadcastBringsTheWifiNameBack() {
        onListedWifiWithoutLocation();
        ConnectivityManager.NetworkCallback before = callback();
        turnOnLocation();
        idle();
        answerNewCallback(before);
        assertThat(decisions).containsExactly(true);
    }

    private int locationReceivers() {
        int count = 0;
        for (ShadowApplication.Wrapper w : shadowOf((Application) context).getRegisteredReceivers()) {
            if (w.getIntentFilter().hasAction(LocationManager.MODE_CHANGED_ACTION)) {
                count++;
            }
        }
        return count;
    }

    @Test
    public void shutdown_unregistersTheLocationReceiver() {
        assertThat(locationReceivers()).isEqualTo(1);
        monitor.shutdown();
        assertThat(locationReceivers()).isEqualTo(0);
    }

    // SPEC:run-conditions:R08 — location was just allowed for the Wi-Fi list, and the screen asks
    // the service to look again: the name is read with no change of the network itself.
    @Test
    public void locationJustAllowed_refreshRequestBringsTheWifiNameBack() throws Exception {
        onListedWifiWithoutLocation();
        ConnectivityManager.NetworkCallback before = callback();
        turnOnLocation();
        Application app = (Application) context;
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION);

        SyncthingService service = Robolectric.buildService(SyncthingService.class).get();
        set(service, "mRunConditionMonitor", monitor);
        set(service, "mNotificationHandler", new NotificationHandler(context, prefs));
        set(service, "mStoragePermissionGranted", true);
        Intent refresh = new Intent(SyncthingService.ACTION_REFRESH_NETWORK_INFO);
        service.onStartCommand(refresh, 0, 1);
        assertThat(callback()).isSameInstanceAs(before);

        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        service.onStartCommand(refresh, 0, 2);
        answerNewCallback(before);
        assertThat(decisions).containsExactly(true);
    }

    // SPEC:ui-design:R21 — the list was set up with location allowed only while the app is open.
    // Once the app leaves the screen, Android reports the same Wi-Fi without its name: Syncthing
    // stops, and location, which is on, must not be blamed for being off.
    @Test
    public void allowedOnlyWhileOpen_appLeavesTheScreen_doesNotBlameLocationBeingOff() {
        prefs.edit()
                .putBoolean(Constants.PREF_USE_WIFI_SSID_WHITELIST, true)
                .putStringSet(Constants.PREF_WIFI_SSID_WHITELIST, Collections.singleton("\"Home\""))
                .commit();
        Application app = (Application) context;
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION);
        turnOnLocation();
        wifiUp();
        callback().onCapabilitiesChanged(WIFI, namedWifi("Home"));
        idle();
        assertThat(decisions).containsExactly(true);

        callback().onCapabilitiesChanged(WIFI, namedWifi(null));
        idleFor(11_000);
        assertThat(decisions).containsExactly(true, false).inOrder();
        RunConditionEvaluator.Decision decision = monitor.getLastDecision();
        List<String> shown = new ArrayList<>();
        for (RunConditionEvaluator.Reason reason : RunReasons.INSTANCE.shown(decision, RunState.PAUSED_BY_RULES)) {
            shown.add(RunReasons.INSTANCE.longText(context.getResources(), reason, decision));
        }
        assertThat(shown).containsExactly("You run Syncthing on selected Wi-Fi networks only, and Android hides "
                + "the Wi-Fi name while the app isn't open. To change that, allow location all the time.");
    }

    // SPEC:ui-design:R21 — with location allowed all the time, a name that is still hidden (the
    // network was not read again yet) has another cause than the app being closed.
    @Test
    public void allowedAllTheTime_nameStillHidden_doesNotBlameTheClosedApp() {
        prefs.edit()
                .putBoolean(Constants.PREF_USE_WIFI_SSID_WHITELIST, true)
                .putStringSet(Constants.PREF_WIFI_SSID_WHITELIST, Collections.singleton("\"Home\""))
                .commit();
        shadowOf((Application) context).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION);
        turnOnLocation();
        wifiUp();
        callback().onCapabilitiesChanged(WIFI, namedWifi(null));
        idle();
        assertThat(monitor.getLastDecision().reasons).contains(RunConditionEvaluator.Reason.LOCATION_UNAVAILABLE);
        assertThat(monitor.getLastDecision().reasons)
                .doesNotContain(RunConditionEvaluator.Reason.LOCATION_ONLY_WHILE_OPEN);
    }

    private static void set(SyncthingService service, String name, Object value) throws Exception {
        java.lang.reflect.Field field = SyncthingService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(service, value);
    }

    // SPEC:run-conditions:R04 — the screen-on and 15-minute re-checks ask again too.
    @Test
    public void locationTurnedOn_recheckBringsTheWifiNameBack() {
        onListedWifiWithoutLocation();
        turnOnLocation();
        idle();
        // The name is still hidden after the broadcast.
        ConnectivityManager.NetworkCallback before = callback();
        idleFor(TimeUnit.MINUTES.toMillis(15));
        assertThat(callback()).isNotSameInstanceAs(before);

        before = callback();
        context.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        idle();
        answerNewCallback(before);
        assertThat(decisions).containsExactly(true);
    }

    // SPEC:run-conditions:R08 — a callback that again hides the name does not ask again by itself,
    // or it would register callbacks without end.
    @Test
    public void nameStillHidden_theCallbackDoesNotAskAgain() {
        onListedWifiWithoutLocation();
        turnOnLocation();
        idle();
        ConnectivityManager.NetworkCallback before = callback();
        before.onCapabilitiesChanged(WIFI, namedWifi(null));
        idle();
        assertThat(callback()).isSameInstanceAs(before);
    }

    // Every folder and device checked in one evaluation sees the conditions read at its start,
    // so two objects cannot see two different networks during a transition.
    @Test
    public void objectChecksDuringAnEvaluation_useItsConditions() {
        monitor.shutdown();
        String folder = Constants.PREF_OBJECT_PREFIX_FOLDER + "abc";
        List<Boolean> objectResults = new ArrayList<>();
        monitor = new RunConditionMonitor(context, prefs, decisions::add, m -> {
            // The Wi-Fi goes while the evaluation runs; this folder was never checked before.
            shadowOf(cm).removeNetwork(WIFI);
            objectResults.add(m.checkObjectSyncConditions(folder));
        });
        idle();
        wifiUp();

        assertThat(objectResults).contains(true);
        assertThat(monitor.checkObjectSyncConditions(folder + "-other")).isFalse();
    }
}
