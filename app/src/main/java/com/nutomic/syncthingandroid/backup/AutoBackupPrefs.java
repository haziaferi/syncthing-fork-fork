package com.nutomic.syncthingandroid.backup;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.nutomic.syncthingandroid.activities.ShareActivity;
import com.nutomic.syncthingandroid.service.Constants;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Settings and status of the automatic config backup (spec R15, R16, R22).
 * Every write uses commit(), so a job that ends right after still saves it.
 */
public final class AutoBackupPrefs {

    public static final String KEY_ENABLED = "auto_backup_enabled";
    public static final String KEY_REL_FOLDER = "auto_backup_rel_folder";
    /** Long, epoch ms of the last good backup. */
    public static final String KEY_LAST_SUCCESS = "auto_backup_last_success";
    /** String {@code <epoch ms>;<reason name>;<last success it follows>}; earlier versions left the last part out. */
    public static final String KEY_LAST_FAILURE = "auto_backup_last_failure";
    public static final String KEY_LAST_HASH = "auto_backup_last_hash";
    /** Long, epoch ms of the last good manual export. */
    public static final String KEY_EXPORT_LAST_SUCCESS = "manual_export_last_success";
    /** String {@code <epoch ms>;<EXPORT|RESTORE>;<reason name or OTHER>}. */
    public static final String KEY_EXPORT_LAST_FAILURE = "manual_export_last_failure";
    public static final String DEFAULT_REL_FOLDER = "backups/syncthing/auto";

    /** Device-specific status: left out of backups, never overwritten by an import. */
    public static final Set<String> STATUS_KEYS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList(KEY_LAST_SUCCESS, KEY_LAST_FAILURE, KEY_LAST_HASH,
                    KEY_EXPORT_LAST_SUCCESS, KEY_EXPORT_LAST_FAILURE)));

    /** Keys the app writes while it runs (R22), besides the status keys. */
    private static final Set<String> RUNTIME_KEYS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList(
                    Constants.PREF_EVENT_PROCESSOR_LAST_SYNC_ID,
                    Constants.PREF_LAST_RUN_TIME,
                    Constants.PREF_APP_START_COUNTER,
                    Constants.PREF_DEBUG_FACILITIES_AVAILABLE,
                    Constants.PREF_LAST_BINARY_VERSION,
                    Constants.PREF_BTNSTATE_FORCE_START_STOP,
                    ShareActivity.PREF_PREVIOUSLY_SELECTED_SYNCTHING_FOLDER)));

    public enum FailureReason {
        FOLDER_NOT_WRITABLE,
        NO_STORAGE_ACCESS,
        OUT_OF_SPACE,
        CHECK_FAILED,
        PASSWORD_REMOVED,
        RETENTION_FAILED,
        /** A restore only: the export file is not encrypted while a backup password is set. */
        EXPORT_NOT_ENCRYPTED
    }

    public static final class Failure {
        public final long timeMillis;
        public final FailureReason reason;
        /** The last success as it was when this failed (0 for none); null when an earlier version stored it. */
        @Nullable
        public final Long afterSuccess;

        Failure(long timeMillis, FailureReason reason, @Nullable Long afterSuccess) {
            this.timeMillis = timeMillis;
            this.reason = reason;
            this.afterSuccess = afterSuccess;
        }
    }

    /** Which manual operation failed. */
    public enum ManualOp {
        EXPORT,
        RESTORE
    }

    /** Stored in place of a reason when a restore failed on the password. */
    private static final String WRONG_PASSWORD = "WRONG_PASSWORD";

    public static final class ManualFailure {
        public final long time;
        public final ManualOp op;
        /** Null for another reason, and when {@link #wrongPassword} is true. */
        @Nullable
        public final FailureReason reason;
        /** The file did not open with the password (a restore only). */
        public final boolean wrongPassword;

        ManualFailure(long time, ManualOp op, @Nullable FailureReason reason, boolean wrongPassword) {
            this.time = time;
            this.op = op;
            this.reason = reason;
            this.wrongPassword = wrongPassword;
        }
    }

    private AutoBackupPrefs() {
    }

    public static boolean isRuntimeKey(@Nullable String key) {
        if (key == null) {
            return false;
        }
        return RUNTIME_KEYS.contains(key)
                || STATUS_KEYS.contains(key)
                || key.startsWith(Constants.PREF_CACHE_DEVICE_LASTSEEN_PREFIX)
                || key.startsWith(ShareActivity.PREF_FOLDER_SAVED_SUBDIRECTORY);
    }

    public static boolean isEnabled(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_ENABLED, false);
    }

    /**
     * Turns the feature on or off. Turning it on is refused while no backup
     * password is set (R05).
     *
     * @return false if refused.
     */
    public static boolean setEnabled(SharedPreferences prefs, boolean on) {
        if (on && prefs.getString(Constants.PREF_BACKUP_PASSWORD, "").isEmpty()) {
            return false;
        }
        prefs.edit().putBoolean(KEY_ENABLED, on).commit();
        return true;
    }

    public static File backupFolder(SharedPreferences prefs, File sharedStorageRoot) {
        String rel = prefs.getString(KEY_REL_FOLDER, DEFAULT_REL_FOLDER);
        if (rel == null || rel.isEmpty()) {
            rel = DEFAULT_REL_FOLDER;
        }
        return new File(sharedStorageRoot, rel);
    }

    /** Also clears the last failure, unless the password was removed during the run (R19). */
    public static void recordSuccess(SharedPreferences prefs, long timeMillis, String hash) {
        SharedPreferences.Editor editor = prefs.edit()
                .putLong(KEY_LAST_SUCCESS, timeMillis)
                .putString(KEY_LAST_HASH, hash);
        if (!isPasswordStillRemoved(prefs, lastFailure(prefs))) {
            editor.remove(KEY_LAST_FAILURE);
        }
        editor.commit();
    }

    /** PASSWORD_REMOVED holds until a password is set: a run that began before cannot fix it. */
    private static boolean isPasswordStillRemoved(SharedPreferences prefs, @Nullable Failure failure) {
        return failure != null && failure.reason == FailureReason.PASSWORD_REMOVED
                && prefs.getString(Constants.PREF_BACKUP_PASSWORD, "").isEmpty();
    }

    /** Keeps PASSWORD_REMOVED while no password is set: automatic backup is off until then (R19). */
    public static void recordFailure(SharedPreferences prefs, long timeMillis, FailureReason reason) {
        if (reason != FailureReason.PASSWORD_REMOVED && isPasswordStillRemoved(prefs, lastFailure(prefs))) {
            return;
        }
        prefs.edit().putString(KEY_LAST_FAILURE,
                timeMillis + ";" + reason.name() + ";" + prefs.getLong(KEY_LAST_SUCCESS, 0L)).commit();
    }

    /**
     * Clears the last failure after a run that found this content already backed up. Old backups
     * that could not be removed are still there after such a run, so RETENTION_FAILED stays.
     */
    public static void clearFixedFailure(SharedPreferences prefs) {
        Failure failure = lastFailure(prefs);
        if (failure != null && failure.reason != FailureReason.RETENTION_FAILED
                && !isPasswordStillRemoved(prefs, failure)) {
            prefs.edit().remove(KEY_LAST_FAILURE).commit();
        }
    }

    @Nullable
    public static Failure lastFailure(SharedPreferences prefs) {
        String value = prefs.getString(KEY_LAST_FAILURE, null);
        if (value == null) {
            return null;
        }
        String[] parts = value.split(";", -1);
        if (parts.length < 2) {
            return null;
        }
        try {
            long time = Long.parseLong(parts[0]);
            FailureReason reason = FailureReason.valueOf(parts[1]);
            return new Failure(time, reason, parts.length > 2 ? Long.valueOf(parts[2]) : null);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Clears an export failure only; a failed restore stays. */
    public static void recordExportSuccess(SharedPreferences prefs, long timeMillis) {
        SharedPreferences.Editor editor = prefs.edit().putLong(KEY_EXPORT_LAST_SUCCESS, timeMillis);
        ManualFailure failure = lastManualFailure(prefs);
        if (failure != null && failure.op == ManualOp.EXPORT) {
            editor.remove(KEY_EXPORT_LAST_FAILURE);
        }
        editor.commit();
    }

    /** Stores {@code <millis>;<OP>;<REASON>}; a null reason is stored as OTHER. */
    public static void recordManualFailure(SharedPreferences prefs, long timeMillis, ManualOp op,
                                           @Nullable FailureReason reason) {
        prefs.edit().putString(KEY_EXPORT_LAST_FAILURE,
                timeMillis + ";" + op.name() + ";" + (reason == null ? "OTHER" : reason.name())).commit();
    }

    /** Stores {@code <millis>;RESTORE;WRONG_PASSWORD}: the export file did not open with the password. */
    public static void recordRestoreWrongPassword(SharedPreferences prefs, long timeMillis) {
        prefs.edit().putString(KEY_EXPORT_LAST_FAILURE,
                timeMillis + ";" + ManualOp.RESTORE.name() + ";" + WRONG_PASSWORD).commit();
    }

    /** Clears a restore failure only; a failed export stays. */
    public static void recordRestoreFromFileSuccess(SharedPreferences prefs) {
        ManualFailure failure = lastManualFailure(prefs);
        if (failure != null && failure.op == ManualOp.RESTORE) {
            prefs.edit().remove(KEY_EXPORT_LAST_FAILURE).commit();
        }
    }

    @Nullable
    public static ManualFailure lastManualFailure(SharedPreferences prefs) {
        String value = prefs.getString(KEY_EXPORT_LAST_FAILURE, null);
        if (value == null) {
            return null;
        }
        String[] parts = value.split(";", -1);
        if (parts.length != 3) {
            return null;
        }
        try {
            long time = Long.parseLong(parts[0]);
            ManualOp op = ManualOp.valueOf(parts[1]);
            if (WRONG_PASSWORD.equals(parts[2])) {
                return new ManualFailure(time, op, null, true);
            }
            FailureReason reason = "OTHER".equals(parts[2]) ? null : FailureReason.valueOf(parts[2]);
            return new ManualFailure(time, op, reason, false);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
