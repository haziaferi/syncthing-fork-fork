package com.nutomic.syncthingandroid.http

import android.app.Application
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.webgui.WebGuiActivity
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import java.security.cert.X509Certificate

/**
 * The Web GUI screen sends the login with its first request, so it goes on past a certificate error
 * only when the server presents exactly the certificate in https-cert.pem.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class WebGuiCertificateTest {

    private val httpsCert = Constants.getHttpsCertFile(ApplicationProvider.getApplicationContext<Application>())

    @Before
    fun setUp() {
        httpsCert.writeText(TestHttpsCerts.pem(TestHttpsCerts.leaf("pinned")))
    }

    private fun proceeds(certificate: X509Certificate, error: Int): Boolean {
        val activity = Robolectric.buildActivity(WebGuiActivity::class.java).get()
        val client = WebGuiActivity::class.java.getDeclaredField("webViewClient")
            .apply { isAccessible = true }.get(activity) as WebViewClient
        val handler = Shadow.newInstanceOf(SslErrorHandler::class.java)
        client.onReceivedSslError(WebView(activity), handler, SslError(error, certificate, "https://127.0.0.1:8384/"))
        val shadow = shadowOf(handler)
        assertThat(shadow.wasProceedCalled()).isNotEqualTo(shadow.wasCancelCalled())
        return shadow.wasProceedCalled()
    }

    @Test
    fun syncthingsCertificate_isAccepted() {
        for (error in listOf(SslError.SSL_UNTRUSTED, SslError.SSL_IDMISMATCH, SslError.SSL_EXPIRED)) {
            assertWithMessage("$error").that(proceeds(TestHttpsCerts.leaf("pinned"), error)).isTrue()
        }
    }

    @Test
    fun anyOtherCertificate_isRefused() {
        // SSL_IDMISMATCH alone means that Android trusts the certificate, for some other host.
        for (error in listOf(SslError.SSL_UNTRUSTED, SslError.SSL_IDMISMATCH)) {
            assertWithMessage("$error").that(proceeds(TestHttpsCerts.leaf("other"), error)).isFalse()
            assertWithMessage("$error").that(proceeds(TestHttpsCerts.leaf("signedbypinned"), error)).isFalse()
        }
    }

    @Test
    fun aCertificateCreatedWhileTheScreenIsOpen_isAccepted() {
        httpsCert.writeText(TestHttpsCerts.pem(TestHttpsCerts.leaf("other")))
        assertThat(proceeds(TestHttpsCerts.leaf("other"), SslError.SSL_UNTRUSTED)).isTrue()
        httpsCert.delete()
        assertThat(proceeds(TestHttpsCerts.leaf("other"), SslError.SSL_UNTRUSTED)).isFalse()
    }
}
