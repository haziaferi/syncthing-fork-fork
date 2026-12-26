package com.nutomic.syncthingandroid.util;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import static org.robolectric.Shadows.shadowOf;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import androidx.test.core.app.ApplicationProvider;

import com.google.common.base.Strings;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;

import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class SharedFileNameTest {

    private static final String AUTHORITY = "test.shared.files";
    private static final Uri CONTENT = Uri.parse("content://" + AUTHORITY + "/media/1234");

    private Context context;
    private FakeProvider provider;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        provider = new FakeProvider();
        ShadowContentResolver.registerProviderInternal(AUTHORITY, provider);
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("jpg", "image/jpeg");
    }

    // Content addresses: the provider's display name.

    @Test
    public void content_usesTheDisplayName() {
        provider.answerName("holiday.png");

        assertThat(nameOf(CONTENT)).isEqualTo("holiday.png");
        assertThat(provider.projection).asList().containsExactly(OpenableColumns.DISPLAY_NAME);
    }

    @Test
    public void content_findsTheDisplayNameAmongOtherColumns() {
        MatrixCursor cursor = new MatrixCursor(
                new String[]{OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME});
        cursor.addRow(new Object[]{42L, "holiday.png"});
        provider.cursor = cursor;

        assertThat(nameOf(CONTENT)).isEqualTo("holiday.png");
    }

    // Content addresses without a usable answer: the last path segment.

    @Test
    public void content_nullCursor_usesTheLastPathSegment() {
        provider.cursor = null;

        assertThat(nameOf(CONTENT)).isEqualTo("1234");
    }

    @Test
    public void content_noRow_usesTheLastPathSegment() {
        provider.cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});

        assertThat(nameOf(CONTENT)).isEqualTo("1234");
    }

    @Test
    public void content_noColumn_usesTheLastPathSegment() {
        MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.SIZE});
        cursor.addRow(new Object[]{42L});
        provider.cursor = cursor;

        assertThat(nameOf(CONTENT)).isEqualTo("1234");
    }

    @Test
    public void content_nullOrBlankName_usesTheLastPathSegment() {
        for (String blank : new String[]{null, "", "   ", "\n\t", "\0"}) {
            provider.answerName(blank);

            assertWithMessage("display name <%s>", blank).that(nameOf(CONTENT)).isEqualTo("1234");
        }
    }

    @Test
    public void content_securityException_usesTheLastPathSegment() {
        provider.queryError = new SecurityException("no grant");

        assertThat(nameOf(CONTENT)).isEqualTo("1234");
    }

    @Test
    public void content_otherRuntimeException_usesTheLastPathSegment() {
        provider.queryError = new IllegalArgumentException("unknown column");

        assertThat(nameOf(CONTENT)).isEqualTo("1234");
    }

    @Test
    public void content_unknownProvider_usesTheLastPathSegment() {
        assertThat(nameOf(Uri.parse("content://nobody.home/docs/letter.txt"))).isEqualTo("letter.txt");
    }

    // No last path segment either: "shared" with a number.

    @Test
    public void noPathSegment_isSharedWithADifferentNumberEachTime() {
        Uri bare = Uri.parse("content://" + AUTHORITY);

        String first = nameOf(bare);
        String second = nameOf(bare);

        assertThat(first).matches("shared-\\d+");
        assertThat(second).matches("shared-\\d+");
        assertThat(second).isNotEqualTo(first);
    }

    @Test
    public void noPathSegment_stillGetsTheExtension() {
        provider.type = "image/jpeg";

        assertThat(nameOf(Uri.parse("content://" + AUTHORITY))).matches("shared-\\d+\\.jpg");
    }

    @Test
    public void opaqueAddress_isSharedWithANumber() {
        assertThat(nameOf(Uri.parse("mailto:someone"))).matches("shared-\\d+");
    }

    // File addresses.

    @Test
    public void file_usesTheFilesOwnName() {
        assertThat(nameOf(Uri.parse("file:///sdcard/Download/my%20notes.txt"))).isEqualTo("my notes.txt");
    }

    @Test
    public void file_encodedSeparator_usesOnlyTheFilesOwnName() {
        assertThat(nameOf(Uri.parse("file:///sdcard/Download%2Fnotes.txt"))).isEqualTo("notes.txt");
    }

    @Test
    public void file_root_isSharedWithANumber() {
        assertThat(nameOf(Uri.parse("file:///"))).matches("shared-\\d+");
    }

    // Extension.

    @Test
    public void noExtension_addsTheOneForTheType() {
        provider.answerName("holiday");
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo("holiday.jpg");
    }

    @Test
    public void noExtension_lastPathSegment_addsTheOneForTheType() {
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo("1234.jpg");
    }

    @Test
    public void extensionPresent_isKeptWhateverTheType() {
        provider.answerName("holiday.png");
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo("holiday.png");
    }

    @Test
    public void dotInsideASentence_isNoExtension() {
        provider.answerName("Dr. Smith");
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo("Dr. Smith.jpg");
    }

    @Test
    public void endingWithoutALetter_isNoExtension() {
        provider.type = "image/jpeg";
        for (String name : new String[]{"Report 3.5", "Scan 26.12.2026", "Photo at 10.15.32"}) {
            provider.answerName(name);

            assertWithMessage("display name <%s>", name).that(nameOf(CONTENT)).isEqualTo(name + ".jpg");
        }
    }

    /** Otherwise other devices do not know how to open the file. */
    @Test
    public void endingAndroidDoesNotKnow_isNoExtension() {
        provider.type = "image/jpeg";
        for (String name : new String[]{"Contract.final", "Report 3.5b", "Sig.Rossi"}) {
            provider.answerName(name);

            assertWithMessage("display name <%s>", name).that(nameOf(CONTENT)).isEqualTo(name + ".jpg");
        }
    }

    /** Older Android versions look the extension up as it is written. */
    @Test
    @Config(sdk = 24)
    public void extensionInCapitals_isKept() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("gif", "image/gif");
        provider.answerName("HOLIDAY.GIF");
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo("HOLIDAY.GIF");
    }

    @Test
    public void numberedPart_ofAnUnidentifiedFile_isKept() {
        shadowOf(MimeTypeMap.getSingleton())
                .addExtensionMimeTypeMapping("bin", "application/octet-stream");
        provider.answerName("archive.7z.001");
        provider.type = "application/octet-stream";

        assertThat(nameOf(CONTENT)).isEqualTo("archive.7z.001");
    }

    @Test
    public void unknownEnding_ofAnUnidentifiedFile_isKept() {
        shadowOf(MimeTypeMap.getSingleton())
                .addExtensionMimeTypeMapping("bin", "application/octet-stream");
        provider.answerName("notes.final");
        provider.type = "application/octet-stream";

        assertThat(nameOf(CONTENT)).isEqualTo("notes.final");
    }

    @Test
    public void trailingDot_isNotDoubled() {
        provider.answerName("holiday.");
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo("holiday.jpg");
    }

    @Test
    public void dotFile_isLeftAlone() {
        provider.answerName(".nomedia");
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo(".nomedia");
    }

    @Test
    public void noExtension_unknownType_isLeftAlone() {
        provider.answerName("holiday");
        for (String type : new String[]{null, "application/x-unheard-of"}) {
            provider.type = type;

            assertWithMessage("type <%s>", type).that(nameOf(CONTENT)).isEqualTo("holiday");
        }
    }

    @Test
    public void noExtension_typeLookupFails_isLeftAlone() {
        provider.answerName("holiday");
        provider.typeError = new SecurityException("no grant");

        assertThat(nameOf(CONTENT)).isEqualTo("holiday");
    }

    // Unsafe names.

    @Test
    public void separators_areReplaced() {
        provider.answerName("../../etc\\hosts.txt");

        assertThat(nameOf(CONTENT)).isEqualTo(".._.._etc_hosts.txt");
    }

    @Test
    public void separators_inTheLastPathSegment_areReplaced() {
        assertThat(nameOf(Uri.parse("content://" + AUTHORITY + "/document/DCIM%2Fholiday.png")))
                .isEqualTo("DCIM_holiday.png");
    }

    @Test
    public void nulAndControlCharacters_areReplaced() {
        provider.answerName("a\0b\nc\u001Fd\u007Fe\u0085f.txt");

        assertThat(nameOf(CONTENT)).isEqualTo("a_b_c_d_e_f.txt");
    }

    @Test
    public void dotNames_areNeverReturned() {
        for (String dots : new String[]{".", ".."}) {
            provider.answerName(dots);

            assertWithMessage("display name <%s>", dots).that(nameOf(CONTENT)).isEqualTo("1234");
            assertWithMessage("content segment <%s>", dots)
                    .that(nameOf(Uri.parse("content://nobody.home/docs/" + dots)))
                    .matches("shared-\\d+");
            assertWithMessage("file <%s>", dots)
                    .that(nameOf(Uri.parse("file:///sdcard/" + dots)))
                    .matches("shared-\\d+");
        }
    }

    // Length.

    @Test
    public void nameJustUnder255Bytes_isKept() {
        String name = Strings.repeat("a", 250) + ".txt";
        provider.answerName(name);

        assertThat(nameOf(CONTENT)).isEqualTo(name);
    }

    @Test
    public void longName_losesTheEndOfItsStem_notItsExtension() {
        provider.answerName(Strings.repeat("a", 251) + ".txt");

        assertThat(nameOf(CONTENT)).isEqualTo(Strings.repeat("a", 250) + ".txt");
    }

    @Test
    public void longName_keepsTheNumberOfItsPart() {
        provider.answerName(Strings.repeat("a", 300) + ".001");

        assertThat(nameOf(CONTENT)).isEqualTo(Strings.repeat("a", 250) + ".001");
    }

    @Test
    public void longName_countsTheAddedExtension() {
        provider.answerName(Strings.repeat("a", 254));
        provider.type = "image/jpeg";

        assertThat(nameOf(CONTENT)).isEqualTo(Strings.repeat("a", 250) + ".jpg");
    }

    @Test
    public void longName_isMeasuredInBytes_andCutBetweenCharacters() {
        // Three bytes, then four bytes (a surrogate pair) per character.
        for (String character : new String[]{"\uC0AC", "\uD83D\uDCF7"}) {
            provider.answerName("a" + Strings.repeat(character, 200) + ".txt");

            String name = nameOf(CONTENT);

            int width = utf8Length(character);
            int kept = (254 - "a.txt".length()) / width;
            assertThat(name).isEqualTo("a" + Strings.repeat(character, kept) + ".txt");
            assertThat(utf8Length(name)).isLessThan(255);
        }
    }

    @Test
    public void longEndingAfterADot_isCutLikeTheRest() {
        provider.answerName("a." + Strings.repeat("b", 300));

        assertThat(nameOf(CONTENT)).isEqualTo("a." + Strings.repeat("b", 252));
    }

    // Cursor.

    @Test
    public void cursor_isClosed() {
        MatrixCursor withName = provider.answerName("holiday.png");
        nameOf(CONTENT);
        assertThat(withName.isClosed()).isTrue();

        MatrixCursor withoutRow = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});
        provider.cursor = withoutRow;
        nameOf(CONTENT);
        assertThat(withoutRow.isClosed()).isTrue();
    }

    @Test
    public void cursor_isClosedWhenReadingItFails() {
        MatrixCursor broken = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME}) {
            @Override
            public String getString(int column) {
                throw new IllegalStateException("window is gone");
            }
        };
        broken.addRow(new Object[]{"holiday.png"});
        provider.cursor = broken;

        assertThat(nameOf(CONTENT)).isEqualTo("1234");
        assertThat(broken.isClosed()).isTrue();
    }

    private String nameOf(Uri uri) {
        return SharedFileName.of(context, uri);
    }

    private static int utf8Length(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    /** Answers with whatever the test puts in its fields. */
    private static final class FakeProvider extends ContentProvider {

        Cursor cursor;
        RuntimeException queryError;
        String type;
        RuntimeException typeError;
        String[] projection;

        MatrixCursor answerName(String name) {
            MatrixCursor answer = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});
            answer.addRow(new Object[]{name});
            cursor = answer;
            return answer;
        }

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                            String sortOrder) {
            this.projection = projection;
            if (queryError != null) {
                throw queryError;
            }
            return cursor;
        }

        @Override
        public String getType(Uri uri) {
            if (typeError != null) {
                throw typeError;
            }
            return type;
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
