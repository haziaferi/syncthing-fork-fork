package com.nutomic.syncthingandroid.backup;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assume.assumeFalse;

import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.service.Constants;
import com.nutomic.syncthingandroid.util.ConfigArchive;
import com.nutomic.syncthingandroid.util.ConfigImporterTest;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** R13's last failure row: a backup is written, but an old one cannot be deleted. */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class AutoBackupRetentionFailureTest {

    /** 2025-11-23T12:13:20Z. */
    private static final long T0 = 1763900000000L;
    private static final long MINUTE = 60 * 1000L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** Retention as it answers when an old backup cannot be deleted (see the last test). */
    @Implements(BackupFolder.class)
    public static class OldBackupsStay {
        @Implementation
        public static boolean prune(File folder, long nowMillis, String tag, File keep) {
            return false;
        }
    }

    private static void write(File file, String content) throws Exception {
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    // SPEC:auto-config-backup:R13
    // SPEC:auto-config-backup:R10
    @Test
    @Config(shadows = OldBackupsStay.class)
    public void run_oldBackupsCannotBeDeleted_keepsTheNewBackupAndRecordsWhy() throws Exception {
        File filesDir = tmp.newFolder("files");
        write(new File(filesDir, Constants.CONFIG_FILE), ConfigImporterTest.VALID_CONFIG);
        write(new File(filesDir, Constants.PUBLIC_KEY_FILE), DeviceTagTest.fixtureCertPem());
        write(new File(filesDir, Constants.PRIVATE_KEY_FILE), "KEY");
        SharedPreferences prefs =
                PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext());
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "pw").commit();
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isTrue();
        File storage = tmp.newFolder("storage");

        AutoBackupWriter.Outcome outcome = new AutoBackupWriter(
                filesDir, storage, prefs, () -> T0, true, ConfigArchive::writeZip).run();

        assertThat(outcome).isEqualTo(AutoBackupWriter.Outcome.WRITTEN);
        AutoBackupPrefs.Failure failure = AutoBackupPrefs.lastFailure(prefs);
        assertThat(failure).isNotNull();
        assertThat(failure.reason).isEqualTo(AutoBackupPrefs.FailureReason.RETENTION_FAILED);
        assertThat(failure.timeMillis).isEqualTo(T0);
        assertThat(prefs.getLong(AutoBackupPrefs.KEY_LAST_SUCCESS, 0L)).isEqualTo(T0);
        assertThat(BackupFolder.list(new File(storage, AutoBackupPrefs.DEFAULT_REL_FOLDER))).hasSize(1);
    }

    // SPEC:auto-config-backup:R11
    @Test
    public void prune_oldBackupCannotBeDeleted_saysSo() throws Exception {
        File folder = tmp.newFolder("auto");
        File oldest = null;
        File newest = null;
        for (int i = 0; i <= BackupFolder.KEEP; i++) {
            newest = BackupFolderTest.create(
                    BackupFolder.nextFile(folder, DeviceTagTest.FIXTURE_TAG, T0 + i * MINUTE));
            if (oldest == null) {
                oldest = newest;
            }
        }
        // Windows deletes no file that is open; elsewhere a read-only folder keeps its files.
        try (RandomAccessFile open = new RandomAccessFile(oldest, "r")) {
            folder.setWritable(false);
            assumeFalse("this user can write to a read-only folder (root?)",
                    !System.getProperty("os.name").startsWith("Windows") && folder.canWrite());

            assertThat(BackupFolder.prune(folder, T0 + 10 * MINUTE, DeviceTagTest.FIXTURE_TAG, newest)).isFalse();

            assertThat(oldest.exists()).isTrue();
        } finally {
            folder.setWritable(true);
        }

        assertThat(BackupFolder.prune(folder, T0 + 10 * MINUTE, DeviceTagTest.FIXTURE_TAG, newest)).isTrue();
        assertThat(oldest.exists()).isFalse();
    }
}
