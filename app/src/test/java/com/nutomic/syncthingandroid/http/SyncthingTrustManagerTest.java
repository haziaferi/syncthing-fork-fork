package com.nutomic.syncthingandroid.http;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertThrows;

import com.google.common.base.Charsets;
import com.google.common.io.Files;
import com.nutomic.syncthingandroid.util.Util;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.lang.reflect.Field;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * The app talks only to a server that presents exactly the certificate in https-cert.pem. Any app
 * on the phone can listen on the Web GUI port while Syncthing is not running, and the first request
 * already carries the API key.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class SyncthingTrustManagerTest {

    private static final String AUTH_TYPE = "ECDHE_ECDSA";

    @Rule
    public final TemporaryFolder mFolder = new TemporaryFolder();

    private File mHttpsCert;
    private X509TrustManager mTrustManager;

    @Before
    public void setUp() throws Exception {
        mHttpsCert = new File(mFolder.getRoot(), "https-cert.pem");
        mTrustManager = new SyncthingTrustManager(mHttpsCert);
        // The phone trusts "root", as if the user had installed it.
        setOsTrustManager(trusting(TestHttpsCerts.chain("root")[0]));
    }

    @After
    public void tearDown() throws Exception {
        setOsTrustManager(null);
    }

    @Test
    public void pinnedCertificate_isTrusted() throws Exception {
        pin(TestHttpsCerts.chain("pinned"));
        mTrustManager.checkServerTrusted(TestHttpsCerts.chain("pinned"), AUTH_TYPE);
    }

    @Test
    public void pinnedChain_isTrusted_whateverFollowsTheLeaf() throws Exception {
        // A user's own certificate: leaf plus intermediates in https-cert.pem, served as they are.
        X509Certificate[] chain = TestHttpsCerts.chain("leaf");
        assertThat(chain).hasLength(3);
        pin(chain);
        mTrustManager.checkServerTrusted(chain, AUTH_TYPE);
        mTrustManager.checkServerTrusted(new X509Certificate[]{chain[0]}, AUTH_TYPE);
    }

    @Test
    public void pinnedCertificate_isTrusted_withTextBeforeIt() throws Exception {
        // As "openssl pkcs12 -nokeys" writes it. Syncthing skips the text.
        Files.asCharSink(mHttpsCert, Charsets.US_ASCII).write("Bag Attributes\n    friendlyName: gui\n"
                + "subject=CN = pinned\n" + TestHttpsCerts.pem(TestHttpsCerts.chain("pinned")));
        mTrustManager.checkServerTrusted(TestHttpsCerts.chain("pinned"), AUTH_TYPE);
    }

    @Test
    public void renewedCertificate_isTrusted_onceItIsInTheFile() throws Exception {
        // Syncthing writes a new certificate to the file before it serves it.
        pin(TestHttpsCerts.chain("pinned"));
        assertRefused(TestHttpsCerts.chain("other"));
        pin(TestHttpsCerts.chain("other"));
        mTrustManager.checkServerTrusted(TestHttpsCerts.chain("other"), AUTH_TYPE);
        assertRefused(TestHttpsCerts.chain("pinned"));
    }

    @Test
    public void anotherCertificate_isRefused() throws Exception {
        pin(TestHttpsCerts.chain("pinned"));
        assertRefused(TestHttpsCerts.chain("other"));
    }

    @Test
    public void certificateSignedByThePinnedKey_isRefused() throws Exception {
        pin(TestHttpsCerts.chain("pinned"));
        assertRefused(TestHttpsCerts.chain("signedbypinned")[0]);
        assertRefused(TestHttpsCerts.chain("signedbypinned"));
    }

    @Test
    public void certificateTrustedByAndroid_isRefused() throws Exception {
        X509Certificate[] chain = TestHttpsCerts.chain("leaf");
        Util.getOsTrustManager().checkServerTrusted(chain, AUTH_TYPE);   // the phone does trust it
        pin(TestHttpsCerts.chain("pinned"));
        assertRefused(chain);
    }

    @Test
    public void pinnedCertificate_isRefused_behindAnotherLeaf() throws Exception {
        pin(TestHttpsCerts.chain("pinned"));
        assertRefused(TestHttpsCerts.chain("other")[0], TestHttpsCerts.chain("pinned")[0]);
    }

    @Test
    public void emptyChain_isRefused() throws Exception {
        pin(TestHttpsCerts.chain("pinned"));
        assertRefused();
        assertRefused((X509Certificate[]) null);
    }

    @Test
    public void missingFile_refusesEverything() throws Exception {
        assertThat(mHttpsCert.exists()).isFalse();
        assertRefused(TestHttpsCerts.chain("pinned"));
        assertRefused(TestHttpsCerts.chain("leaf"));
        assertRefused();
    }

    @Test
    public void unreadableFile_refusesEverything() throws Exception {
        for (String content : new String[]{"", "not a certificate", "-----BEGIN CERTIFICATE-----\nAAAA\n"}) {
            Files.asCharSink(mHttpsCert, Charsets.US_ASCII).write(content);
            assertRefused(TestHttpsCerts.chain("pinned"));
            assertRefused(TestHttpsCerts.chain("leaf"));
        }
    }

    private void assertRefused(X509Certificate... chain) {
        assertThrows(CertificateException.class, () -> mTrustManager.checkServerTrusted(chain, AUTH_TYPE));
    }

    private void pin(X509Certificate... certificates) throws Exception {
        Files.asCharSink(mHttpsCert, Charsets.US_ASCII).write(TestHttpsCerts.pem(certificates));
    }

    private static X509TrustManager trusting(X509Certificate root) throws Exception {
        KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());
        keyStore.load(null);
        keyStore.setCertificateEntry("root", root);
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(keyStore);
        for (TrustManager trustManager : factory.getTrustManagers()) {
            if (trustManager instanceof X509TrustManager) {
                return (X509TrustManager) trustManager;
            }
        }
        throw new IllegalStateException("no X509TrustManager");
    }

    /** Unit tests have no "AndroidCAStore", so put a stand-in where Util keeps the phone's trust manager. */
    private static void setOsTrustManager(X509TrustManager trustManager) throws Exception {
        Field cached = Util.class.getDeclaredField("sOsTrustManager");
        cached.setAccessible(true);
        cached.set(null, trustManager);
        Field initialized = Util.class.getDeclaredField("sOsTrustManagerInitialized");
        initialized.setAccessible(true);
        initialized.set(null, trustManager != null);
    }
}
