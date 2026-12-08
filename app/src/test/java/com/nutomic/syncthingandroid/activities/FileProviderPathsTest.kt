package com.nutomic.syncthingandroid.activities

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * The FileProvider serves only what the app hands to other apps (res/xml/file_paths.xml): shared
 * storage, camera photos, and logs copied into cache/shared/. The app's own files folder (config,
 * keys) and the rest of its cache have no root. Checked on the config rather than through
 * FileProvider, whose path matching does not work on Windows file paths.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class FileProviderPathsTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun roots(): List<Triple<String, String, String>> {
        val parser = context.resources.getXml(R.xml.file_paths)
        val roots = mutableListOf<Triple<String, String, String>>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name != "paths") {
                val ns = "http://schemas.android.com/apk/res/android"
                roots += Triple(
                    parser.name,
                    parser.getAttributeValue(ns, "name") ?: parser.getAttributeValue(null, "name"),
                    parser.getAttributeValue(ns, "path") ?: parser.getAttributeValue(null, "path") ?: "",
                )
            }
        }
        return roots
    }

    @Test
    fun roots_leaveAppPrivateFilesOut() {
        val roots = roots()
        assertThat(roots.map { it.first }).containsNoneOf("files-path", "root-path", "external-files-path")
        assertThat(roots.filter { it.first == "cache-path" }.map { it.third }).containsExactly("shared/")
        // FileProvider keys roots by name: a repeated name silently replaces the earlier root.
        assertThat(roots.map { it.second }).containsNoDuplicates()
    }

    @Test
    fun copyForSharing_landsInSharedCache_withSameContent() {
        val log = File(context.filesDir, "syncthing.log").apply { writeText("line 1\nline 2\n") }
        val copy = LogActivity.copyForSharing(context, log)
        assertThat(copy.parentFile).isEqualTo(File(context.cacheDir, "shared"))
        assertThat(copy.name).isEqualTo("syncthing.log")
        assertThat(copy.readText()).isEqualTo("line 1\nline 2\n")
    }

    @Test
    fun copyForSharing_overwritesAnOlderCopy() {
        val log = File(context.cacheDir, "android.log").apply { writeText("old") }
        LogActivity.copyForSharing(context, log)
        log.writeText("new")
        assertThat(LogActivity.copyForSharing(context, log).readText()).isEqualTo("new")
    }
}
