package com.nutomic.syncthingandroid.service;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.model.Folder;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

/** The forced cleanup of old versions gives every folder its own interval back. */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class VersioningCleanupTest {

    private Context ctx;
    private VersioningCleanup cleanup;

    private final Folder daily = folder("daily", "staggered", 86400);
    private final Folder hourly = folder("hourly", "simple", 3600);
    private final Folder off = folder("off", "trashcan", 0);
    private final Folder unversioned = folder("unversioned", "", 7200);
    private final List<Folder> folders = Arrays.asList(daily, hourly, off, unversioned);

    @Before
    public void setUp() {
        ctx = ApplicationProvider.getApplicationContext();
        cleanup = new VersioningCleanup(ctx);
    }

    private static Folder folder(String id, String type, int intervalS) {
        Folder folder = new Folder();
        folder.id = id;
        folder.versioning = new Folder.Versioning();
        folder.versioning.type = type;
        folder.versioning.cleanupIntervalS = intervalS;
        return folder;
    }

    private static List<Integer> intervals(List<Folder> folders) {
        return folders.stream().map(folder -> folder.versioning.cleanupIntervalS).toList();
    }

    @Test
    public void force_lowersTheIntervalOnlyWhereOldVersionsAreKept() {
        assertThat(cleanup.force(folders)).isTrue();
        assertThat(intervals(folders)).containsExactly(2, 2, 2, 7200).inOrder();
    }

    @Test
    public void force_withoutVersioning_changesNothing() {
        assertThat(cleanup.force(List.of(unversioned))).isFalse();
        assertThat(unversioned.versioning.cleanupIntervalS).isEqualTo(7200);
    }

    @Test
    public void restore_givesEveryFolderItsOwnIntervalBack() {
        cleanup.force(folders);
        assertThat(cleanup.restore(folders)).isTrue();
        assertThat(intervals(folders)).containsExactly(86400, 3600, 0, 7200).inOrder();
        assertThat(cleanup.restore(folders)).isFalse();
    }

    @Test
    public void stopWithinTheTenSeconds_nextStartRestoresTheOwnIntervals() {
        cleanup.force(folders);

        // Nothing restored them: the process ended and the next one reads 2 from config.xml.
        assertThat(new VersioningCleanup(ctx).restore(folders)).isTrue();
        assertThat(intervals(folders)).containsExactly(86400, 3600, 0, 7200).inOrder();
    }

    @Test
    public void leftoverWithoutARecord_getsSyncthingsDefault() {
        // Left by a version of the app that lowered every folder's interval and kept no record.
        Folder left = folder("left", "simple", 2);
        Folder leftUnversioned = folder("left-unversioned", "", 2);
        assertThat(cleanup.restore(Arrays.asList(left, leftUnversioned))).isTrue();
        assertThat(intervals(Arrays.asList(left, leftUnversioned))).containsExactly(3600, 3600);
    }

    @Test
    public void force_withLeftover_doesNotRecordTheForcedIntervalAsTheFoldersOwn() {
        cleanup.force(folders);
        cleanup.force(folders);
        cleanup.restore(folders);
        assertThat(intervals(folders)).containsExactly(86400, 3600, 0, 7200).inOrder();
    }

    @Test
    public void intervalChangedDuringTheForcedCleanup_isKept() {
        cleanup.force(folders);
        daily.versioning.cleanupIntervalS = 600;
        cleanup.restore(folders);
        assertThat(daily.versioning.cleanupIntervalS).isEqualTo(600);
    }

    @Test
    public void newVersioning_hasSyncthingsDefaultInterval() {
        // 0 would turn the cleanup of a folder created in the app off.
        assertThat(new Folder.Versioning().cleanupIntervalS).isEqualTo(3600);
    }
}
