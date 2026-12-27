package com.nutomic.syncthingandroid.activities

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.model.Folder
import com.nutomic.syncthingandroid.model.SharedWithDevice
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.RestApi
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.service.TestData
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import com.nutomic.syncthingandroid.util.ConfigRouter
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

/**
 * What the folder screen starts a new folder with, and that saving sends only what was changed on that
 * screen, also after Android built the screen again, as it does when the phone is turned.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class FolderActivityTest {

    private companion object {
        const val LAPTOP = TestData.DEVICE_A_ID
        const val TABLET = TestData.DEVICE_B_ID
        const val FOLDER = "b-id"
    }

    /** Keeps the saved folders instead of writing them. */
    private class SentFolders(context: Context) : ConfigRouter(context) {
        val sent = mutableListOf<Folder>()
        val sentIgnoreLists = mutableListOf<List<String>>()

        override fun updateFolder(restApi: RestApi?, folder: Folder) {
            sent += folder
        }

        override fun postFolderIgnoreList(restApi: RestApi?, folder: Folder, ignore: Array<String>) {
            sentIgnoreLists += ignore.toList()
        }
    }

    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()
    private val config = SentFolders(app)
    private lateinit var controller: ActivityController<FolderActivity>

    @Before
    fun setUp() {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, SyncthingService::class.java))
        installConfig()
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    /** Two other devices, and the folder shared with those in [passwords], each with its encryption password. */
    private fun installConfig(passwords: Map<String, String> = emptyMap(), label: String = "b") {
        val file = ConfigXmlTestSupport.installFixture(app, "basic.xml")
        val shared = passwords.map { (id, password) ->
            "<device id=\"$id\" introducedBy=\"\"><encryptionPassword>$password</encryptionPassword></device>"
        }.joinToString("")
        file.writeText(file.readText()
            .replace("BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB-BBBBBBB", LAPTOP)
            .replace("CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC-CCCCCCC", TABLET)
            .replaceFirst("label=\"b\"", "label=\"$label\"")
            .replaceFirst("<copiers>", "$shared<copiers>"))
    }

    private fun openFolder(): FolderActivity {
        val intent = Intent(app, FolderActivity::class.java).putExtra(FolderActivity.EXTRA_FOLDER_ID, FOLDER)
        controller = Robolectric.buildActivity(FolderActivity::class.java, intent).setup()
        return controller.get().also { ReflectionHelpers.setField(it, "mConfig", config) }
    }

    /** Android saves the screen, closes it and builds it again from what it saved. */
    private fun turnThePhone(): FolderActivity {
        val before = controller.get()
        controller.recreate()
        return controller.get().also {
            assertThat(it).isNotSameInstanceAs(before)
            ReflectionHelpers.setField(it, "mConfig", config)
        }
    }

    /** The switch and the password field of a device. */
    private fun FolderActivity.row(id: String): Pair<SwitchCompat, EditText> {
        val rows = findViewById<ViewGroup>(R.id.devicesContainer)
        return (0 until rows.childCount).map { rows.getChildAt(it) as ViewGroup }
            .map { it.getChildAt(0) as SwitchCompat to it.getChildAt(1) as EditText }
            .single { (it.first.tag as SharedWithDevice).deviceID == id }
    }

    private fun FolderActivity.tick(id: String, encryptionPassword: String) {
        val (toggle, password) = row(id)
        toggle.isChecked = true
        password.setText(encryptionPassword)
    }

    /** What the row of a device shows: the password if its switch is on, and null if it is off. */
    private fun FolderActivity.shown(id: String): String? {
        val (toggle, password) = row(id)
        assertThat(password.visibility).isEqualTo(if (toggle.isChecked) View.VISIBLE else View.GONE)
        return if (toggle.isChecked) password.text.toString() else null
    }

    private fun FolderActivity.save() {
        onOptionsItemSelected(RoboMenuItem(R.id.save))
        assertThat(isFinishing).isTrue()
    }

    /** The passwords of the other devices the saved folder is shared with. */
    private fun sentPasswords(): Map<String, String> = config.sent.single().sharedWithDevices
        .filter { it.deviceID != ConfigXmlTestSupport.LOCAL_DEVICE_ID }
        .associate { it.deviceID to it.encryptionPassword }

    @Test
    fun newFolder_cleansOldVersionsEveryHour() {
        val activity = Robolectric.buildActivity(FolderActivity::class.java, FolderActivity.createIntent(app))
            .setup().get()

        val versioning = ReflectionHelpers.getField<Folder>(activity, "mFolder").versioning
        assertThat(versioning.type).isEqualTo("trashcan")
        // 0 would turn Syncthing's own cleanup off.
        assertThat(versioning.cleanupIntervalS).isEqualTo(3600)
    }

    @Test
    fun turned_untouched_nothingIsSaved() {
        // One of the two is the last row, whose state all rows used to get.
        for ((shared, other) in listOf(LAPTOP to TABLET, TABLET to LAPTOP)) {
            installConfig(mapOf(shared to "secret"))
            openFolder()

            val activity = turnThePhone()

            assertThat(activity.shown(shared)).isEqualTo("secret")
            assertThat(activity.shown(other)).isNull()
            activity.save()
            assertThat(config.sent).isEmpty()
            assertThat(config.sentIgnoreLists).isEmpty()
        }
    }

    @Test
    fun turned_labelWithSpacesAround_nothingIsSaved() {
        installConfig(label = " b ")
        openFolder()

        turnThePhone().save()

        assertThat(config.sent).isEmpty()
    }

    @Test
    fun turned_tickedDevice_isTheOnlyChange() {
        installConfig(mapOf(LAPTOP to "secret"))
        openFolder().row(TABLET).first.isChecked = true

        turnThePhone()
        val activity = turnThePhone()

        assertThat(activity.shown(LAPTOP)).isEqualTo("secret")
        assertThat(activity.shown(TABLET)).isEmpty()
        activity.save()
        assertThat(sentPasswords()).containsExactly(LAPTOP, "secret", TABLET, "")
        assertThat(config.sent.single().label).isEqualTo("b")
    }

    @Test
    fun turned_untickedDevice_isTheOnlyChange() {
        installConfig(mapOf(LAPTOP to "one", TABLET to "two"))
        openFolder().row(LAPTOP).first.isChecked = false

        val activity = turnThePhone()

        assertThat(activity.shown(LAPTOP)).isNull()
        assertThat(activity.shown(TABLET)).isEqualTo("two")
        activity.save()
        assertThat(sentPasswords()).containsExactly(TABLET, "two")
    }

    @Test
    fun turned_eachDeviceKeepsItsOwnPassword() {
        installConfig(mapOf(LAPTOP to "secret"))
        openFolder().apply {
            row(LAPTOP).second.setText("changed")
            tick(TABLET, "hidden")
        }

        val activity = turnThePhone()

        assertThat(activity.shown(LAPTOP)).isEqualTo("changed")
        assertThat(activity.shown(TABLET)).isEqualTo("hidden")
        activity.save()
        assertThat(sentPasswords()).containsExactly(LAPTOP, "changed", TABLET, "hidden")
    }

    @Test
    fun turned_changedLabel_isSaved() {
        openFolder().findViewById<TextView>(R.id.label).text = "new label "

        turnThePhone().save()

        assertThat(config.sent.single().label).isEqualTo("new label")
    }

    @Test
    fun labelWithSpacesAround_canBeCorrected() {
        installConfig(label = "b ")
        val activity = openFolder()

        activity.findViewById<TextView>(R.id.label).text = "b"
        activity.save()

        assertThat(config.sent.single().label).isEqualTo("b")
    }

    @Test
    fun changedPassword_isSaved() {
        installConfig(mapOf(LAPTOP to "secret"))
        val activity = openFolder()

        activity.row(LAPTOP).second.setText("changed")
        activity.save()

        assertThat(sentPasswords()).containsExactly(LAPTOP, "changed")
    }

    @Test
    fun turned_cursorStaysInItsOwnPassword() {
        installConfig(mapOf(LAPTOP to "secret", TABLET to "hidden"))
        for (id in listOf(LAPTOP, TABLET)) {
            openFolder().row(id).second.apply { requestFocus(); setSelection(3) }

            val password = turnThePhone().row(id).second

            assertThat(password.isFocused).isTrue()
            assertThat(password.selectionStart).isEqualTo(3)
            assertThat(password.selectionEnd).isEqualTo(3)
        }
    }

    /** Newer versions accept no focus on a switch while the screen is built, so there it goes to the label. */
    @Test
    @Config(sdk = [30])
    fun turned_cursorKeysStayOnTheirOwnSwitch() {
        installConfig(mapOf(LAPTOP to "secret", TABLET to "hidden"))
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        for (id in listOf(LAPTOP, TABLET)) {
            assertThat(openFolder().row(id).first.requestFocus()).isTrue()

            assertThat(turnThePhone().row(id).first.isFocused).isTrue()
        }
    }

    @Test
    fun turned_ignoreListChangedAfterwards_isSaved() {
        openFolder()

        val activity = turnThePhone()
        activity.findViewById<TextView>(R.id.edit_ignore_list_content).text = "*.tmp"
        activity.save()

        assertThat(config.sentIgnoreLists).containsExactly(listOf("*.tmp"))
    }

    @Test
    fun turned_newFolder_keepsItsTypedId() {
        controller = Robolectric.buildActivity(FolderActivity::class.java, FolderActivity.createIntent(app)).setup()
        controller.get().findViewById<TextView>(R.id.id).text = "typed-id"

        val activity = turnThePhone()

        assertThat(activity.findViewById<TextView>(R.id.id).text.toString()).isEqualTo("typed-id")
        assertThat(ReflectionHelpers.getField<Folder>(activity, "mFolder").id).isEqualTo("typed-id")
    }
}
