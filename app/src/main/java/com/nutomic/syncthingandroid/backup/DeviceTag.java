package com.nutomic.syncthingandroid.backup;

import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * The device tag in automatic backup names (spec auto-config-backup R12): the first 7
 * characters of this device's Syncthing ID, the short ID Syncthing's own web GUI shows.
 * Read from {@code cert.pem}, so it needs no running Syncthing.
 */
public final class DeviceTag {

    public static final int LENGTH = 7;

    private static final String BEGIN = "-----BEGIN CERTIFICATE-----";
    private static final String END = "-----END CERTIFICATE-----";
    private static final char[] BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    private DeviceTag() {
    }

    /**
     * The tag of the device whose certificate is {@code certPem}. A Syncthing device ID is the
     * base32 SHA-256 of the certificate's DER bytes, with check characters only after every 13th
     * character, so its first 7 characters are the hash's first 7 base32 digits.
     *
     * @throws IOException if the file cannot be read or holds no PEM certificate.
     */
    public static String of(File certPem) throws IOException {
        String pem = read(certPem);
        int begin = pem.indexOf(BEGIN);
        int end = begin < 0 ? -1 : pem.indexOf(END, begin);
        if (end < 0) {
            throw new IOException("no certificate in " + certPem);
        }
        byte[] der;
        try {
            der = Base64.decode(pem.substring(begin + BEGIN.length(), end), Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            throw new IOException("unreadable certificate in " + certPem, e);
        }
        if (der.length == 0) {
            throw new IOException("empty certificate in " + certPem);
        }
        byte[] hash;
        try {
            hash = MessageDigest.getInstance("SHA-256").digest(der);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        // 7 base32 digits are the top 35 of the 40 bits in the hash's first 5 bytes.
        long bits = 0;
        for (int i = 0; i < 5; i++) {
            bits = (bits << 8) | (hash[i] & 0xff);
        }
        char[] tag = new char[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            tag[i] = BASE32[(int) ((bits >>> (40 - 5 * (i + 1))) & 31)];
        }
        return new String(tag);
    }

    /** The file as ASCII text; java.nio.file needs API 26, the app supports 23. */
    private static String read(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                out.write(buffer, 0, n);
            }
        }
        return new String(out.toByteArray(), StandardCharsets.US_ASCII);
    }
}
