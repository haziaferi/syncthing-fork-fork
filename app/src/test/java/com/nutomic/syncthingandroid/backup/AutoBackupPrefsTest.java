package com.nutomic.syncthingandroid.backup;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import android.app.job.JobScheduler;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.service.Constants;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class AutoBackupPrefsTest {

    private SharedPreferences prefs;

    @Before
    public void setUp() {
        prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext());
        prefs.edit().clear().commit();
    }

    // SPEC:auto-config-backup:R15
    @Test
    public void isEnabled_freshPrefs_isFalse() {
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isFalse();
    }

    // SPEC:auto-config-backup:R05
    @Test
    public void setEnabled_withoutPassword_isRefused() {
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isFalse();
        assertThat(prefs.contains(AutoBackupPrefs.KEY_ENABLED)).isFalse();

        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "pw").commit();
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isTrue();
        assertThat(AutoBackupPrefs.isEnabled(prefs)).isTrue();
    }

    // SPEC:auto-config-backup:R22 (PreferenceWritesTest looks for keys missing from this list.)
    @Test
    public void isRuntimeKey_trueForEachKeyOfTheTable() {
        String[] runtime = {
                Constants.PREF_EVENT_PROCESSOR_LAST_SYNC_ID,
                Constants.PREF_LAST_RUN_TIME,
                Constants.PREF_APP_START_COUNTER,
                Constants.PREF_CACHE_DEVICE_LASTSEEN_PREFIX + "ABC-123",
                Constants.PREF_DEBUG_FACILITIES_AVAILABLE,
                Constants.PREF_LAST_BINARY_VERSION,
                Constants.PREF_BTNSTATE_FORCE_START_STOP,
                "previously_selected_syncthing_folder",
                "saved_sub_directory_abcd-1234",
                AutoBackupPrefs.KEY_LAST_SUCCESS,
                AutoBackupPrefs.KEY_LAST_FAILURE,
                AutoBackupPrefs.KEY_LAST_HASH,
                AutoBackupPrefs.KEY_EXPORT_LAST_SUCCESS,
                AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE,
        };
        for (String key : runtime) {
            assertWithMessage(key).that(AutoBackupPrefs.isRuntimeKey(key)).isTrue();
        }
        String[] user = {
                Constants.PREF_RUN_ON_WIFI,
                Constants.PREF_BACKUP_PASSWORD,
                AutoBackupPrefs.KEY_ENABLED,
                AutoBackupPrefs.KEY_REL_FOLDER,
        };
        for (String key : user) {
            assertWithMessage(key).that(AutoBackupPrefs.isRuntimeKey(key)).isFalse();
        }
        assertThat(AutoBackupPrefs.isRuntimeKey(null)).isFalse();
    }

    // SPEC:auto-config-backup:R09
    @Test
    public void backupFolder_defaultAndChanged() {
        File root = new File("root");
        assertThat(AutoBackupPrefs.backupFolder(prefs, root))
                .isEqualTo(new File(root, "backups/syncthing/auto"));

        prefs.edit().putString(AutoBackupPrefs.KEY_REL_FOLDER, "x/y").commit();
        assertThat(AutoBackupPrefs.backupFolder(prefs, root)).isEqualTo(new File(root, "x/y"));

        prefs.edit().putString(AutoBackupPrefs.KEY_REL_FOLDER, "").commit();
        assertThat(AutoBackupPrefs.backupFolder(prefs, root))
                .isEqualTo(new File(root, AutoBackupPrefs.DEFAULT_REL_FOLDER));
    }

    @Test
    public void recordFailure_roundTrips() {
        AutoBackupPrefs.recordFailure(prefs, 1234L, AutoBackupPrefs.FailureReason.OUT_OF_SPACE);
        AutoBackupPrefs.Failure failure = AutoBackupPrefs.lastFailure(prefs);
        assertThat(failure).isNotNull();
        assertThat(failure.timeMillis).isEqualTo(1234L);
        assertThat(failure.reason).isEqualTo(AutoBackupPrefs.FailureReason.OUT_OF_SPACE);

        prefs.edit().putString(AutoBackupPrefs.KEY_LAST_FAILURE, "1234;NO_SUCH_REASON").commit();
        assertThat(AutoBackupPrefs.lastFailure(prefs)).isNull();
        prefs.edit().putString(AutoBackupPrefs.KEY_LAST_FAILURE, "garbage").commit();
        assertThat(AutoBackupPrefs.lastFailure(prefs)).isNull();
    }

    // SPEC:auto-config-backup:R16
    @Test
    public void exportStatusKeys_areStatusKeys() {
        assertThat(AutoBackupPrefs.KEY_EXPORT_LAST_SUCCESS).isEqualTo("manual_export_last_success");
        assertThat(AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE).isEqualTo("manual_export_last_failure");
        assertThat(AutoBackupPrefs.STATUS_KEYS).containsAtLeast(
                AutoBackupPrefs.KEY_EXPORT_LAST_SUCCESS, AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE);
        assertThat(AutoBackupPrefs.isRuntimeKey(AutoBackupPrefs.KEY_EXPORT_LAST_SUCCESS)).isTrue();
        assertThat(AutoBackupPrefs.isRuntimeKey(AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE)).isTrue();
    }

    // SPEC:auto-config-backup:R22
    @Test
    public void exportStatusKeys_doNotScheduleABackup() {
        Context context = ApplicationProvider.getApplicationContext();
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        jobs.cancelAll();
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "pw").commit();
        assertThat(AutoBackupPrefs.setEnabled(prefs, true)).isTrue();
        AutoBackupScheduler.cancel(context);
        Clock clock = () -> 1763900000000L;

        AutoBackupPrefs.recordExportSuccess(prefs, 1000L);
        AutoBackupScheduler.onPreferenceChanged(context, prefs,
                AutoBackupPrefs.KEY_EXPORT_LAST_SUCCESS, clock);
        AutoBackupPrefs.recordManualFailure(prefs, 2000L, AutoBackupPrefs.ManualOp.EXPORT,
                AutoBackupPrefs.FailureReason.OUT_OF_SPACE);
        AutoBackupScheduler.onPreferenceChanged(context, prefs,
                AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE, clock);

        assertThat(AutoBackupSchedulerTest.pendingBackup(jobs)).isNull();
    }

    @Test
    public void manualFailure_roundTripsWithNullReasonAsOther() {
        assertThat(AutoBackupPrefs.lastManualFailure(prefs)).isNull();
        AutoBackupPrefs.recordManualFailure(prefs, 77L, AutoBackupPrefs.ManualOp.RESTORE, null);
        assertThat(prefs.getString(AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE, null))
                .isEqualTo("77;RESTORE;OTHER");
        AutoBackupPrefs.ManualFailure failure = AutoBackupPrefs.lastManualFailure(prefs);
        assertThat(failure.time).isEqualTo(77L);
        assertThat(failure.op).isEqualTo(AutoBackupPrefs.ManualOp.RESTORE);
        assertThat(failure.reason).isNull();

        prefs.edit().putString(AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE, "garbage").commit();
        assertThat(AutoBackupPrefs.lastManualFailure(prefs)).isNull();
        prefs.edit().putString(AutoBackupPrefs.KEY_EXPORT_LAST_FAILURE, "5;NOPE;OTHER").commit();
        assertThat(AutoBackupPrefs.lastManualFailure(prefs)).isNull();
    }
}
