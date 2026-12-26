package com.nutomic.syncthingandroid.service;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.android.volley.ExecutorDelivery;
import com.android.volley.Header;
import com.android.volley.Network;
import com.android.volley.NetworkResponse;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.ServerError;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.NoCache;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nutomic.syncthingandroid.DaggerComponent;
import com.nutomic.syncthingandroid.DaggerDaggerComponent;
import com.nutomic.syncthingandroid.SyncthingApp;
import com.nutomic.syncthingandroid.SyncthingModule;
import com.nutomic.syncthingandroid.http.ApiRequest;
import com.nutomic.syncthingandroid.model.Folder;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.BooleanSupplier;

/** What RestApi really posts to /rest/system/config, with a stand-in for the network. */
@RunWith(RobolectricTestRunner.class)
@Config(application = RestApiConfigTest.TestApp.class, sdk = 37)
public class RestApiConfigTest {

    private static final String LOCAL =
            "AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA";
    private static final String TABLET =
            "CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC";

    private TestApp app;
    private FakeSyncthing syncthing;
    private RequestQueue queue;
    private RestApi api;

    /** Provides RestApi's dependencies without the app's start-up work. */
    public static class TestApp extends SyncthingApp {
        private DaggerComponent mTestComponent;

        @Override
        public void onCreate() {
            mTestComponent = DaggerDaggerComponent.builder()
                    .syncthingModule(new SyncthingModule(this))
                    .build();
        }

        @Override
        public DaggerComponent component() {
            return mTestComponent;
        }
    }

    @Before
    public void setUp() throws Exception {
        app = ApplicationProvider.getApplicationContext();
        syncthing = new FakeSyncthing(ConfigMergeTest.readFixture());
        queue = new RequestQueue(new NoCache(), syncthing, 1,
                new ExecutorDelivery(new Handler(Looper.getMainLooper())));
        queue.start();
        ReflectionHelpers.setStaticField(ApiRequest.class, "sVolleyQueue", queue);
        api = new RestApi(app, new URL("https://127.0.0.1:8384"), "key", () -> { }, () -> { });
    }

    @After
    public void tearDown() {
        queue.stop();
        ReflectionHelpers.setStaticField(ApiRequest.class, "sVolleyQueue", null);
    }

    private static void waitFor(String what, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Timed out waiting for " + what);
            }
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(10);
        }
    }

    private void start(int previousStarts) throws InterruptedException {
        PreferenceManager.getDefaultSharedPreferences(app).edit()
                .putInt(Constants.PREF_APP_START_COUNTER, previousStarts).commit();
        api.readConfigFromRestApi();
        waitFor("the start to be counted", () -> PreferenceManager.getDefaultSharedPreferences(app)
                .getInt(Constants.PREF_APP_START_COUNTER, 0) == previousStarts + 1);
    }

    private JsonObject nextPost() throws InterruptedException {
        waitFor("a posted config", () -> !syncthing.posted.isEmpty());
        return JsonParser.parseString(syncthing.posted.take()).getAsJsonObject();
    }

    private static List<Integer> cleanupIntervals(JsonObject config) {
        List<Integer> intervals = new ArrayList<>();
        JsonArray folders = config.getAsJsonArray("folders");
        for (int i = 0; i < folders.size(); i++) {
            intervals.add(folders.get(i).getAsJsonObject()
                    .getAsJsonObject("versioning").get("cleanupIntervalS").getAsInt());
        }
        return intervals;
    }

    @Test
    public void changeInTheApp_postsTheSettingsTheModelsDoNotKnow() throws Exception {
        JsonObject expected = JsonParser.parseString(syncthing.config).getAsJsonObject();
        api.reloadConfig();
        waitFor("the config", api::isConfigLoaded);

        api.removeDevice(TABLET);

        expected.getAsJsonArray("devices").remove(2);
        assertThat(nextPost()).isEqualTo(expected);
    }

    @Test
    public void tenthStart_forcesTheCleanup_thenPostsWhatSyncthingSent() throws Exception {
        JsonObject expected = JsonParser.parseString(syncthing.config).getAsJsonObject();
        start(9);
        assertThat(cleanupIntervals(nextPost())).containsExactly(2, 2);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertThat(nextPost()).isEqualTo(expected);
    }

    @Test
    public void folderOpenedDuringTheForcedCleanup_isSavedWithItsOwnInterval() throws Exception {
        start(9);
        nextPost();
        // The folder and device screens read config.xml, which holds the forced interval now.
        Folder docs = api.getFolderByID("docs");
        assertThat(docs.versioning.cleanupIntervalS).isEqualTo(2);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        nextPost();

        docs.label = "Papers";
        api.updateFolder(docs);
        // An edited folder moves to the end: photos, docs.
        assertThat(cleanupIntervals(nextPost())).containsExactly(0, 86400).inOrder();
    }

    @Test
    public void startAfterAStopWithinTheTenSeconds_repairsTheIntervals() throws Exception {
        JsonObject expected = JsonParser.parseString(syncthing.config).getAsJsonObject();
        List<Folder> folders = new Gson().fromJson(syncthing.config,
                com.nutomic.syncthingandroid.model.Config.class).folders;
        new VersioningCleanup(app).force(folders);
        syncthing.config = syncthing.config
                .replace("\"cleanupIntervalS\": 86400", "\"cleanupIntervalS\": 2")
                .replace("\"cleanupIntervalS\": 0", "\"cleanupIntervalS\": 2");

        start(3);
        assertThat(nextPost()).isEqualTo(expected);
        assertThat(syncthing.posted).isEmpty();
    }

    @Test
    public void otherStart_postsNothing() throws Exception {
        start(3);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        Thread.sleep(200);
        assertThat(syncthing.posted).isEmpty();
    }

    /** Answers the requests RestApi needs, everything else with an error, and keeps the posted configs. */
    private static final class FakeSyncthing implements Network {

        final BlockingQueue<String> posted = new LinkedBlockingQueue<>();
        volatile String config;

        FakeSyncthing(String config) {
            this.config = config;
        }

        @Override
        public NetworkResponse performRequest(Request<?> request) throws VolleyError {
            switch (Uri.parse(request.getUrl()).getPath()) {
                case "/rest/system/config":
                    if (request.getMethod() == Request.Method.POST) {
                        posted.add(new String(request.getBody(), StandardCharsets.UTF_8));
                        return ok("");
                    }
                    return ok(config);
                case "/rest/system/version":
                    return ok("{\"version\": \"v2.1.7\"}");
                case "/rest/system/status":
                    return ok("{\"myID\": \"" + LOCAL + "\", \"urVersionMax\": 3}");
                default:
                    throw new ServerError();
            }
        }

        private static NetworkResponse ok(String body) {
            return new NetworkResponse(200, body.getBytes(StandardCharsets.UTF_8), false, 0,
                    List.of(new Header("Content-Type", "application/json")));
        }
    }
}
