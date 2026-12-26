package com.nutomic.syncthingandroid.util;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.junit.Assert.assertThrows;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.backup.AutoBackupPrefs;
import com.nutomic.syncthingandroid.service.Constants;
import com.nutomic.syncthingandroid.util.ConfigArchive.Check;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class ConfigArchiveTest {

    private static final List<String> REQUIRED = Arrays.asList(
            Constants.CONFIG_FILE, Constants.PRIVATE_KEY_FILE, Constants.PUBLIC_KEY_FILE);

    private static final List<String> DROPPED_KEYS = Arrays.asList(
            // Deprecated.
            "first_start", "advanced_folder_picker", "backup_folder_name", "bind_network",
            "log_to_file", "notification_type", "notify_crashes", "suggest_new_folder_root",
            "use_legacy_hashing", "pref_current_language", "restartOnWakeup",
            "wakelock_while_binary_running", "use_root", "important_news_shown_version",
            // Cache.
            Constants.PREF_APP_START_COUNTER, Constants.PREF_BTNSTATE_FORCE_START_STOP,
            Constants.PREF_DEBUG_FACILITIES_AVAILABLE, Constants.PREF_EVENT_PROCESSOR_LAST_SYNC_ID,
            Constants.PREF_LAST_BINARY_VERSION, Constants.PREF_LOCAL_DEVICE_ID,
            Constants.PREF_LAST_RUN_TIME);

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File source;
    private File zip;
    private File scratch;

    @Before
    public void setUp() throws Exception {
        source = tmp.newFolder("files");
        write(new File(source, Constants.CONFIG_FILE), "<configuration/>");
        write(new File(source, Constants.PRIVATE_KEY_FILE), "private");
        write(new File(source, Constants.PUBLIC_KEY_FILE), "public");
        File index = new File(source, "index-v2");
        write(new File(new File(index, "sub"), "000001.log"), "db");
        zip = new File(tmp.getRoot(), "backup/syncthing-config.zip");
        scratch = tmp.newFolder("cache");
    }

    private static void write(File f, String content) throws Exception {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    private List<File> includes() {
        return Arrays.asList(
                new File(source, Constants.CONFIG_FILE),
                new File(source, Constants.PRIVATE_KEY_FILE),
                new File(source, Constants.PUBLIC_KEY_FILE),
                new File(source, Constants.HTTPS_CERT_FILE),   // missing: skipped
                new File(source, "index-v2"));
    }

    /** Flips one byte of {@code entry}'s data, past the salt and password verifier of an encrypted one. */
    public static void damageEntry(File zip, String entry) throws IOException {
        FileHeader header = new ZipFile(zip).getFileHeader(entry);
        byte[] bytes = Files.readAllBytes(zip.toPath());
        int local = (int) header.getOffsetLocalHeader();
        int data = local + 30 + shortAt(bytes, local + 26) + shortAt(bytes, local + 28)
                + (header.isEncrypted() ? 16 + 2 : 0);
        bytes[data] ^= 0x55;
        Files.write(zip.toPath(), bytes);
    }

    private static int shortAt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | (bytes[offset + 1] & 0xff) << 8;
    }

    /** Overwrites a field, {@code offset} bytes into {@code entry}'s central directory header. */
    private static void patchCentralHeader(File zip, String entry, int offset, int... value) throws IOException {
        byte[] bytes = Files.readAllBytes(zip.toPath());
        byte[] name = entry.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i + 46 + name.length <= bytes.length; i++) {
            if (bytes[i] == 'P' && bytes[i + 1] == 'K' && bytes[i + 2] == 1 && bytes[i + 3] == 2
                    && shortAt(bytes, i + 28) == name.length
                    && Arrays.equals(Arrays.copyOfRange(bytes, i + 46, i + 46 + name.length), name)) {
                for (int j = 0; j < value.length; j++) {
                    bytes[i + offset + j] = (byte) value[j];
                }
                Files.write(zip.toPath(), bytes);
                return;
            }
        }
        throw new AssertionError("no central directory header for " + entry);
    }

    /** Makes {@code entry} hold {@code size} zero bytes while the archive says it holds 100. */
    private void writeZipWithUnderstatedSize(String entry, long size) throws Exception {
        try (RandomAccessFile f = new RandomAccessFile(new File(source, entry), "rw")) {
            f.setLength(size);
        }
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZipDirect(zip, includes(), "");
        patchCentralHeader(zip, entry, 24, 100, 0, 0, 0);
        assertThat(new ZipFile(zip).getFileHeader(entry).getUncompressedSize()).isEqualTo(100L);
    }

    // Zip handling.

    @Test
    public void writeZip_failedWrite_keepsTheExistingArchive() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "pw");
        byte[] before = Files.readAllBytes(zip.toPath());
        // Listed as a file, but it cannot be read: the write stops part way, as on a full phone.
        File unreadable = new File(source, "gone") {
            @Override public boolean exists() { return true; }
            @Override public boolean isFile() { return true; }
        };

        assertThrows(IOException.class, () -> ConfigArchive.writeZip(zip, Arrays.asList(
                new File(source, Constants.CONFIG_FILE), unreadable), "pw"));

        assertThat(Files.readAllBytes(zip.toPath())).isEqualTo(before);
        assertThat(zip.getParentFile().list()).asList().containsExactly(zip.getName());
    }

    @Test
    public void writeZip_withoutTheKey_failsAndKeepsTheExistingArchive() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        byte[] before = Files.readAllBytes(zip.toPath());
        assertThat(new File(source, Constants.PRIVATE_KEY_FILE).delete()).isTrue();

        assertThrows(IOException.class, () -> ConfigArchive.writeZip(zip, includes(), ""));

        assertThat(Files.readAllBytes(zip.toPath())).isEqualTo(before);
        assertThat(zip.getParentFile().list()).asList().containsExactly(zip.getName());
    }

    @Test
    public void writeZip_thenCheck_ok_withAndWithoutPassword() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        assertThat(ConfigArchive.check(zip, "", REQUIRED, scratch)).isEqualTo(Check.OK);

        ConfigArchive.writeZip(zip, includes(), "s3cret");
        assertThat(new ZipFile(zip).isEncrypted()).isTrue();
        assertThat(ConfigArchive.check(zip, "s3cret", REQUIRED, scratch)).isEqualTo(Check.OK);
    }

    @Test
    public void writeZip_twice_overwritesInsteadOfAppending() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        int first = new ZipFile(zip).getFileHeaders().size();
        ConfigArchive.writeZip(zip, includes(), "");
        assertThat(new ZipFile(zip).getFileHeaders().size()).isEqualTo(first);
    }

    @Test
    public void writeZip_includesIndexDbFolderRecursively_skipsMissingPaths() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        ZipFile z = new ZipFile(zip);
        assertThat(z.getFileHeader("index-v2/sub/000001.log")).isNotNull();
        assertThat(z.getFileHeader(Constants.HTTPS_CERT_FILE)).isNull();
    }

    /**
     * The user's own encrypted keys, copied from a real backup, beside a plaintext config.xml
     * that someone else wrote: zip4j calls the archive encrypted because one entry is.
     */
    private void writeMixedZip() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, Arrays.asList(
                new File(source, Constants.PRIVATE_KEY_FILE),
                new File(source, Constants.PUBLIC_KEY_FILE)), "pw");
        ZipParameters plain = new ZipParameters();
        plain.setEncryptFiles(false);
        new ZipFile(zip, "pw".toCharArray()).addFile(new File(source, Constants.CONFIG_FILE), plain);
    }

    // SPEC:auto-config-backup:R17
    @Test
    public void check_mixedArchive_withPassword_isRefused() throws Exception {
        writeMixedZip();
        assertThat(new ZipFile(zip).isEncrypted()).isTrue();
        assertThat(ConfigArchive.check(zip, "pw", REQUIRED, scratch))
                .isEqualTo(Check.NOT_ENCRYPTED_BUT_PASSWORD_SET);
    }

    // SPEC:auto-config-backup:R17
    @Test
    public void encryptionOf_noneAllMixed() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        assertThat(ConfigArchive.encryptionOf(zip)).isEqualTo(ConfigArchive.Encryption.NONE);
        ConfigArchive.writeZip(zip, includes(), "pw");
        assertThat(ConfigArchive.encryptionOf(zip)).isEqualTo(ConfigArchive.Encryption.ALL);
        writeMixedZip();
        assertThat(ConfigArchive.encryptionOf(zip)).isEqualTo(ConfigArchive.Encryption.MIXED);
    }

    /**
     * zip4j decides whether to decrypt an entry from its local header, not from the central
     * directory it lists entries by. An archive whose central directory says AES while the
     * local header of config.xml says plaintext must not count as encrypted.
     */
    // SPEC:auto-config-backup:R17
    @Test
    public void localHeaderSaysPlaintext_isNotEncrypted() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "pw");
        byte[] bytes = Files.readAllBytes(zip.toPath());
        // The first entry is config.xml, its local header at offset 0 ("PK\3\4"); bit 0 of the
        // general purpose flag at offset 6 marks it encrypted.
        assertThat(new ZipFile(zip).getFileHeaders().get(0).getFileName()).isEqualTo(Constants.CONFIG_FILE);
        assertThat(bytes[0]).isEqualTo((byte) 'P');
        assertThat(bytes[3]).isEqualTo((byte) 4);
        bytes[6] &= (byte) ~1;
        Files.write(zip.toPath(), bytes);
        // The central directory still says every entry is AES-encrypted.
        assertThat(new ZipFile(zip).getFileHeaders().get(0).isEncrypted()).isTrue();

        assertThat(ConfigArchive.encryptionOf(zip)).isEqualTo(ConfigArchive.Encryption.MIXED);
        assertThat(ConfigArchive.check(zip, "pw", REQUIRED, scratch))
                .isEqualTo(Check.NOT_ENCRYPTED_BUT_PASSWORD_SET);
    }

    @Test
    public void check_missingZip() {
        assertThat(ConfigArchive.check(zip, "", REQUIRED, scratch)).isEqualTo(Check.MISSING_ZIP);
    }

    @Test
    public void check_wrongPassword_cannotOpen() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "right");
        assertThat(ConfigArchive.check(zip, "wrong", REQUIRED, scratch)).isEqualTo(Check.CANNOT_OPEN);
    }

    @Test
    public void check_unencryptedZipWithPasswordSet() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        assertThat(ConfigArchive.check(zip, "pw", REQUIRED, scratch))
                .isEqualTo(Check.NOT_ENCRYPTED_BUT_PASSWORD_SET);
    }

    @Test
    public void check_missingKeyPem() throws Exception {
        zip.getParentFile().mkdirs();
        new File(source, Constants.PRIVATE_KEY_FILE).delete();
        ConfigArchive.writeZipDirect(zip, includes(), "");
        assertThat(ConfigArchive.check(zip, "", REQUIRED, scratch)).isEqualTo(Check.MISSING_REQUIRED_ENTRY);
    }

    @Test
    public void check_missingSeveralEntries_logsEveryOne() throws Exception {
        zip.getParentFile().mkdirs();
        new File(source, Constants.PUBLIC_KEY_FILE).delete();
        new File(source, Constants.PRIVATE_KEY_FILE).delete();
        ConfigArchive.writeZipDirect(zip, includes(), "");
        org.robolectric.shadows.ShadowLog.clear();

        assertThat(ConfigArchive.check(zip, "", REQUIRED, scratch)).isEqualTo(Check.MISSING_REQUIRED_ENTRY);

        StringBuilder logged = new StringBuilder();
        for (org.robolectric.shadows.ShadowLog.LogItem item : org.robolectric.shadows.ShadowLog.getLogsForTag("ConfigArchive")) {
            logged.append(item.msg).append('\n');
        }
        assertThat(logged.toString()).contains(Constants.PUBLIC_KEY_FILE);
        assertThat(logged.toString()).contains(Constants.PRIVATE_KEY_FILE);
    }

    // SPEC:ui-design:R32: damaged bytes are not a wrong password.
    @Test
    public void check_damagedEntry_rightPassword_isDamaged() throws Exception {
        zip.getParentFile().mkdirs();
        for (String entry : REQUIRED) {
            ConfigArchive.writeZip(zip, includes(), "right");
            damageEntry(zip, entry);
            assertWithMessage(entry).that(ConfigArchive.check(zip, "right", REQUIRED, scratch))
                    .isEqualTo(Check.DAMAGED);
            assertWithMessage(entry).that(ConfigArchive.check(zip, "wrong", REQUIRED, scratch))
                    .isEqualTo(Check.CANNOT_OPEN);
        }
    }

    // SPEC:ui-design:R32: a phone with nothing free still tells a right password from a wrong one.
    @Test
    public void check_writesNothing() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "pw");
        File unusable = new File(tmp.newFile("not-a-folder"), "scratch");
        assertThat(ConfigArchive.check(zip, "pw", REQUIRED, unusable)).isEqualTo(Check.OK);
        assertThat(ConfigArchive.check(zip, "wrong", REQUIRED, unusable)).isEqualTo(Check.CANNOT_OPEN);
    }

    // SPEC:auto-config-backup:R17: the check reads no more than a key or a config can hold.
    @Test
    public void check_entryFarLargerThanItSays_isDamaged() throws Exception {
        writeZipWithUnderstatedSize(Constants.PUBLIC_KEY_FILE, 65L * 1024 * 1024);
        assertThat(ConfigArchive.check(zip, "", REQUIRED, scratch)).isEqualTo(Check.DAMAGED);
    }

    // SPEC:auto-config-backup:R17: the sizes an archive declares are not taken on trust.
    @Test
    public void extractAll_stopsWhereAnEntryPassesItsDeclaredSize() throws Exception {
        writeZipWithUnderstatedSize(Constants.PRIVATE_KEY_FILE, 1024 * 1024);
        File dest = tmp.newFolder("restore-understated");
        assertThrows(IOException.class, () -> ConfigArchive.extractAll(zip, "", dest, 10_000));
        assertThat(new File(dest, Constants.PRIVATE_KEY_FILE).length()).isAtMost(100L);
    }

    @Test
    public void extractAll_skipsSymbolicLinkEntries() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        // Unix mode 0120777 in the external attributes: a symbolic link.
        patchCentralHeader(zip, Constants.CONFIG_FILE, 38, 0, 0, 0xff, 0xa1);
        File dest = tmp.newFolder("restore-link");
        ConfigArchive.extractAll(zip, "", dest);
        assertThat(new File(dest, Constants.CONFIG_FILE).exists()).isFalse();
        assertThat(new File(dest, Constants.PUBLIC_KEY_FILE).isFile()).isTrue();
    }

    @Test
    public void check_certEntryIsASymlink_leavesNothingInScratch() throws Exception {
        File victim = new File(tmp.getRoot(), "victim.txt");
        write(victim, "untouched");
        File linkSource = tmp.newFolder("linksrc");
        File link = new File(linkSource, Constants.PUBLIC_KEY_FILE);
        try {
            Files.createSymbolicLink(link.toPath(), victim.toPath());
        } catch (Exception e) {
            org.junit.Assume.assumeNoException("host can't create symbolic links", e);
        }
        net.lingala.zip4j.model.ZipParameters params = new net.lingala.zip4j.model.ZipParameters();
        params.setSymbolicLinkAction(net.lingala.zip4j.model.ZipParameters.SymbolicLinkAction.INCLUDE_LINK_ONLY);
        zip.getParentFile().mkdirs();
        ZipFile z = new ZipFile(zip);
        z.addFile(new File(source, Constants.CONFIG_FILE));
        z.addFile(new File(source, Constants.PRIVATE_KEY_FILE));
        z.addFile(link, params);

        ConfigArchive.check(zip, "", REQUIRED, scratch);

        assertThat(scratch.list()).isEmpty();
        assertThat(new String(Files.readAllBytes(victim.toPath()), StandardCharsets.UTF_8)).isEqualTo("untouched");
    }

    @Test
    public void check_neverWritesOutsideScratchDir() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "");
        Set<String> before = new HashSet<>(Arrays.asList(tmp.getRoot().list()));
        ConfigArchive.check(zip, "", REQUIRED, scratch);
        assertThat(new HashSet<>(Arrays.asList(tmp.getRoot().list()))).isEqualTo(before);
        assertThat(scratch.list()).isEmpty();
    }

    @Test
    public void extractAll_restoresFiles() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "pw");
        File dest = tmp.newFolder("restore");
        ConfigArchive.extractAll(zip, "pw", dest);
        assertThat(new String(Files.readAllBytes(new File(dest, Constants.PRIVATE_KEY_FILE).toPath()),
                StandardCharsets.UTF_8)).isEqualTo("private");
        assertThat(new File(dest, "index-v2/sub/000001.log").exists()).isTrue();
    }

    // Prefs handling.

    private SharedPreferences realPrefs() {
        Context ctx = ApplicationProvider.getApplicationContext();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(ctx);
        prefs.edit().clear().commit();
        return prefs;
    }

    private Map<String, ?> sampleExport() {
        SharedPreferences prefs = realPrefs();
        prefs.edit()
                .putBoolean("run_on_wifi", true)
                .putString(Constants.PREF_SLEEP_INTERVAL_MINUTES, "60")
                .putInt("some_int", 7)
                .putFloat("some_float", 1.5f)
                .putLong("some_long", 1234567890123L)
                .putStringSet(Constants.PREF_WIFI_SSID_WHITELIST, new HashSet<>(Arrays.asList("\"Home\"", "\"Work\"")))
                .commit();
        return prefs.getAll();
    }

    @Test
    public void prefs_roundTrip_preservesAllSupportedTypes() throws Exception {
        Map<String, ?> exported = sampleExport();
        File file = tmp.newFile("sharedpreferences.dat");
        ConfigArchive.writePrefs(exported, file);
        assertThat(ConfigArchive.readPrefs(file)).isEqualTo(exported);
    }

    // Class allow-list when reading prefs.

    private File serialise(Object object) throws Exception {
        File file = tmp.newFile();
        try (java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(new java.io.FileOutputStream(file))) {
            out.writeObject(object);
        }
        return file;
    }

    @Test
    public void readPrefs_rejectsClassOutsideAllowList() throws Exception {
        Map<String, Object> withList = new HashMap<>();
        withList.put("list", new java.util.ArrayList<>(Arrays.asList("a")));
        File listFile = serialise(withList);
        try {
            ConfigArchive.readPrefs(listFile);
            throw new AssertionError("ArrayList value was accepted");
        } catch (java.io.InvalidClassException expected) {
            assertThat(expected.getMessage()).contains("java.util.ArrayList");
        }

        File dateFile = serialise(new Date());
        try {
            ConfigArchive.readPrefs(dateFile);
            throw new AssertionError("Date was accepted");
        } catch (java.io.InvalidClassException expected) {
            assertThat(expected.getMessage()).contains("java.util.Date");
        }
    }

    @Test
    public void readPrefs_rejectsNonMapTopLevel() throws Exception {
        File file = serialise(new HashSet<>(Arrays.asList("a")));
        try {
            ConfigArchive.readPrefs(file);
            throw new AssertionError("Top-level set was accepted");
        } catch (java.io.InvalidClassException expected) {
            // Rejected.
        }
    }

    /** The classic HashSet hash-cost bomb: reading it unguarded takes about 2^depth hashCode calls. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Set nestedSetBomb(int depth) {
        Set root = new HashSet();
        Set s1 = root;
        Set s2 = new HashSet();
        for (int i = 0; i < depth; i++) {
            Set t1 = new HashSet();
            Set t2 = new HashSet();
            t1.add("x");
            s1.add(t1);
            s1.add(t2);
            s2.add(t1);
            s2.add(t2);
            s1 = t1;
            s2 = t2;
        }
        return root;
    }

    @Test(timeout = 10_000)
    public void readPrefs_refusesNestedSetsBeforeTheyHang() throws Exception {
        Map<String, Object> raw = new HashMap<>();
        raw.put("bomb", nestedSetBomb(100));
        try {
            ConfigArchive.readPrefs(serialise(raw));
            throw new AssertionError("Nested sets were accepted");
        } catch (java.io.InvalidObjectException expected) {
            assertThat(expected.getMessage()).contains("set");
        }
    }

    @Test
    public void readPrefs_refusesMapInsideMap() throws Exception {
        Map<String, Object> inner = new HashMap<>();
        inner.put("a", "b");
        Map<String, Object> raw = new HashMap<>();
        raw.put("inner", inner);
        try {
            ConfigArchive.readPrefs(serialise(raw));
            throw new AssertionError("Map inside a map was accepted");
        } catch (java.io.InvalidObjectException expected) {
            assertThat(expected.getMessage()).contains("map");
        }
    }

    @Test
    public void readPrefs_refusesOversizedFile() throws Exception {
        File file = tmp.newFile();
        Files.write(file.toPath(), new byte[(int) ConfigArchive.MAX_PREFS_BYTES + 1]);
        try {
            ConfigArchive.readPrefs(file);
            throw new AssertionError("Oversized prefs file was read");
        } catch (java.io.IOException expected) {
            assertThat(expected.getMessage()).contains("too large");
        }
    }

    @Test
    public void extractAll_refusesAnArchiveLargerThanTheFreeSpace() throws Exception {
        zip.getParentFile().mkdirs();
        ConfigArchive.writeZip(zip, includes(), "pw");
        File dest = tmp.newFolder("restore-full");
        try {
            ConfigArchive.extractAll(zip, "pw", dest, 10);
            throw new AssertionError("Archive larger than the free space was extracted");
        } catch (ConfigArchive.NotEnoughSpaceException expected) {
            assertThat(expected.getMessage()).contains("free");
        }
        assertThat(dest.list()).isEmpty();
    }

    @Test
    public void readPrefs_dropsNonStringKeys() throws Exception {
        Map<Object, Object> raw = new HashMap<>();
        raw.put(5, "x");
        raw.put(null, "n");
        raw.put("ok", "y");
        Map<String, Object> read = ConfigArchive.readPrefs(serialise(raw));
        assertThat(ConfigArchive.importablePrefs(read).keySet()).containsExactly("ok");
        assertThat(read.keySet()).containsExactly("ok");
    }

    @Test
    public void restorePrefs_replacesEverythingWithTheSnapshot() {
        SharedPreferences prefs = realPrefs();
        prefs.edit().putString("stale", "old").commit();
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("kept", "yes");
        snapshot.put("flag", true);
        snapshot.put(Constants.PREF_WIFI_SSID_WHITELIST, new HashSet<>(Arrays.asList("\"Home\"")));

        assertThat(ConfigArchive.restorePrefs(prefs, snapshot)).isTrue();

        assertThat(prefs.getAll()).isEqualTo(snapshot);
    }

    @Test
    public void setWithNullItem_isKeptLikeBefore() {
        // Earlier releases imported such a set as-is (the old asSet helper kept nulls).
        Set<String> withNull = new HashSet<>(Arrays.asList("\"Home\"", null));
        Map<String, Object> raw = new HashMap<>();
        raw.put(Constants.PREF_WIFI_SSID_WHITELIST, withNull);
        Map<String, Object> importable = ConfigArchive.importablePrefs(raw);
        assertThat(importable).containsKey(Constants.PREF_WIFI_SSID_WHITELIST);

        SharedPreferences prefs = realPrefs();
        assertThat(ConfigArchive.applyPrefs(prefs.edit(), importable, "", "", Collections.emptyMap())).isTrue();
        assertThat(prefs.getStringSet(Constants.PREF_WIFI_SSID_WHITELIST, null)).containsExactly("\"Home\"", null);
    }

    @Test
    public void importablePrefs_dropsEveryDeprecatedAndCacheKey() {
        Map<String, Object> raw = new HashMap<>();
        for (String key : DROPPED_KEYS) {
            raw.put(key, "x");
        }
        raw.put("run_on_wifi", true);
        Map<String, Object> importable = ConfigArchive.importablePrefs(raw);
        assertThat(DROPPED_KEYS).hasSize(21);
        assertThat(importable.keySet()).containsExactly("run_on_wifi");
    }

    @Test
    public void importablePrefs_dropsUnknownValueType() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("date", new Date());
        raw.put("mixed_set", new HashSet<Object>(Arrays.asList("a", 1)));
        raw.put("ok", "yes");
        assertThat(ConfigArchive.importablePrefs(raw).keySet()).containsExactly("ok");
    }

    @Test
    public void applyPrefs_clearsOldKeys_andKeepsBackupPathAndPassword() {
        SharedPreferences prefs = realPrefs();
        prefs.edit().putString("stale", "old").commit();
        Map<String, Object> importable = new HashMap<>();
        importable.put("run_on_wifi", false);
        importable.put(Constants.PREF_WIFI_SSID_WHITELIST, new HashSet<>(Arrays.asList("\"Home\"")));
        importable.put(Constants.PREF_BACKUP_PASSWORD, "from-backup");

        assertThat(ConfigArchive.applyPrefs(prefs.edit(), importable, "keep/path", "keep-pw",
                Collections.emptyMap())).isTrue();

        assertThat(prefs.contains("stale")).isFalse();
        assertThat(prefs.getBoolean("run_on_wifi", true)).isFalse();
        assertThat(prefs.getStringSet(Constants.PREF_WIFI_SSID_WHITELIST, null)).containsExactly("\"Home\"");
        assertThat(prefs.getString(Constants.PREF_BACKUP_REL_PATH_TO_ZIP, null)).isEqualTo("keep/path");
        assertThat(prefs.getString(Constants.PREF_BACKUP_PASSWORD, null)).isEqualTo("keep-pw");
    }

    @Test
    public void importablePrefs_dropsStatusKeys() {
        Map<String, Object> raw = new HashMap<>();
        raw.put(AutoBackupPrefs.KEY_LAST_SUCCESS, 9L);
        raw.put(AutoBackupPrefs.KEY_LAST_FAILURE, "1;CHECK_FAILED");
        raw.put(AutoBackupPrefs.KEY_LAST_HASH, "archive");
        raw.put(AutoBackupPrefs.KEY_ENABLED, true);
        assertThat(ConfigArchive.importablePrefs(raw).keySet()).containsExactly(AutoBackupPrefs.KEY_ENABLED);
    }
}
