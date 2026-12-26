package com.nutomic.syncthingandroid.http;

import android.annotation.SuppressLint;

import com.google.common.base.Charsets;
import com.google.common.io.Files;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;

import javax.net.ssl.X509TrustManager;

/*
 * TrustManager checking against the local Syncthing instance's configured https certificate.
 *
 * Based on http://stackoverflow.com/questions/16719959#16759793
 *
 * Syncthing serves the certificate in https-cert.pem: the self-signed one it generated, or one the
 * user put there (see https://github.com/researchxxl/syncthing-android/issues/222). The app accepts
 * exactly that certificate. That the connection stays on the phone proves nothing, because any app
 * can listen on the port while Syncthing is not running. So do not fall back to the Android trust
 * store, and do not accept other certificates signed by the same key.
 */
public class SyncthingTrustManager implements X509TrustManager {

    private static final String PEM_CERTIFICATE = "-----BEGIN CERTIFICATE-----";

    private final File mHttpsCertPath;

    public SyncthingTrustManager(File httpsCertPath) {
        mHttpsCertPath = httpsCertPath;
    }

    @Override
    @SuppressLint("TrustAllX509TrustManager")
    public void checkClientTrusted(X509Certificate[] chain, String authType)
            throws CertificateException {
    }

    /**
     * Compares the server's own (leaf) certificate byte for byte with the one in https-cert.pem. The
     * handshake proves that the server has its key. Any intermediates after it do not matter.
     */
    @Override
    public void checkServerTrusted(X509Certificate[] certs,
                                   String authType) throws CertificateException {
        if (certs == null || certs.length == 0) {
            throw new CertificateException("Certificate not present!");
        }
        if (!Arrays.equals(certs[0].getEncoded(), readPinnedCertificate().getEncoded())) {
            throw new CertificateException("Presented certificate does not match the pinned certificate!");
        }
    }

    /**
     * Returns the first certificate in https-cert.pem, which is the one Syncthing serves as its own.
     * Read on every handshake, because Syncthing writes a new certificate to the file before it
     * starts to serve it. Like Syncthing, skips text before the certificate: older Android versions
     * cannot parse the file from there.
     */
    private X509Certificate readPinnedCertificate() throws CertificateException {
        try {
            String pem = Files.asCharSource(mHttpsCertPath, Charsets.ISO_8859_1).read();
            int start = pem.indexOf(PEM_CERTIFICATE);
            if (start < 0) {
                throw new CertificateException("No certificate in " + mHttpsCertPath.getName());
            }
            X509Certificate pinned = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(
                            pem.substring(start).getBytes(Charsets.ISO_8859_1)));
            if (pinned == null) {
                throw new CertificateException("Could not read " + mHttpsCertPath.getName());
            }
            return pinned;
        } catch (IOException e) {
            throw new CertificateException("Untrusted Certificate!", e);
        }
    }

    public X509Certificate[] getAcceptedIssuers() {
        return null;
    }
}
