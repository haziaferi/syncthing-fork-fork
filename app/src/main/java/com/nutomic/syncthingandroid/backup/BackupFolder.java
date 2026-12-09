package com.nutomic.syncthingandroid.backup;

import java.io.File;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Names, order and retention of automatic backups in the backup folder
 * (spec auto-config-backup R11, R12). Only files this feature names are ever listed or deleted,
 * and retention only ever deletes the backups of the device it runs on.
 */
public final class BackupFolder {

    public static final String PREFIX = "config-auto-";
    public static final String SUFFIX = ".zip";
    public static final String TMP_SUFFIX = ".tmp";
    public static final int KEEP = 5;
    public static final long TMP_MAX_AGE_MS = 24 * 60 * 60 * 1000L;

    private static final String STAMP_FORMAT = "yyyyMMdd'T'HHmmss'Z'";
    /** Group 1: the device tag, absent in names written before tags; 2: the stamp; 3: the counter. */
    private static final Pattern BACKUP_NAME = Pattern.compile(
            "config-auto-(?:([A-Z2-7]{" + DeviceTag.LENGTH + "})-)?(\\d{8}T\\d{6}Z)(?:-([2-9]|[1-9]\\d+))?\\.zip");

    private BackupFolder() {
    }

    private static SimpleDateFormat stampFormat() {
        SimpleDateFormat format = new SimpleDateFormat(STAMP_FORMAT, Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        format.setLenient(false);
        return format;
    }

    /** The UTC time stamp used in backup names, e.g. {@code 20251123T121320Z}. */
    public static String stamp(long utcMillis) {
        return stampFormat().format(new Date(utcMillis));
    }

    /**
     * The first free name for a backup of device {@code tag} made at {@code utcMillis}: neither
     * the zip nor its {@code .tmp} exists. A null tag gives the untagged name older versions wrote.
     */
    public static File nextFile(File folder, String tag, long utcMillis) {
        String base = PREFIX + (tag == null ? "" : tag + "-") + stamp(utcMillis);
        for (int counter = 1; ; counter++) {
            String name = counter == 1 ? base + SUFFIX : base + "-" + counter + SUFFIX;
            File file = new File(folder, name);
            if (!file.exists() && !new File(folder, name + TMP_SUFFIX).exists()) {
                return file;
            }
        }
    }

    private static final class Entry {
        final File file;
        final String tag;
        final long time;
        final long counter;

        Entry(File file, String tag, long time, long counter) {
            this.file = file;
            this.tag = tag;
            this.time = time;
            this.counter = counter;
        }
    }

    /**
     * The time a new backup of device {@code tag} is named after: {@code nowMillis}, or that
     * device's newest stamp if the wall clock reads earlier, so a new backup always orders newest
     * among its own even after the clock was set back ({@link #nextFile} then adds a counter).
     * Stamps more than {@link #MAX_AHEAD_MS} ahead of the clock are ignored: one synced or
     * planted far-future name would otherwise give every later backup its date.
     */
    public static long nameTime(File folder, String tag, long nowMillis) {
        for (Entry entry : entries(folder, tag, true)) {
            if (entry.time <= nowMillis + MAX_AHEAD_MS) {
                return Math.max(nowMillis, entry.time);
            }
        }
        return nowMillis;
    }

    static final long MAX_AHEAD_MS = 24 * 60 * 60 * 1000L;

    /**
     * The UTC time in the name of an automatic backup, or -1 if the name is not one
     * (a counter suffix such as {@code -2} is ignored).
     */
    public static long stampMillis(File file) {
        Matcher m = BACKUP_NAME.matcher(file.getName());
        if (!m.matches()) {
            return -1;
        }
        try {
            return stampFormat().parse(m.group(2)).getTime();
        } catch (ParseException e) {
            return -1;
        }
    }

    /** The device tag in an automatic backup's name, or null for an untagged name or other file. */
    public static String tag(File file) {
        Matcher m = BACKUP_NAME.matcher(file.getName());
        return m.matches() ? m.group(1) : null;
    }

    /** Every automatic backup in {@code folder}, of any device or untagged, newest first. */
    public static List<File> list(File folder) {
        return files(entries(folder, null, false));
    }

    /** The automatic backups of device {@code tag} in {@code folder}, newest first. */
    public static List<File> list(File folder, String tag) {
        return files(entries(folder, tag, true));
    }

    private static List<File> files(List<Entry> entries) {
        List<File> result = new ArrayList<>(entries.size());
        for (Entry e : entries) {
            result.add(e.file);
        }
        return result;
    }

    /** The backups in {@code folder}, newest first; with {@code onlyTag}, only those named {@code tag}. */
    private static List<Entry> entries(File folder, String tag, boolean onlyTag) {
        File[] files = folder.listFiles();
        if (files == null) {
            return Collections.emptyList();
        }
        SimpleDateFormat format = stampFormat();
        List<Entry> entries = new ArrayList<>();
        for (File file : files) {
            if (!file.isFile()) {
                continue;
            }
            Matcher m = BACKUP_NAME.matcher(file.getName());
            if (!m.matches() || (onlyTag && !Objects.equals(tag, m.group(1)))) {
                continue;
            }
            long time;
            long counter;
            try {
                time = format.parse(m.group(2)).getTime();
                counter = m.group(3) == null ? 1 : Long.parseLong(m.group(3));
            } catch (ParseException | NumberFormatException e) {
                continue;
            }
            entries.add(new Entry(file, m.group(1), time, counter));
        }
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                if (a.time != b.time) {
                    return a.time > b.time ? -1 : 1;
                }
                return a.counter > b.counter ? -1 : (a.counter == b.counter ? 0 : 1);
            }
        });
        return entries;
    }

    /**
     * Deletes device {@code tag}'s backups beyond its newest {@link #KEEP}, never {@code keep}
     * (the backup just written), and {@code .tmp} files older than {@link #TMP_MAX_AGE_MS} that
     * are this device's or untagged. Other devices' backups and untagged backups are never deleted.
     *
     * @return false if any deletion failed.
     */
    public static boolean prune(File folder, long nowMillis, String tag, File keep) {
        boolean ok = true;
        List<File> backups = list(folder, tag);
        for (int i = KEEP; i < backups.size(); i++) {
            if (backups.get(i).equals(keep)) {
                continue;
            }
            if (!backups.get(i).delete()) {
                ok = false;
            }
        }
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                if (!file.isFile() || !name.endsWith(SUFFIX + TMP_SUFFIX)) {
                    continue;
                }
                Matcher m = BACKUP_NAME.matcher(name.substring(0, name.length() - TMP_SUFFIX.length()));
                if (m.matches() && (m.group(1) == null || m.group(1).equals(tag))
                        && nowMillis - file.lastModified() > TMP_MAX_AGE_MS) {
                    if (!file.delete()) {
                        ok = false;
                    }
                }
            }
        }
        return ok;
    }
}
