package com.nutomic.syncthingandroid.activities;

import static com.google.common.truth.Truth.assertThat;

import static org.robolectric.Shadows.shadowOf;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.nutomic.syncthingandroid.DaggerComponent;
import com.nutomic.syncthingandroid.DaggerDaggerComponent;
import com.nutomic.syncthingandroid.R;
import com.nutomic.syncthingandroid.SyncthingApp;
import com.nutomic.syncthingandroid.SyncthingModule;
import com.nutomic.syncthingandroid.model.Folder;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPausedAsyncTask;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/** The share screen offers the name that SharedFileName gives, and says so if it can't copy the file. */
@RunWith(RobolectricTestRunner.class)
@Config(application = ShareActivityNameTest.InjectingApp.class, sdk = 37)
public class ShareActivityNameTest {

    private static final String AUTHORITY = "test.shared.files";

    /** Injects activities without starting what the real app starts. */
    public static class InjectingApp extends SyncthingApp {
        @Override
        public void onCreate() {
        }

        @Override
        public DaggerComponent component() {
            return DaggerDaggerComponent.builder().syncthingModule(new SyncthingModule(this)).build();
        }
    }

    @Rule
    public final TemporaryFolder synced = new TemporaryFolder();

    private NamingProvider provider;

    @Before
    public void setUp() {
        provider = Robolectric.buildContentProvider(NamingProvider.class).create(AUTHORITY).get();
    }

    @Test
    public void oneFile_offersTheDisplayName() {
        provider.name = "holiday.png";

        assertThat(offeredNames("content://" + AUTHORITY + "/media/1234")).isEqualTo("holiday.png");
    }

    @Test
    public void oneFile_nameWithSeparators_cannotLeaveTheFolder() {
        provider.name = "../../holiday.png";

        assertThat(offeredNames("content://" + AUTHORITY + "/media/1234"))
                .isEqualTo(".._.._holiday.png");
    }

    @Test
    public void oneFile_providerRefuses_offersTheLastPathSegment() {
        provider.refuses = true;

        assertThat(offeredNames("content://" + AUTHORITY + "/media/holiday.png"))
                .isEqualTo("holiday.png");
    }

    @Test
    public void twoFilesWithoutAnyName_getTwoNames() {
        String[] names = offeredNames("content://" + AUTHORITY, "content://" + AUTHORITY + "/")
                .split("\n");

        assertThat(names).hasLength(2);
        assertThat(names[0]).matches("shared-\\d+");
        assertThat(names[1]).matches("shared-\\d+");
        assertThat(names[0]).isNotEqualTo(names[1]);
    }

    @Test
    public void share_providerRefuses_saysThatSharingFailed() {
        provider.refuses = true;

        assertSharingFails("content://" + AUTHORITY + "/media/holiday.png");
    }

    @Test
    public void share_addressWithoutAPath_andNoStream_saysThatSharingFailed() {
        assertSharingFails("content://" + AUTHORITY);
    }

    /** Taps Share with a folder chosen; a crash in the copy reaches the test. */
    private void assertSharingFails(String address) {
        ShadowPausedAsyncTask.overrideExecutor(Runnable::run);
        ShareActivity activity = open(address);
        Folder folder = new Folder();
        folder.id = "photos";
        folder.path = synced.getRoot().getPath();
        ((Spinner) activity.findViewById(R.id.folders)).setAdapter(new ArrayAdapter<>(
                activity, android.R.layout.simple_spinner_item, Collections.singletonList(folder)));

        activity.findViewById(R.id.share_button).performClick();
        shadowOf(Looper.getMainLooper()).idle();

        assertThat(ShadowToast.getTextOfLatestToast())
                .isEqualTo(activity.getString(R.string.copy_exception));
        assertThat(synced.getRoot().list()).isEmpty();
    }

    private static String offeredNames(String... addresses) {
        return ((TextView) open(addresses).findViewById(R.id.name)).getText().toString();
    }

    private static ShareActivity open(String... addresses) {
        ArrayList<Uri> uris = new ArrayList<>();
        for (String address : Arrays.asList(addresses)) {
            uris.add(Uri.parse(address));
        }
        Context context = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(context, ShareActivity.class);
        if (uris.size() == 1) {
            intent.setAction(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            intent.setAction(Intent.ACTION_SEND_MULTIPLE)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        return Robolectric.buildActivity(ShareActivity.class, intent).create().get();
    }

    private static final class NamingProvider extends ContentProvider {

        String name;
        boolean refuses;

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                            String sortOrder) {
            if (refuses) {
                throw new SecurityException("no grant");
            }
            MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});
            if (name != null) {
                cursor.addRow(new Object[]{name});
            }
            return cursor;
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        /** Null as from a provider that cannot find the file but throws nothing. */
        @Override
        public AssetFileDescriptor openAssetFile(Uri uri, String mode) {
            if (refuses) {
                throw new SecurityException("no grant");
            }
            return null;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int delete(Uri uri, String selection, String[] selectionArgs) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
            throw new UnsupportedOperationException();
        }
    }
}
