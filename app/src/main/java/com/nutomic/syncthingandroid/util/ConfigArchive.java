package com.nutomic.syncthingandroid.util;

import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.annotation.Nullable;

import com.nutomic.syncthingandroid.backup.AutoBackupPrefs;
import com.nutomic.syncthingandroid.backup.AutoBackupWriter;
import com.nutomic.syncthingandroid.service.Constants;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.headers.HeaderReader;
import net.lingala.zip4j.model.AbstractFileHeader;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.LocalFileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidClassException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads and writes the config backup zip and the serialised SharedPreferences inside it.
 * Holds no Context, so it can be tested on the JVM.
 */
public final class ConfigArchive {

    private static final String TAG = "ConfigArchive";

    /** Prefs that are no longer used, left over from previous versions of the app. */
    private static final Set<String> DEPRECATED_PREFS = new HashSet<>(Arrays.asList(
            "first_start",
            "advanced_folder_picker",
            "backup_folder_name",
            "bind_network",
            "log_to_file",
            "notification_type",
            "notify_crashes",
            "suggest_new_folder_root",
            "use_legacy_hashing",
            "pref_current_language",
            "restartOnWakeup",
            "wakelock_while_binary_running",
            "use_root",
            "important_news_shown_version"
    ));

    /** Cached device-specific state that must not be restored from a backup. */
    private static final Set<String> CACHE_PREFS = new HashSet<>(Arrays.asList(
            Constants.PREF_APP_START_COUNTER,
            Constants.PREF_BTNSTATE_FORCE_START_STOP,
            Constants.PREF_DEBUG_FACILITIES_AVAILABLE,
            Constants.PREF_EVENT_PROCESSOR_LAST_SYNC_ID,
            Constants.PREF_LAST_BINARY_VERSION,
            Constants.PREF_LOCAL_DEVICE_ID,
            Constants.PREF_LAST_RUN_TIME
    ));

    static {
        // The automatic backup's status belongs to this device (spec R16).
        CACHE_PREFS.addAll(AutoBackupPrefs.STATUS_KEYS);
    }

    public enum Check {
        OK,
        MISSING_ZIP,
        NOT_ENCRYPTED_BUT_PASSWORD_SET,
        MISSING_REQUIRED_ENTRY,
        /** The password does not open the zip. */
        CANNOT_OPEN,
        /** The zip, or a required file in it, cannot be read, whatever the password. */
        DAMAGED
    }

    private ConfigArchive() {
    }

    /** How the files in a backup zip are encrypted. */
    public enum Encryption {
        /** No file is encrypted. */
        NONE,
        /** Every file is AES-encrypted, as the app writes them. */
        ALL,
        /**
         * Some files are plaintext or not AES. The app never writes such a zip: it may be the
         * user's encrypted keys copied beside a config.xml someone else wrote (spec
         * auto-config-backup R17).
         */
        MIXED
    }

    /**
     * How the files of {@code zip} are encrypted. zip4j's own {@code isEncrypted()} is true as
     * soon as one entry is, and it extracts plaintext entries even when given a password, so
     * each entry is looked at. zip4j lists entries by the central directory but decides whether
     * to decrypt one from its local header, so a file counts as AES-encrypted only when both
     * say so. Folders hold no data (zip4j stores them unencrypted) and are skipped.
     */
    public static Encryption encryptionOf(File zip) throws ZipException {
        ZipFile zipFile = new ZipFile(zip);
        boolean anyAes = false;
        boolean anyOther = false;
        HeaderReader headerReader = new HeaderReader();
        try (FileInputStream in = new FileInputStream(zip)) {
            for (FileHeader header : zipFile.getFileHeaders()) {
                if (header.isDirectory()) {
                    continue;
                }
                in.getChannel().position(header.getOffsetLocalHeader());
                LocalFileHeader local = headerReader.readLocalFileHeader(in, zipFile.getCharset());
                if (isAes(header) && local != null && isAes(local)) {
                    anyAes = true;
                } else {
                    anyOther = true;
                }
            }
        } catch (ZipException e) {
            throw e;
        } catch (IOException e) {
            throw new ZipException(e);
        }
        if (anyAes) {
            return anyOther ? Encryption.MIXED : Encryption.ALL;
        }
        return Encryption.NONE;
    }

    private static boolean isAes(AbstractFileHeader header) {
        return header.isEncrypted() && header.getEncryptionMethod() == EncryptionMethod.AES;
    }

    private static ZipFile open(File zip, String password) {
        return password.isEmpty() ? new ZipFile(zip) : new ZipFile(zip, password.toCharArray());
    }

    /** Suffix of an export being written; {@code BackupFolder} never takes such a file for its own. */
    private static final String EXPORT_TMP_SUFFIX = ".export-tmp";

    /**
     * Writes a zip as {@link #writeZipDirect} does, but beside {@code targetZip}, and puts it in
     * its place only once it is checked and on disk: a write that fails or is cut short leaves an
     * existing file as it was. The config and the device keys, when listed in
     * {@code includePaths}, must be in it.
     */
    public static void writeZip(File targetZip, List<File> includePaths, String password) throws IOException {
        File tmp = new File(targetZip.getPath() + EXPORT_TMP_SUFFIX);
        try {
            writeZipDirect(tmp, includePaths, password);
            List<String> required = new ArrayList<>();
            for (File includePath : includePaths) {
                if (Arrays.asList(AutoBackupWriter.REQUIRED_ENTRIES).contains(includePath.getName())) {
                    required.add(includePath.getName());
                }
            }
            Check result = check(tmp, password, required, tmp.getParentFile());
            if (result != Check.OK) {
                throw new IOException("the new archive failed its check: " + result);
            }
            syncToDisk(tmp);
            replace(tmp, targetZip);
        } finally {
            if (tmp.exists() && !tmp.delete()) {
                Log.w(TAG, "Cannot delete " + tmp);
            }
        }
    }

    /**
     * Deletes what {@link #writeZip} left beside {@code targetZip} when the app was ended in the
     * middle of it. Only for a time when no export runs.
     */
    public static void deleteUnfinishedExport(File targetZip) {
        File tmp = new File(targetZip.getPath() + EXPORT_TMP_SUFFIX);
        if (tmp.isFile() && !tmp.delete()) {
            Log.w(TAG, "Cannot delete " + tmp);
        }
    }

    /** Renames {@code from} over {@code to} in one step. */
    private static void replace(File from, File to) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            java.nio.file.Files.move(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } else if (!from.renameTo(to)) {
            throw new IOException("cannot rename " + from + " to " + to);
        }
    }

    /** Returns once {@code file}'s bytes are on disk, so a power cut cannot leave it empty. */
    public static void syncToDisk(File file) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file, true)) {
            out.getFD().sync();
        }
    }

    /**
     * Writes a fresh zip (any existing file is deleted first). Paths that don't exist are
     * skipped; directories are added recursively. A non-empty password encrypts with AES-256.
     */
    public static void writeZipDirect(File targetZip, List<File> includePaths, String password) throws IOException {
        if (targetZip.exists()) {
            targetZip.delete();
        }
        ZipParameters parameters = new ZipParameters();
        parameters.setCompressionMethod(CompressionMethod.DEFLATE);
        parameters.setCompressionLevel(CompressionLevel.NORMAL);
        if (password.isEmpty()) {
            parameters.setEncryptFiles(false);
        } else {
            parameters.setEncryptFiles(true);
            parameters.setEncryptionMethod(EncryptionMethod.AES);
            parameters.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
        }
        ZipFile zipFile = open(targetZip, password);
        for (File includePath : includePaths) {
            if (!includePath.exists()) {
                continue;
            }
            if (includePath.isFile()) {
                zipFile.addFile(includePath, parameters);
            } else if (includePath.isDirectory()) {
                zipFile.addFolder(includePath, parameters);
            }
        }
    }

    /** Far above any config.xml or key; a required entry that holds more is not one. */
    private static final long MAX_REQUIRED_ENTRY_BYTES = 64L * 1024 * 1024;

    /**
     * Checks that the zip exists, matches the password setting (with a password, every file must
     * be AES-encrypted), holds every required entry, and that each of those reads back whole.
     * Writes nothing, so it works on a full phone too: {@code scratchDir} is not used.
     */
    public static Check check(File zip, String password, List<String> requiredEntries, File scratchDir) {
        if (!zip.exists()) {
            Log.e(TAG, "ZIP file is missing at '" + zip.getAbsolutePath() + "'");
            return Check.MISSING_ZIP;
        }
        ZipFile zipFile = open(zip, password);
        List<FileHeader> required = new ArrayList<>();
        try {
            // Every file, not just one: a plaintext entry would extract without the password.
            if (!password.isEmpty() && encryptionOf(zip) != Encryption.ALL) {
                Log.e(TAG, "ZIP file is not fully encrypted, but a password was specified.");
                return Check.NOT_ENCRYPTED_BUT_PASSWORD_SET;
            }
            // Log every missing entry, so one attempt shows all that needs fixing.
            boolean missing = false;
            for (String entry : requiredEntries) {
                FileHeader header = zipFile.getFileHeader(entry);
                if (header == null) {
                    Log.e(TAG, "Required file not found inside zip [" + entry + "]");
                    missing = true;
                }
                required.add(header);
            }
            if (missing) {
                return Check.MISSING_REQUIRED_ENTRY;
            }
        } catch (ZipException e) {
            Log.e(TAG, "Failed to open zip, " + e.getMessage());
            return Check.DAMAGED;
        }
        boolean anyRead = false;
        boolean anyFailed = false;
        boolean wrongPassword = false;
        for (FileHeader header : required) {
            try {
                readEntry(zipFile, header, null, MAX_REQUIRED_ENTRY_BYTES);
                anyRead = true;
            } catch (IOException e) {
                Log.e(TAG, "Cannot read " + header.getFileName() + " inside the zip, " + e.getMessage());
                anyFailed = true;
                wrongPassword |= e instanceof ZipException
                        && ((ZipException) e).getType() == ZipException.Type.WRONG_PASSWORD;
            }
        }
        if (!anyFailed) {
            return Check.OK;
        }
        // One password encrypts every file: when it opens one, another that fails is damaged.
        return wrongPassword && !anyRead ? Check.CANNOT_OPEN : Check.DAMAGED;
    }

    /**
     * Reads every file in the zip to its end, which makes zip4j verify its authentication code or
     * checksum. Writes nothing. Throws when one does not read back whole.
     */
    public static void readAll(File zip, String password) throws IOException {
        ZipFile zipFile = open(zip, password);
        for (FileHeader header : zipFile.getFileHeaders()) {
            if (!header.isDirectory()) {
                readEntry(zipFile, header, null, header.getUncompressedSize());
            }
        }
    }

    /**
     * Reads one entry to its end, into {@code out} unless that is null. Throws once it holds more
     * than {@code maxBytes}: an entry can inflate to far more than the archive says it does.
     */
    private static void readEntry(ZipFile zipFile, FileHeader header, @Nullable OutputStream out,
                                  long maxBytes) throws IOException {
        byte[] buffer = new byte[8192];
        long total = 0;
        try (InputStream in = zipFile.getInputStream(header)) {
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("entry " + header.getFileName() + " holds more than "
                            + maxBytes + " bytes");
                }
                if (out != null) {
                    out.write(buffer, 0, n);
                }
            }
        } catch (RuntimeException e) {
            // zip4j can stumble over a broken entry; its own extraction reports that the same way.
            throw new ZipException(e);
        } finally {
            // zip4j keeps every stream it hands out until then; the ZipFile stays usable.
            zipFile.close();
        }
    }

    /**
     * Extracts every entry. Symbolic link entries are skipped, so an archive can't plant a link
     * pointing outside {@code destDir}, and an entry whose name leaves {@code destDir} is refused.
     */
    public static void extractAll(File zip, String password, File destDir) throws IOException {
        extractAll(zip, password, destDir, destDir.getUsableSpace() - FREE_SPACE_MARGIN_BYTES);
    }

    /**
     * Refuses, before writing anything, an archive whose entries declare more bytes than
     * {@code availableBytes}, and stops at an entry that turns out to hold more than it
     * declares, so a crafted archive cannot fill the internal storage. No fixed cap: a manual
     * export may carry an index database of several GB.
     */
    static void extractAll(File zip, String password, File destDir, long availableBytes) throws IOException {
        ZipFile zipFile = open(zip, password);
        long declared = 0;
        for (FileHeader header : zipFile.getFileHeaders()) {
            long size = header.getUncompressedSize();
            if (size < 0) {
                throw new IOException("entry " + header.getFileName() + " declares a negative size");
            }
            declared += size;
        }
        if (declared > availableBytes) {
            throw new NotEnoughSpaceException("the archive needs " + declared + " bytes, only "
                    + Math.max(0, availableBytes) + " free");
        }
        String root = destDir.getCanonicalPath() + File.separator;
        for (FileHeader header : zipFile.getFileHeaders()) {
            if (isSymbolicLink(header)) {
                Log.w(TAG, "Skipping symbolic link " + header.getFileName());
                continue;
            }
            File target = new File(destDir, header.getFileName().replace('\\', '/'));
            if (!(target.getCanonicalPath() + File.separator).startsWith(root)) {
                throw new IOException("entry " + header.getFileName() + " leaves the target folder");
            }
            File folder = header.isDirectory() ? target : target.getParentFile();
            if (!folder.isDirectory() && !folder.mkdirs()) {
                throw new IOException("cannot create " + folder);
            }
            if (!header.isDirectory()) {
                try (OutputStream out = new FileOutputStream(target)) {
                    readEntry(zipFile, header, out, header.getUncompressedSize());
                }
            }
        }
    }

    /** Whether the entry's Unix mode says symbolic link, by the bit zip4j itself looks at. */
    private static boolean isSymbolicLink(FileHeader header) {
        byte[] attributes = header.getExternalFileAttributes();
        return attributes != null && attributes.length >= 4 && (attributes[3] & 0x20) != 0;
    }

    /** The archive would not fit in the free internal storage. */
    public static final class NotEnoughSpaceException extends IOException {
        public NotEnoughSpaceException(String message) {
            super(message);
        }
    }

    /** Kept free on internal storage after a restore's extraction. */
    public static final long FREE_SPACE_MARGIN_BYTES = 50L * 1024 * 1024;

    /** A prefs backup holds a few KB; anything far larger is not one. */
    static final long MAX_PREFS_BYTES = 1024 * 1024;

    /** Serialises prefs the way every earlier release did, so old backups stay readable. */
    public static void writePrefs(Map<String, ?> prefs, File file) throws IOException {
        try (FileOutputStream fileOutputStream = new FileOutputStream(file);
             ObjectOutputStream objectOutputStream = new ObjectOutputStream(fileOutputStream)) {
            objectOutputStream.writeObject(prefs);
            objectOutputStream.flush();
            fileOutputStream.flush();
        }
    }

    /**
     * The only classes a prefs backup may contain: what {@code SharedPreferences.getAll()}
     * returns. {@code Number} is needed because deserialising a boxed number also resolves its
     * superclass. Strings are written without a class descriptor, so they need no entry.
     */
    static final Set<String> PREFS_ALLOWED_CLASSES = new HashSet<>(Arrays.asList(
            "java.util.HashMap",
            "java.util.HashSet",
            "java.lang.Boolean",
            "java.lang.Integer",
            "java.lang.Long",
            "java.lang.Float",
            "java.lang.Number"
    ));

    /** Refuses to load any class outside {@link #PREFS_ALLOWED_CLASSES}. */
    private static final class AllowListObjectInputStream extends ObjectInputStream {
        AllowListObjectInputStream(InputStream in) throws IOException {
            super(in);
            enableResolveObject(true);
        }

        /**
         * Called as each object finishes reading, innermost first. Prefs hold only a map of
         * plain values and string sets, so a set inside a set or a map inside a map is refused
         * here, before a deeper level can be built: nested sets make each level re-hash the
         * one below, and a few KB of them would hang the restore.
         */
        @Override
        protected Object resolveObject(Object obj) throws IOException {
            if (obj instanceof Set) {
                for (Object element : (Set<?>) obj) {
                    if (element != null && !(element instanceof String)) {
                        throw new InvalidObjectException("a prefs set may hold only strings");
                    }
                }
            } else if (obj instanceof Map) {
                for (Map.Entry<?, ?> e : ((Map<?, ?>) obj).entrySet()) {
                    if (e.getKey() instanceof Map || e.getKey() instanceof Set || e.getValue() instanceof Map) {
                        throw new InvalidObjectException("a prefs map may not hold a map or use a set as key");
                    }
                }
            }
            return obj;
        }

        @Override
        protected Class<?> resolveClass(ObjectStreamClass desc) throws IOException, ClassNotFoundException {
            if (!PREFS_ALLOWED_CLASSES.contains(desc.getName())) {
                throw new InvalidClassException(desc.getName(), "not allowed in prefs backup");
            }
            return super.resolveClass(desc);
        }

        @Override
        protected Class<?> resolveProxyClass(String[] interfaces) throws IOException {
            throw new InvalidClassException("proxy", "not allowed in prefs backup");
        }
    }

    /**
     * Reads prefs written by {@link #writePrefs}. Only the classes in
     * {@link #PREFS_ALLOWED_CLASSES} are accepted, and the top-level object must be a map;
     * anything else throws {@link InvalidClassException} before any pref is changed.
     */
    public static Map<String, Object> readPrefs(File file) throws IOException, ClassNotFoundException {
        if (file.length() > MAX_PREFS_BYTES) {
            throw new IOException("prefs file too large: " + file.length() + " bytes");
        }
        try {
            return readPrefsUnchecked(file);
        } catch (OutOfMemoryError | StackOverflowError e) {
            // A crafted size field or deep nesting; the restore must fail, not the app.
            throw new IOException("prefs file cannot be read: " + e);
        }
    }

    private static Map<String, Object> readPrefsUnchecked(File file) throws IOException, ClassNotFoundException {
        try (FileInputStream fileInputStream = new FileInputStream(file);
             ObjectInputStream objectInputStream = new AllowListObjectInputStream(fileInputStream)) {
            Object object = objectInputStream.readObject();
            if (!(object instanceof Map)) {
                throw new InvalidClassException(object == null ? "null" : object.getClass().getName(),
                        "prefs backup must hold a map");
            }
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) object).entrySet()) {
                if (!(e.getKey() instanceof String)) {
                    Log.w(TAG, "Ignoring pref with a non-string key");
                    continue;
                }
                result.put((String) e.getKey(), e.getValue());
            }
            return result;
        }
    }

    /**
     * Keeps only prefs that should be restored: drops deprecated and cache keys, and values
     * that SharedPreferences cannot store.
     */
    public static Map<String, Object> importablePrefs(Map<?, ?> raw) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : raw.entrySet()) {
            if (!(e.getKey() instanceof String)) {
                Log.w(TAG, "Ignoring pref with a non-string key");
                continue;
            }
            String key = (String) e.getKey();
            Object value = e.getValue();
            if (DEPRECATED_PREFS.contains(key)) {
                Log.v(TAG, "Ignoring deprecated pref \"" + key + "\".");
            } else if (CACHE_PREFS.contains(key)) {
                Log.v(TAG, "Ignoring cache pref \"" + key + "\".");
            } else if (value instanceof Boolean || value instanceof String || value instanceof Integer
                    || value instanceof Float || value instanceof Long || isStringSet(value)) {
                result.put(key, value);
            } else {
                Log.w(TAG, "Ignoring pref \"" + key + "\" of unsupported type "
                        + (value == null ? "null" : value.getClass().getName()));
            }
        }
        return result;
    }

    private static boolean isStringSet(Object value) {
        if (!(value instanceof Set)) {
            return false;
        }
        for (Object o : (Set<?>) value) {
            // Null items are kept, as earlier releases did.
            if (o != null && !(o instanceof String)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Replaces all prefs with {@code importable}, then restores the current backup location
     * and password and the device's automatic backup status ({@code keepStatus}), and commits.
     */
    public static boolean applyPrefs(SharedPreferences.Editor editor, Map<String, Object> importable,
                                     String keepRelPathToZip, String keepPassword,
                                     Map<String, ?> keepStatus) {
        editor.clear();
        for (Map.Entry<String, Object> e : importable.entrySet()) {
            Log.i(TAG, "Adding pref \"" + e.getKey() + "\" to commit ...");
            putTyped(editor, e.getKey(), e.getValue());
        }
        editor.putString(Constants.PREF_BACKUP_REL_PATH_TO_ZIP, keepRelPathToZip);
        editor.putString(Constants.PREF_BACKUP_PASSWORD, keepPassword);
        for (Map.Entry<String, ?> e : keepStatus.entrySet()) {
            putTyped(editor, e.getKey(), e.getValue());
        }
        return editor.commit();
    }

    /** Replaces all prefs with exactly {@code snapshot} (as returned by {@code getAll()}) and commits. */
    public static boolean restorePrefs(SharedPreferences prefs, Map<String, ?> snapshot) {
        SharedPreferences.Editor editor = prefs.edit();
        editor.clear();
        for (Map.Entry<String, ?> e : snapshot.entrySet()) {
            putTyped(editor, e.getKey(), e.getValue());
        }
        return editor.commit();
    }

    private static void putTyped(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof String) {
            editor.putString(key, (String) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Set) {
            Set<String> strings = new HashSet<>();
            for (Object o : (Set<?>) value) {
                strings.add((String) o);
            }
            editor.putStringSet(key, strings);
        }
    }
}
