package com.nutomic.syncthingandroid.backup;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class DeviceTagTest {

    /**
     * The first 7 characters of the device ID of {@code backup/cert.pem}, worked out apart from
     * the app: base32 of the SHA-256 of the certificate's DER bytes, as Syncthing derives the ID.
     */
    public static final String FIXTURE_TAG = "NC3LI5P";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** A self-signed test certificate, the shape Syncthing writes as {@code cert.pem}. */
    public static String fixtureCertPem() throws Exception {
        URL url = DeviceTagTest.class.getClassLoader().getResource("backup/cert.pem");
        return new String(Files.readAllBytes(Paths.get(url.toURI())), StandardCharsets.US_ASCII);
    }

    private File write(String content) throws IOException {
        File f = tmp.newFile();
        Files.write(f.toPath(), content.getBytes(StandardCharsets.US_ASCII));
        return f;
    }

    // SPEC:auto-config-backup:R12
    @Test
    public void of_fixtureCertificate_isTheShortDeviceId() throws Exception {
        assertThat(DeviceTag.of(write(fixtureCertPem()))).isEqualTo(FIXTURE_TAG);
    }

    // SPEC:auto-config-backup:R12
    @Test
    public void of_windowsLineEnds_sameTag() throws Exception {
        assertThat(DeviceTag.of(write(fixtureCertPem().replace("\n", "\r\n")))).isEqualTo(FIXTURE_TAG);
    }

    // SPEC:auto-config-backup:R12
    @Test
    public void of_noCertificate_throws() throws Exception {
        assertThrows(IOException.class, () -> DeviceTag.of(write("CERT")));
        assertThrows(IOException.class, () -> DeviceTag.of(
                write("-----BEGIN CERTIFICATE-----\n-----END CERTIFICATE-----\n")));
        assertThrows(IOException.class, () -> DeviceTag.of(new File(tmp.getRoot(), "missing.pem")));
    }
}
