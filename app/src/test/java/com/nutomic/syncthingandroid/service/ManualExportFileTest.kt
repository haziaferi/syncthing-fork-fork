package com.nutomic.syncthingandroid.service

import android.content.SharedPreferences
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.InjectingApp
import com.nutomic.syncthingandroid.backup.ui.ConfigResult
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/** What the service does with the manual export's file. */
@RunWith(RobolectricTestRunner::class)
@Config(application = InjectingApp::class, sdk = [37])
class ManualExportFileTest {

    class WithStorage : SyncthingService() {
        override fun haveStorageAccess() = true
    }

    private lateinit var app: InjectingApp
    private lateinit var prefs: SharedPreferences
    private val started = mutableListOf<ServiceController<out SyncthingService>>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        prefs = PreferenceManager.getDefaultSharedPreferences(app)
        prefs.edit().clear().commit()
        LiveRunState.resetForTest()
        // The storage check reads the primary external volume, which Robolectric has none of.
        ShadowEnvironment.addExternalDir("sdcard")
    }

    @After
    fun tearDown() {
        shadowOf(Looper.getMainLooper()).idle()
        started.forEach { it.destroy() }
        LiveRunState.resetForTest()
    }

    private fun <T : SyncthingService> start(type: Class<T>): T =
        Robolectric.buildService(type).also { started.add(it) }.create().get()

    @Test
    fun export_whoseSettingsCopyFails_keepsTheOldFile() {
        ConfigXmlTestSupport.installFixture(app, "basic.xml")
        Constants.getPrivateKeyFile(app).writeText("key")
        Constants.getPublicKeyFile(app).writeText("cert")
        val service = start(WithStorage::class.java)
        val zip = service.backupZipFile
        zip.parentFile!!.mkdirs()
        zip.writeText("the old export")
        // A folder in its place, so the copy cannot be written.
        val settingsCopy = Constants.getSharedPrefsFile(app)
        assertThat(settingsCopy.mkdirs()).isTrue()

        assertThat(service.exportConfigResult()).isInstanceOf(ConfigResult.Failed::class.java)
        assertThat(zip.readText()).isEqualTo("the old export")

        settingsCopy.delete()
        assertThat(service.exportConfigResult()).isEqualTo(ConfigResult.Done)
        assertThat(zip.readText()).isNotEqualTo("the old export")
    }
}
