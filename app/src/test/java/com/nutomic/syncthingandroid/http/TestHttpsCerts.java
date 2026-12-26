package com.nutomic.syncthingandroid.http;

import com.google.common.base.Charsets;
import com.google.common.io.BaseEncoding;
import com.google.common.io.ByteStreams;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateEncodingException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Certificates for the Web GUI tests, made once with the JDK's keytool, so no private key sits in
 * the repository and nothing expires. The aliases:
 * <ul>
 *   <li>{@code pinned}, {@code other}: self-signed, as Syncthing makes them;</li>
 *   <li>{@code signedbypinned}: another key and certificate, signed by the key of {@code pinned};</li>
 *   <li>{@code leaf}: signed by {@code intermediate}, which is signed by {@code root}.</li>
 * </ul>
 */
final class TestHttpsCerts {

    static final char[] PASSWORD = "changeit".toCharArray();

    private static KeyStore sStore;

    private TestHttpsCerts() {
    }

    private static synchronized KeyStore store() throws Exception {
        if (sStore == null) {
            File file = new File(Files.createTempDirectory("https-certs").toFile(), "certs.p12");
            try {
                generate(file, "pinned");
                generate(file, "other");
                generate(file, "signedbypinned", "-signer", "pinned");
                generate(file, "root", "-ext", "bc:c");
                generate(file, "intermediate", "-signer", "root", "-ext", "bc:c");
                generate(file, "leaf", "-signer", "intermediate");
                KeyStore store = KeyStore.getInstance("PKCS12");
                try (InputStream in = new FileInputStream(file)) {
                    store.load(in, PASSWORD);
                }
                sStore = store;
            } finally {
                file.delete();
                file.getParentFile().delete();
            }
        }
        return sStore;
    }

    private static void generate(File store, String alias, String... extra) throws Exception {
        List<String> command = new ArrayList<>(Arrays.asList(
                Paths.get(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", alias, "-dname", "CN=" + alias,
                "-keyalg", "EC", "-groupname", "secp256r1", "-validity", "3650",
                "-keystore", store.getPath(), "-storetype", "PKCS12",
                "-storepass", new String(PASSWORD)));
        command.addAll(Arrays.asList(extra));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(ByteStreams.toByteArray(process.getInputStream()), Charsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new IllegalStateException("keytool failed: " + output);
        }
    }

    /** A key store with the key and chain of {@code alias} alone, for a server that must use that one. */
    static KeyStore only(String alias) throws Exception {
        KeyStore one = KeyStore.getInstance("PKCS12");
        one.load(null, null);
        one.setKeyEntry(alias, store().getKey(alias, PASSWORD), PASSWORD, store().getCertificateChain(alias));
        return one;
    }

    /** The certificate of {@code alias}, then the ones that signed it: what a server presents. */
    static X509Certificate[] chain(String alias) throws Exception {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        Certificate[] stored = store().getCertificateChain(alias);
        X509Certificate[] chain = new X509Certificate[stored.length];
        for (int i = 0; i < stored.length; i++) {
            chain[i] = (X509Certificate) factory.generateCertificate(
                    new ByteArrayInputStream(stored[i].getEncoded()));
        }
        return chain;
    }

    static X509Certificate leaf(String alias) throws Exception {
        return chain(alias)[0];
    }

    static String pem(X509Certificate... certificates) throws CertificateEncodingException {
        StringBuilder pem = new StringBuilder();
        for (X509Certificate certificate : certificates) {
            pem.append("-----BEGIN CERTIFICATE-----\n")
                    .append(BaseEncoding.base64().withSeparator("\n", 64).encode(certificate.getEncoded()))
                    .append("\n-----END CERTIFICATE-----\n");
        }
        return pem.toString();
    }
}
