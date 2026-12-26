package com.nutomic.syncthingandroid.service;

import static com.google.common.truth.Truth.assertThat;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nutomic.syncthingandroid.model.Config;
import com.nutomic.syncthingandroid.model.Device;
import com.nutomic.syncthingandroid.model.Folder;

import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * A save from the app changes what the app changed and nothing else. The fixture is a
 * /rest/system/config answer with every setting of Syncthing v2.1.7, those the app's models do
 * not know set to something other than their default.
 */
public class ConfigMergeTest {

    private static final String LOCAL =
            "AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA-AAAAAAA";
    private static final String LAPTOP =
            "BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB";
    private static final String TABLET =
            "CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC";

    private final Gson gson = new Gson();
    private String received;
    private Config config;
    /** What Syncthing should get: the received JSON, with each test's change made by hand. */
    private JsonObject expected;

    static String readFixture() throws IOException {
        try (InputStream in = ConfigMergeTest.class.getClassLoader()
                .getResourceAsStream("config/system-config.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Before
    public void setUp() throws Exception {
        received = readFixture();
        config = gson.fromJson(received, Config.class);
        expected = parse(received);
    }

    private static JsonObject parse(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private String merge() {
        return new ConfigMerge(gson).merge(received, config);
    }

    private static JsonObject entry(JsonObject parent, String list, int index) {
        return parent.getAsJsonArray(list).get(index).getAsJsonObject();
    }

    private Folder folder(String id) {
        for (Folder folder : config.folders) {
            if (folder.id.equals(id)) {
                return folder;
            }
        }
        throw new AssertionError("No folder " + id);
    }

    @Test
    public void noChange_postsWhatSyncthingSent() {
        // As text, so that the order and the digits of the numbers count too.
        assertThat(merge()).isEqualTo(expected.toString());
    }

    @Test
    public void editedFolder_isTheOnlyDifference() {
        // RestApi.updateFolder() takes the folder out and adds the edited one at the end.
        Folder docs = folder("docs");
        config.folders.remove(docs);
        docs.label = "Papers";
        docs.paused = true;
        docs.versioning.params.put("maxAge", "86400");
        config.folders.add(docs);

        JsonObject expectedDocs = expected.getAsJsonArray("folders").remove(0).getAsJsonObject();
        expectedDocs.addProperty("label", "Papers");
        expectedDocs.addProperty("paused", true);
        expectedDocs.getAsJsonObject("versioning").getAsJsonObject("params").addProperty("maxAge", "86400");
        expected.getAsJsonArray("folders").add(expectedDocs);
        assertThat(parse(merge())).isEqualTo(expected);
    }

    @Test
    public void removedDevice_staysRemoved_othersKeepUnknownSettings() {
        config.devices.removeIf(device -> device.deviceID.equals(LAPTOP));
        folder("photos").removeDevice(LAPTOP);

        expected.getAsJsonArray("devices").remove(1);
        entry(expected, "folders", 1).getAsJsonArray("devices").remove(1);
        JsonObject merged = parse(merge());
        assertThat(merged).isEqualTo(expected);
        assertThat(entry(merged, "devices", 1).get("group").getAsString()).isEqualTo("Travel");
    }

    @Test
    public void removedFolder_staysRemoved() {
        config.folders.remove(folder("docs"));

        expected.getAsJsonArray("folders").remove(0);
        assertThat(parse(merge())).isEqualTo(expected);
    }

    @Test
    public void addedFolder_isPostedAsTheModelHasIt() {
        Folder music = new Folder();
        music.id = "music";
        music.label = "Music";
        music.path = "/storage/emulated/0/Music";
        Device tablet = new Device();
        tablet.deviceID = TABLET;
        music.addDevice(tablet);
        config.folders.add(music);

        // Without the fields the model leaves empty: Syncthing fills those from its own defaults.
        JsonElement expectedMusic = gson.toJsonTree(music);
        assertThat(expectedMusic.getAsJsonObject().has("versioning")).isFalse();
        expected.getAsJsonArray("folders").add(expectedMusic);
        assertThat(parse(merge())).isEqualTo(expected);
    }

    @Test
    public void folderSharedWithAnotherDevice_keepsTheOthers() {
        Device tablet = new Device();
        tablet.deviceID = TABLET;
        folder("docs").addDevice(tablet);

        JsonObject added = new JsonObject();
        added.addProperty("deviceID", TABLET);
        added.addProperty("introducedBy", "");
        added.addProperty("encryptionPassword", "");
        entry(expected, "folders", 0).getAsJsonArray("devices").add(added);
        assertThat(parse(merge())).isEqualTo(expected);
    }

    @Test
    public void versioningTurnedOff_removesItsParameters_nullFieldsKeepTheReceivedValue() {
        // As FolderActivity does it: fsPath and fsType are null then.
        Folder docs = folder("docs");
        docs.versioning = new Folder.Versioning();
        docs.versioning.type = "";
        docs.versioning.cleanupIntervalS = 86400;

        JsonObject versioning = entry(expected, "folders", 0).getAsJsonObject("versioning");
        versioning.addProperty("type", "");
        versioning.add("params", new JsonObject());
        assertThat(parse(merge())).isEqualTo(expected);
    }

    @Test
    public void otherLists_areReplacedByTheModels() {
        config.remoteIgnoredDevices.clear();
        config.devices.get(1).ignoredFolders.clear();
        config.options.listenAddresses = new String[]{"tcp://:22001", "dynamic+https://relays.syncthing.net/endpoint"};

        expected.add("remoteIgnoredDevices", new JsonArray());
        entry(expected, "devices", 1).add("ignoredFolders", new JsonArray());
        JsonArray addresses = new JsonArray();
        addresses.add("tcp://:22001");
        addresses.add("dynamic+https://relays.syncthing.net/endpoint");
        expected.getAsJsonObject("options").add("listenAddresses", addresses);
        assertThat(parse(merge())).isEqualTo(expected);
    }

    @Test
    public void hostCheckSetting_isReadAndWrittenUnderSyncthingsName() {
        assertThat(config.gui.insecureSkipHostCheck).isTrue();
        config.gui.insecureSkipHostCheck = false;

        // Syncthing ignores the case of a key, so a second spelling would overrule the first.
        expected.getAsJsonObject("gui").addProperty("insecureSkipHostcheck", false);
        assertThat(parse(merge())).isEqualTo(expected);
    }

    @Test
    public void copyReadBeforeAChangeInTheWebGui_keepsTheNewUnknownSettings() {
        // An edit screen holds a device while the Web GUI changes its group and the config is reloaded.
        Device edited = config.devices.get(2);
        received = received.replace("\"Travel\"", "\"Family\"");
        config = gson.fromJson(received, Config.class);
        expected = parse(received);
        edited.name = "e-reader";
        config.devices.set(2, edited);

        entry(expected, "devices", 2).addProperty("name", "e-reader");
        JsonObject merged = parse(merge());
        assertThat(merged).isEqualTo(expected);
        assertThat(entry(merged, "devices", 2).get("group").getAsString()).isEqualTo("Family");
    }

    @Test
    public void folderRemovedAndAddedAgain_startsWithoutTheOldUnknownSettings() {
        Folder docs = folder("docs");
        config.folders.remove(docs);
        // RestApi lays the next change over what it posted last.
        received = merge();
        config.folders.add(docs);

        JsonObject merged = parse(merge());
        assertThat(entry(merged, "folders", 1)).isEqualTo(parse(gson.toJson(docs)));
    }

    @Test
    public void noReceivedCopy_postsTheModel() {
        config.devices.removeIf(device -> device.deviceID.equals(LOCAL));
        assertThat(new ConfigMerge(gson).merge(null, config)).isEqualTo(gson.toJson(config));
    }
}
