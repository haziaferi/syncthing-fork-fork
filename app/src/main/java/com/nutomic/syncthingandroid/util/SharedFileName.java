package com.nutomic.syncthingandroid.util;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;
import android.webkit.MimeTypeMap;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.util.Locale;

/** Names the copy of a file that another app shares with this one. */
public final class SharedFileName {

    private static final String TAG = "SharedFileName";

    /** Longest name in UTF-8 bytes; the file systems Android uses refuse more than 255. */
    private static final int MAX_BYTES = 254;

    /** Whatever follows the last dot counts as part of the name if it is longer than this. */
    private static final int MAX_EXTENSION_LENGTH = 32;

    /** What Android calls a file it cannot identify. */
    private static final String UNKNOWN_TYPE = "application/octet-stream";

    private static long sLastNumber = 0;

    private SharedFileName() {
    }

    /**
     * A file name for {@code uri} that is safe to create in a folder: no path separator, no
     * control character, never "." or "..", and shorter than 255 bytes. The sending app chooses
     * the address and the display name, so neither is trusted.
     */
    @NonNull
    public static String of(@NonNull Context context, @NonNull Uri uri) {
        ContentResolver resolver = context.getContentResolver();
        String name = null;
        if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            name = clean(queryDisplayName(resolver, uri));
        } else if (ContentResolver.SCHEME_FILE.equals(uri.getScheme()) && uri.getPath() != null) {
            name = clean(new File(uri.getPath()).getName());
        }
        if (name == null) {
            name = clean(uri.getLastPathSegment());
        }
        if (name == null) {
            name = "shared-" + nextNumber();
        }
        return shorten(addMissingExtension(name, resolver, uri));
    }

    /** What the provider calls the file, or null if it does not say. */
    @Nullable
    private static String queryDisplayName(ContentResolver resolver, Uri uri) {
        String[] projection = {OpenableColumns.DISPLAY_NAME};
        try (Cursor cursor = resolver.query(uri, projection, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }
            int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            return column < 0 ? null : cursor.getString(column);
        } catch (RuntimeException e) {
            // The provider is another app's code: a missing grant or a bug there ends up here.
            Log.w(TAG, "No display name for a shared file", e);
            return null;
        }
    }

    /** {@code raw} with every unsafe character replaced, or null if it does not name a file. */
    @Nullable
    private static String clean(@Nullable String raw) {
        if (raw == null || raw.trim().isEmpty() || raw.equals(".") || raw.equals("..")) {
            return null;
        }
        StringBuilder name = new StringBuilder(raw.length());
        for (char c : raw.toCharArray()) {
            boolean unsafe = c == '/' || c == '\\' || Character.isISOControl(c);
            name.append(unsafe ? '_' : c);
        }
        return name.toString();
    }

    /** Different for every call, also after a restart, so that no copy takes another's name. */
    private static synchronized long nextNumber() {
        sLastNumber = Math.max(sLastNumber + 1, System.currentTimeMillis());
        return sLastNumber;
    }

    private static String addMissingExtension(String name, ContentResolver resolver, Uri uri) {
        int dot = extensionDot(name);
        if (dot == 0 || (dot > 0 && isKnownExtension(name.substring(dot + 1)))) {
            return name;
        }
        String type = null;
        try {
            type = resolver.getType(uri);
        } catch (RuntimeException e) {
            Log.w(TAG, "No type for a shared file", e);
        }
        if (dot >= 0 && UNKNOWN_TYPE.equals(type)) {
            // "archive.7z.001": the ending may well be the extension.
            return name;
        }
        String extension = type == null
                ? null : MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
        if (extension == null) {
            return name;
        }
        return name.endsWith(".") ? name + extension : name + "." + extension;
    }

    /** False for the end of a version, a date or a word, as in "Report 3.5" or "Contract.final". */
    private static boolean isKnownExtension(String ending) {
        // Older Android versions know only the lower case.
        return MimeTypeMap.getSingleton().hasExtension(ending.toLowerCase(Locale.ROOT));
    }

    /** Index of the dot before the extension, or -1 if {@code name} has no extension. */
    private static int extensionDot(String name) {
        int dot = name.lastIndexOf('.');
        int length = name.length() - dot - 1;
        if (dot < 0 || length == 0 || length > MAX_EXTENSION_LENGTH) {
            return -1;
        }
        for (int i = dot + 1; i < name.length(); i++) {
            if (Character.isWhitespace(name.charAt(i))) {
                return -1;
            }
        }
        return dot;
    }

    /** Cuts the end of the stem, between two characters, until the whole name fits. */
    private static String shorten(String name) {
        if (utf8Length(name) <= MAX_BYTES) {
            return name;
        }
        int dot = extensionDot(name);
        String stem = dot < 0 ? name : name.substring(0, dot);
        String extension = dot < 0 ? "" : name.substring(dot);
        int room = MAX_BYTES - utf8Length(extension);
        int end = 0;
        while (end < stem.length()) {
            int codePoint = stem.codePointAt(end);
            room -= utf8Length(codePoint);
            if (room < 0) {
                break;
            }
            end += Character.charCount(codePoint);
        }
        return stem.substring(0, end) + extension;
    }

    private static int utf8Length(String text) {
        int bytes = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            bytes += utf8Length(codePoint);
            i += Character.charCount(codePoint);
        }
        return bytes;
    }

    private static int utf8Length(int codePoint) {
        if (codePoint < 0x80) {
            return 1;
        }
        if (codePoint < 0x800) {
            return 2;
        }
        return codePoint < 0x10000 ? 3 : 4;
    }
}
