package com.nutomic.syncthingandroid.backup

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.Constants
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * Neither a cloud backup nor a phone-to-phone transfer copies the app's files: they hold the
 * private key and the backup password, and two phones must not run with one device ID. Android
 * skips a rule whose domain it does not know, and a mode without rules copies everything, so each
 * documented domain is named: https://developer.android.com/identity/data/autobackup
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class DataExtractionRulesTest {

    private val domains = listOf("root", "file", "database", "sharedpref", "external",
        "device_root", "device_file", "device_database", "device_sharedpref")

    /** Mode to its rules, each as "element domain path". */
    private fun rules(): Map<String, List<String>> {
        val parser = ApplicationProvider.getApplicationContext<Application>()
            .resources.getXml(R.xml.data_extraction_rules)
        val rules = mutableMapOf<String, MutableList<String>>()
        var mode = ""
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.depth == 1) {
                continue
            }
            if (parser.depth == 2) {
                mode = parser.name
                rules[mode] = mutableListOf()
            } else {
                rules.getValue(mode) += listOf(parser.name, parser.getAttributeValue(null, "domain"),
                    parser.getAttributeValue(null, "path")).joinToString(" ")
            }
        }
        return rules
    }

    @Test
    fun everyDocumentedDomain_isExcluded_inBothModes() {
        val rules = rules()
        assertThat(rules.keys).containsExactly("cloud-backup", "device-transfer")
        for ((mode, modeRules) in rules) {
            assertWithMessage(mode).that(modeRules).containsExactlyElementsIn(domains.map { "exclude $it ." })
        }
    }

    /** The folders Android itself reads as excluded, from its own (hidden) parser of these rules. */
    private fun excludedByAndroid(mode: String): List<String> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scheme = Class.forName("android.app.backup.FullBackup")
            .getMethod("getBackupSchemeForTest", Context::class.java)
            .invoke(null, app)!!
        val excludes = mutableSetOf<Any>()
        scheme.javaClass.methods.single { it.name == "parseNewBackupSchemeFromXmlLocked" }
            .invoke(scheme, app.resources.getXml(R.xml.data_extraction_rules), mode, excludes,
                mutableMapOf<Any, Any>(), mutableMapOf<Any, Any>())
        return excludes.map { it.javaClass.getMethod("getPath").invoke(it) as String }
    }

    @Test
    fun android_leavesOutTheKeysAndTheSettings() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // The storage Android's parser looks at. In a unit test it is not the app's usual folder.
        val storage = Context::class.java.getMethod("createCredentialProtectedStorageContext").invoke(app) as Context
        for (mode in listOf("cloud-backup", "device-transfer")) {
            assertWithMessage(mode).that(excludedByAndroid(mode)).containsAtLeast(
                storage.dataDir.canonicalPath,
                Constants.getPrivateKeyFile(storage).parentFile!!.canonicalPath,
                File(storage.dataDir, "shared_prefs").canonicalPath,
                storage.getDatabasePath("x").parentFile!!.canonicalPath,
                app.getExternalFilesDir(null)!!.canonicalPath,
            )
        }
    }
}
