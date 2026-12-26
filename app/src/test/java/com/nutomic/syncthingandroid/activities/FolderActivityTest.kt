package com.nutomic.syncthingandroid.activities

import android.content.ComponentName
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.model.Folder
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** What the folder screen starts a new folder with. */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class FolderActivityTest {

    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    @Test
    fun newFolder_cleansOldVersionsEveryHour() {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, SyncthingService::class.java))
        ConfigXmlTestSupport.installFixture(app, "basic.xml")
        val activity = Robolectric.buildActivity(FolderActivity::class.java, FolderActivity.createIntent(app))
            .setup().get()

        val versioning = ReflectionHelpers.getField<Folder>(activity, "mFolder").versioning
        assertThat(versioning.type).isEqualTo("trashcan")
        // 0 would turn Syncthing's own cleanup off.
        assertThat(versioning.cleanupIntervalS).isEqualTo(3600)
    }
}
