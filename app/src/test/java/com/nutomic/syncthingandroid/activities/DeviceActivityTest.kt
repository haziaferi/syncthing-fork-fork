package com.nutomic.syncthingandroid.activities

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.util.ReflectionHelpers
import java.io.File

/**
 * Saving a device sends only the folders whose sharing with it was changed on that screen, also after
 * Android built the screen again, as it does when the phone is turned.
 */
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

        /** The IDs of the folders and devices that were saved. */
        val sent = mutableListOf<String>()

        override fun updateFolder(restApi: RestApi?, folder: Folder) {
            sent += folder.id
            xml.updateFolder(folder)
        }

        override fun updateDevice(restApi: RestApi?, device: Device) {
            sent += device.deviceID
            xml.updateDevice(device)
        }

        fun folder(id: String): Folder = xml.folders.single { it.id == id }
        fun device(id: String): Device = xml.getDevices(false).single { it.deviceID == id }

        fun changeElsewhere(id: String) = xml.updateFolder(folder(id).apply {
            label = "new label"
            paused = true
            rescanIntervalS = 60
        })
    }

    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()
    private lateinit var configFile: File
    private lateinit var config: LiveConfig

    @Before
    fun setUp() {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, SyncthingService::class.java))
        configFile = ConfigXmlTestSupport.installFixture(app, "basic.xml")
        val shared = "<device id=\"$LAPTOP\" introducedBy=\"\"><encryptionPassword>secret</encryptionPassword></device>"
        configFile.writeText(configFile.readText()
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

    private lateinit var controller: ActivityController<DeviceActivity>

    private fun open(intent: Intent): DeviceActivity {
        controller = Robolectric.buildActivity(DeviceActivity::class.java, intent).setup()
        return controller.get().also { ReflectionHelpers.setField(it, "mConfig", config) }
    }

    private fun openLaptop() =
        open(Intent(app, DeviceActivity::class.java).putExtra(DeviceActivity.EXTRA_DEVICE_ID, LAPTOP))

    /** Android saves the screen, closes it and builds it again from what it saved. */
    private fun turnThePhone(): DeviceActivity {
        val before = controller.get()
        controller.recreate()
        return controller.get().also {
            assertThat(it).isNotSameInstanceAs(before)
            ReflectionHelpers.setField(it, "mConfig", config)
        }
    }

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

    private fun DeviceActivity.tick(id: String, encryptionPassword: String) {
        val (toggle, password) = row(id)
        toggle.isChecked = true
        password.setText(encryptionPassword)
    }

    /** What the row of a folder shows: the password if its switch is on, and null if it is off. */
    private fun DeviceActivity.shown(id: String): String? {
        val (toggle, password) = row(id)
        assertThat(password.visibility).isEqualTo(if (toggle.isChecked) View.VISIBLE else View.GONE)
        return if (toggle.isChecked) password.text.toString() else null
    }

    private fun sharedWithLaptop(id: String): String? = config.folder(id).getDevice(LAPTOP)?.encryptionPassword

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

    @Test
    fun turned_untouched_nothingIsSaved() {
        openLaptop()

        val activity = turnThePhone()

        assertThat(activity.shown(SHARED)).isEqualTo("secret")
        assertThat(activity.shown(NOT_SHARED)).isNull()
        activity.save()
        assertThat(config.sent).isEmpty()
    }

    @Test
    fun turned_tickedFolder_isTheOnlyChange() {
        openLaptop().row(NOT_SHARED).first.isChecked = true

        // The second turn starts from what the first one restored.
        turnThePhone()
        val activity = turnThePhone()

        assertThat(activity.shown(SHARED)).isEqualTo("secret")
        assertThat(activity.shown(NOT_SHARED)).isEmpty()
        activity.save()
        assertThat(config.sent).containsExactly(NOT_SHARED, LAPTOP)
        assertThat(sharedWithLaptop(NOT_SHARED)).isEmpty()
        assertThat(sharedWithLaptop(SHARED)).isEqualTo("secret")
    }

    @Test
    fun turned_untickedFolder_isTheOnlyChange() {
        openLaptop().row(SHARED).first.isChecked = false

        val activity = turnThePhone()

        assertThat(activity.shown(SHARED)).isNull()
        assertThat(activity.shown(NOT_SHARED)).isNull()
        activity.save()
        assertThat(config.sent).containsExactly(SHARED, LAPTOP)
        assertThat(sharedWithLaptop(SHARED)).isNull()
    }

    @Test
    fun turned_untickedFolder_keepsItsPasswordForTickingItAgain() {
        openLaptop().row(SHARED).first.isChecked = false

        val activity = turnThePhone()
        activity.row(SHARED).first.isChecked = true

        assertThat(activity.shown(SHARED)).isEqualTo("secret")
    }

    @Test
    fun turned_eachFolderKeepsItsOwnPassword() {
        openLaptop().apply {
            row(SHARED).second.setText("changed")
            tick(NOT_SHARED, "hidden")
        }

        val activity = turnThePhone()

        assertThat(activity.shown(SHARED)).isEqualTo("changed")
        assertThat(activity.shown(NOT_SHARED)).isEqualTo("hidden")
        activity.save()
        assertThat(sharedWithLaptop(SHARED)).isEqualTo("changed")
        assertThat(sharedWithLaptop(NOT_SHARED)).isEqualTo("hidden")
    }

    @Test
    fun turned_folderSharedElsewhereMeanwhile_staysShared() {
        // Android can also close the app in the background, and build the screen again much later.
        openLaptop().row(SHARED).second.setText("changed")
        // The app may have written the file again, with the attributes in another order.
        configFile.writeText(configFile.readText().replace(Regex("<folder [^>]*\\bid=\"$NOT_SHARED\"[^>]*>")) {
            it.value + "<device id=\"$LAPTOP\" introducedBy=\"\"></device>"
        })
        config = LiveConfig(app)
        assertThat(sharedWithLaptop(NOT_SHARED)).isEmpty()

        val activity = turnThePhone()

        assertThat(activity.shown(NOT_SHARED)).isEmpty()
        activity.save()
        assertThat(config.sent).containsExactly(SHARED, LAPTOP)
        assertThat(sharedWithLaptop(SHARED)).isEqualTo("changed")
        assertThat(sharedWithLaptop(NOT_SHARED)).isEmpty()
    }

    @Test
    fun turned_newDevice_folderThatStillListsItStaysUnticked() {
        openNewDevice(LAPTOP).row(NOT_SHARED).first.isChecked = true

        val activity = turnThePhone()

        assertThat(activity.shown(SHARED)).isNull()
        assertThat(activity.shown(NOT_SHARED)).isEmpty()
    }

    @Test
    fun turned_cursorStaysInItsOwnPassword() {
        openLaptop().apply {
            tick(NOT_SHARED, "hidden")
            row(SHARED).second.apply { requestFocus(); setSelection(3) }
        }

        val password = turnThePhone().row(SHARED).second

        assertThat(password.isFocused).isTrue()
        assertThat(password.selectionStart).isEqualTo(3)
        assertThat(password.selectionEnd).isEqualTo(3)
    }

    @Test
    fun turned_folderOfTheCursorIsGone_noOtherPasswordGetsIt() {
        openLaptop().apply {
            tick(NOT_SHARED, "hidden")
            row(SHARED).second.requestFocus()
        }
        configFile.writeText(configFile.readText().replace(" id=\"$SHARED\"", " id=\"another\""))

        val activity = turnThePhone()

        assertThat(activity.shown(NOT_SHARED)).isEqualTo("hidden")
        assertThat(activity.findViewById<View>(R.id.name).isFocused).isTrue()
    }

    @Test
    fun folderAddedFromThisScreen_unsavedChangesStay() {
        val activity = openLaptop()
        activity.tick(NOT_SHARED, "hidden")
        activity.row(SHARED).first.isChecked = false

        activity.onActivityResult(FolderActivity.FOLDER_ADD_CODE, Activity.RESULT_OK, null)

        assertThat(activity.shown(NOT_SHARED)).isEqualTo("hidden")
        assertThat(activity.shown(SHARED)).isNull()
    }
}
