package com.nutomic.syncthingandroid.http

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * The Web GUI screen accepts a certificate only when it is the one in https-cert.pem. It asks when
 * Android does not trust the certificate, so a certificate authority the user installed must not
 * count: a certificate signed by one would be accepted without that comparison.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class NetworkSecurityConfigTest {

    @Test
    fun certificateAuthoritiesTheUserInstalled_areNotTrusted() {
        val parser = ApplicationProvider.getApplicationContext<Application>()
            .resources.getXml(R.xml.network_security_config)
        val sources = mutableListOf<String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "certificates") {
                sources += parser.getAttributeValue(null, "src")
            }
        }
        assertThat(sources).containsExactly("system")
    }
}
