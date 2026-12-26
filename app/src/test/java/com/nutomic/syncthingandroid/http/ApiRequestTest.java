package com.nutomic.syncthingandroid.http;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import static org.junit.Assert.assertThrows;

import androidx.test.core.app.ApplicationProvider;

import com.google.common.base.Charsets;
import com.google.common.io.ByteStreams;
import com.google.common.io.Files;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

/**
 * Where a REST API request goes and who may answer it. The handshake tests use a real HTTPS server
 * on the loopback address, as another app on the phone could run one, and a connection set up as
 * {@link ApiRequest} does it. Volley itself cannot load in a unit test.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 37)
public class ApiRequestTest {

    private static final String API_KEY_HEADER = "X-API-Key: secret";

    @Rule
    public final TemporaryFolder mFolder = new TemporaryFolder();

    private File mHttpsCert;
    private SSLServerSocket mServer;

    /** Every line of HTTP the server received. */
    private final List<String> mReceived = new CopyOnWriteArrayList<>();

    @Before
    public void setUp() throws Exception {
        mHttpsCert = new File(mFolder.getRoot(), "https-cert.pem");
        Files.asCharSink(mHttpsCert, Charsets.US_ASCII)
                .write(TestHttpsCerts.pem(TestHttpsCerts.chain("pinned")));
    }

    @After
    public void tearDown() throws Exception {
        if (mServer != null) {
            mServer.close();
        }
    }

    @Test
    public void everyRequest_goesToTheLoopbackAddress() throws Exception {
        for (String address : new String[]{"0.0.0.0:9000", "127.0.0.1:9000", "localhost:9000", "192.168.1.2:9000"}) {
            ApiRequest request = new ApiRequest(ApplicationProvider.getApplicationContext(),
                    new URL("https://" + address), GetRequest.URI_VERSION, "secret") {
            };
            assertWithMessage(address).that(request.buildUri(Collections.emptyMap()).toString())
                    .isEqualTo("https://127.0.0.1:9000/rest/system/version");
        }
    }

    @Test
    public void onlyTheLoopbackAddress_passesTheHostCheck() {
        assertThat(ApiRequest.LOOPBACK_ONLY.verify("127.0.0.1", null)).isTrue();
        for (String host : new String[]{"192.168.1.2", "0.0.0.0", "example.com", "127.0.0.1.example.com", ""}) {
            assertWithMessage(host).that(ApiRequest.LOOPBACK_ONLY.verify(host, null)).isFalse();
        }
    }

    @Test
    public void syncthingsOwnCertificate_getsTheRequest() throws Exception {
        // The certificate does not name 127.0.0.1, as Syncthing's does not either.
        assertThat(requestTo("127.0.0.1", serve("pinned"))).isEqualTo("ok");
        assertThat(mReceived).contains(API_KEY_HEADER);
    }

    @Test
    public void anotherHost_neverSeesTheApiKey() throws Exception {
        // Same server and certificate, by a name that could also lead elsewhere.
        int port = serve("pinned");
        IOException refused = assertThrows(IOException.class, () -> requestTo("localhost", port));
        assertThat(refused).hasMessageThat().contains("hostname");
        assertThat(mReceived).isEmpty();
    }

    @Test
    public void anotherAppOnThePort_neverSeesTheApiKey() throws Exception {
        for (String alias : new String[]{"other", "signedbypinned", "leaf"}) {
            int port = serve(alias);
            assertThrows(alias, SSLException.class, () -> requestTo("127.0.0.1", port));
            assertWithMessage(alias).that(mReceived).isEmpty();
        }
    }

    private String requestTo(String host, int port) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) new URL("https://" + host + ":" + port + "/").openConnection();
        ApiRequest.acceptOnlySyncthing(connection, ApiRequest.getSslSocketFactory(mHttpsCert));
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("X-API-Key", "secret");
        return new String(ByteStreams.toByteArray(connection.getInputStream()), Charsets.US_ASCII);
    }

    /** Serves "ok" over HTTPS with the given certificate and returns the port. */
    private int serve(String alias) throws Exception {
        if (mServer != null) {
            mServer.close();
        }
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(TestHttpsCerts.only(alias), TestHttpsCerts.PASSWORD);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keys.getKeyManagers(), null, null);
        SSLServerSocket server = (SSLServerSocket) context.getServerSocketFactory()
                .createServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
        mServer = server;
        Thread thread = new Thread(() -> {
            while (!server.isClosed()) {
                try (SSLSocket socket = (SSLSocket) server.accept()) {
                    answer(socket);
                } catch (IOException e) {
                    // The app hung up, or the test closed the server.
                }
            }
        }, "test-https-server");
        thread.setDaemon(true);
        thread.start();
        return server.getLocalPort();
    }

    private void answer(SSLSocket socket) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), Charsets.US_ASCII));
        String line;
        while ((line = reader.readLine()) != null && !line.isEmpty()) {
            mReceived.add(line);
        }
        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\n"
                + "Content-Length: 2\r\nConnection: close\r\n\r\nok").getBytes(Charsets.US_ASCII));
        socket.getOutputStream().flush();
    }
}
