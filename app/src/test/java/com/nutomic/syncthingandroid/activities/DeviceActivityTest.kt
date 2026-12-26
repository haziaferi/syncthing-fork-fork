package com.nutomic.syncthingandroid.activities

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.model.Device
import com.nutomic.syncthingandroid.model.Folder
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.RestApi
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.service.TestData
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import com.nutomic.syncthingandroid.util.ConfigRouter
import com.nutomic.syncthingandroid.util.ConfigXml
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.util.ReflectionHelpers

/** Saving a device sends only the folders whose sharing with it was changed on that screen. */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class DeviceActivityTest {

    private companion object {
        const val LAPTOP = TestData.DEVICE_A_ID
        const val TABLET = TestData.DEVICE_B_ID
        const val SHARED = "b-id"
        const val NOT_SHARED = "a"
    }

    /** Saves into a config that can also change while the screen is open; no file, no Syncthing. */
    private class LiveConfig(context: Context) : ConfigRouter(context) {
        private val xml = ConfigXml(context).apply { loadConfig() }

        override fun updateFolder(restApi: RestApi?, folder: Folder) = xml.updateFolder(folder)
        override fun updateDevice(restApi: RestApi?, device: Device) = xml.updateDevice(device)

        fun folder(id: String): Folder = xml.folders.single { it.id == id }
        fun device(id: String): Device = xml.getDevices(false).single { it.deviceID == id }

        fun changeElsewhere(id: String) = xml.updateFolder(folder(id).apply {
            label = "new label"
            paused = true
            rescanIntervalS = 60
        })
    }

    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()
    private lateinit var config: LiveConfig

    @Before
    fun setUp() {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, SyncthingService::class.java))
        val file = ConfigXmlTestSupport.installFixture(app, "basic.xml")
        val shared = "<device id=\"$LAPTOP\" introducedBy=\"\"><encryptionPassword>secret</encryptionPassword></device>"
        file.writeText(file.readText()
            .replace("BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB", LAPTOP)
            .replaceFirst("<copiers>", "$shared<copiers>"))
        config = LiveConfig(app)
        assertThat(config.folder(SHARED).getDevice(LAPTOP).encryptionPassword).isEqualTo("secret")
        assertThat(config.folder(NOT_SHARED).getDevice(LAPTOP)).isNull()
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    private fun open(intent: Intent): DeviceActivity =
        Robolectric.buildActivity(DeviceActivity::class.java, intent).setup().get()
            .also { ReflectionHelpers.setField(it, "mConfig", config) }

    private fun openLaptop() =
        open(Intent(app, DeviceActivity::class.java).putExtra(DeviceActivity.EXTRA_DEVICE_ID, LAPTOP))

    private fun openNewDevice(id: String) = open(DeviceActivity.createIntent(app)).also {
        it.findViewById<TextView>(R.id.editDeviceId).text = id
    }

    /** The switch and the password field of a folder. */
    private fun DeviceActivity.row(id: String): Pair<SwitchCompat, EditText> {
        val rows = findViewById<ViewGroup>(R.id.foldersContainer)
        return (0 until rows.childCount).map { rows.getChildAt(it) as ViewGroup }
            .map { it.getChildAt(0) as SwitchCompat to it.getChildAt(1) as EditText }
            .single { (it.first.tag as Folder).id == id }
    }

    private fun DeviceActivity.save() {
        onOptionsItemSelected(RoboMenuItem(R.id.save))
        assertThat(isFinishing).isTrue()
    }

    private fun assertChangedElsewhereIsKept(id: String) {
        val folder = config.folder(id)
        assertThat(folder.label).isEqualTo("new label")
        assertThat(folder.paused).isTrue()
        assertThat(folder.rescanIntervalS).isEqualTo(60)
    }

    @Test
    fun renamedDevice_foldersChangedElsewhereMeanwhileStayChanged() {
        val activity = openLaptop()
        config.changeElsewhere(SHARED)
        config.changeElsewhere(NOT_SHARED)

        activity.findViewById<TextView>(R.id.name).text = "new laptop"
        activity.save()

        assertThat(config.device(LAPTOP).name).isEqualTo("new laptop")
        assertChangedElsewhereIsKept(SHARED)
        assertChangedElsewhereIsKept(NOT_SHARED)
        assertThat(config.folder(SHARED).getDevice(LAPTOP).encryptionPassword).isEqualTo("secret")
        assertThat(config.folder(NOT_SHARED).getDevice(LAPTOP)).isNull()
    }

    @Test
    fun folderTicked_onlyThatFolderIsSaved() {
        val activity = openLaptop()
        config.changeElsewhere(SHARED)

        val (toggle, password) = activity.row(NOT_SHARED)
        toggle.isChecked = true
        password.setText("hidden")
        activity.save()

        assertThat(config.folder(NOT_SHARED).getDevice(LAPTOP).encryptionPassword).isEqualTo("hidden")
        assertChangedElsewhereIsKept(SHARED)
    }

    @Test
    fun folderUnticked_isNoLongerShared() {
        val activity = openLaptop()
        config.changeElsewhere(NOT_SHARED)

        activity.row(SHARED).first.isChecked = false
        activity.save()

        assertThat(config.folder(SHARED).getDevice(LAPTOP)).isNull()
        assertChangedElsewhereIsKept(NOT_SHARED)
    }

    @Test
    fun passwordChanged_isSaved() {
        val activity = openLaptop()

        activity.row(SHARED).second.setText("")
        activity.save()

        assertThat(config.folder(SHARED).getDevice(LAPTOP).encryptionPassword).isEmpty()
    }

    @Test
    fun newDevice_isAddedToTheTickedFolderOnly() {
        val activity = openNewDevice(TABLET)
        config.changeElsewhere(SHARED)

        activity.row(NOT_SHARED).first.isChecked = true
        activity.save()

        assertThat(config.device(TABLET).deviceID).isEqualTo(TABLET)
        assertThat(config.folder(NOT_SHARED).getDevice(TABLET)).isNotNull()
        assertChangedElsewhereIsKept(SHARED)
    }

    @Test
    fun newDevice_folderThatStillListsItAndIsNotTicked_isNoLongerShared() {
        // A device removed while Syncthing is stopped stays listed in its folders.
        openNewDevice(LAPTOP).save()

        assertThat(config.folder(SHARED).getDevice(LAPTOP)).isNull()
    }
}
