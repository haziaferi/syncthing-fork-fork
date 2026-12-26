package com.nutomic.syncthingandroid.activities

import android.os.StrictMode
import androidx.appcompat.widget.Toolbar
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opens the per-folder run conditions screen; its words are tested in ObjectTitleTest. */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37], qualifiers = "en")
class SyncConditionsActivityTest {

    @After
    fun tearDown() {
        // SyncthingApp sets these for the whole process, which other tests share.
        GlanceSurfaces.resetForTest()
        StrictMode.setVmPolicy(StrictMode.VmPolicy.LAX)
    }

    // SPEC:ui-design:R16
    @Test
    fun openedFromAFolder_theTitleNamesIt() {
        val intent = SyncConditionsActivity.createIntent(
            ApplicationProvider.getApplicationContext(),
            Constants.PREF_OBJECT_PREFIX_FOLDER + "abcd-1234",
            "Photos",
        )

        val activity = Robolectric.buildActivity(SyncConditionsActivity::class.java, intent)
            .create().postCreate(null).get()

        assertThat(activity.findViewById<Toolbar>(R.id.toolbar).title.toString())
            .isEqualTo("Run conditions: Photos")
    }
}
