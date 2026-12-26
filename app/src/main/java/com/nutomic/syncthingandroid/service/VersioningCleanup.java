package com.nutomic.syncthingandroid.service;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import com.nutomic.syncthingandroid.model.Folder;

import java.util.List;

/**
 * Forces the cleanup of old file versions and gives each folder its own interval back (fork).
 *
 * Syncthing first cleans one whole cleanup interval after a folder started, and remembers nothing
 * across restarts. With sessions shorter than the interval it never cleans, so {@link RestApi}
 * lowers the interval for some seconds. A folder's own interval is on disk before that, because
 * Syncthing or the app may stop while the lowered one is in config.xml.
 */
final class VersioningCleanup {

    static final int FORCED_INTERVAL_S = 2;

    /** Syncthing's default, for a forced interval left behind by a version that kept no record. */
    private static final int DEFAULT_INTERVAL_S = 3600;

    /** Folder ID to own interval. In its own file: this device's state, so not part of a backup. */
    private static final String PREFS_NAME = "versioning_cleanup";

    private final SharedPreferences mOwnIntervals;

    VersioningCleanup(Context context) {
        mOwnIntervals = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Lowers the interval of every folder that keeps old versions.
     * Returns if a folder was changed.
     */
    boolean force(List<Folder> folders) {
        boolean changed = restore(folders);
        SharedPreferences.Editor editor = mOwnIntervals.edit().clear();
        for (Folder folder : folders) {
            if (keepsVersions(folder)) {
                editor.putInt(folder.id, folder.versioning.cleanupIntervalS);
            }
        }
        if (!editor.commit()) {
            return changed;
        }
        for (Folder folder : folders) {
            if (keepsVersions(folder)) {
                folder.versioning.cleanupIntervalS = FORCED_INTERVAL_S;
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Gives every folder that has the forced interval its own one back.
     * Returns if a folder was changed.
     */
    boolean restore(List<Folder> folders) {
        boolean changed = false;
        for (Folder folder : folders) {
            if (folder.versioning != null && folder.versioning.cleanupIntervalS == FORCED_INTERVAL_S) {
                folder.versioning.cleanupIntervalS = mOwnIntervals.getInt(folder.id, DEFAULT_INTERVAL_S);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean keepsVersions(Folder folder) {
        return folder.versioning != null && !TextUtils.isEmpty(folder.versioning.type);
    }
}
