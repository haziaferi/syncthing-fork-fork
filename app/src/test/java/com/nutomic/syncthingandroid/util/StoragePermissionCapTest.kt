package com.nutomic.syncthingandroid.util

import android.Manifest
import android.app.Activity
import com.google.common.truth.Truth.assertThat
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.w3c.dom.Element

/**
 * WRITE_EXTERNAL_STORAGE is declared only up to Android 10 (API 29): from Android 11 the app
 * asks for all-files access instead, so a newer phone never lists the old permission.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class StoragePermissionCapTest {

    private val ns = "http://schemas.android.com/apk/res/android"

    @Test
    fun manifest_capsWriteExternalStorageAtApi29() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val uses = doc.getElementsByTagName("uses-permission")
        val write = (0 until uses.length).map { uses.item(it) as Element }
            .single { it.getAttributeNS(ns, "name") == Manifest.permission.WRITE_EXTERNAL_STORAGE }
        assertThat(write.getAttributeNS(ns, "maxSdkVersion")).isEqualTo("29")
    }

    @Test
    @Config(sdk = [29])
    fun android10_asksForWriteExternalStorage() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        PermissionUtil.requestStoragePermission(activity, 1)
        assertThat(shadowOf(activity).lastRequestedPermission?.requestedPermissions)
            .asList().containsExactly(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    @Test
    @Config(sdk = [30])
    fun android11_neverAsksForWriteExternalStorage() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        PermissionUtil.requestStoragePermission(activity, 1)
        assertThat(shadowOf(activity).lastRequestedPermission).isNull()
    }
}
