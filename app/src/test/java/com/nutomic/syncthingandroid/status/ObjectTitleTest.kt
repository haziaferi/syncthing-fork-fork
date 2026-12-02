package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.Constants
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class ObjectTitleTest {

    private val res: Resources = ApplicationProvider.getApplicationContext<android.app.Application>().resources

    // SPEC:ui-design:R16
    @Test
    fun named_runConditionsPhotos() {
        val title = ObjectTitle.of(res, "Photos", Constants.PREF_OBJECT_PREFIX_FOLDER + "abcd-1234")

        assertThat(title).isEqualTo("Run conditions: Photos")
    }

    // SPEC:ui-design:R16
    @Test
    fun blankName_usesIdWithoutPrefix() {
        assertThat(ObjectTitle.of(res, "", Constants.PREF_OBJECT_PREFIX_FOLDER + "abcd-1234"))
            .isEqualTo("Run conditions: abcd-1234")
        assertThat(ObjectTitle.of(res, null, Constants.PREF_OBJECT_PREFIX_DEVICE + "DEVICE-ID"))
            .isEqualTo("Run conditions: DEVICE-ID")
        assertThat(ObjectTitle.of(res, "  ", Constants.PREF_OBJECT_PREFIX_FOLDER + "x"))
            .isEqualTo("Run conditions: x")
    }

    // Copied from theme/XmlInflationTest: inflating through an activity runs AppCompat's view factory.
    class ForkThemedActivity : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_SyncthingFork)
            super.onCreate(savedInstanceState)
        }
    }

    /** The child of [ancestor] that holds [view]. */
    private fun childHolding(ancestor: ViewGroup, view: View): Int {
        var v = view
        while (v.parent !== ancestor) v = v.parent as View
        return ancestor.indexOfChild(v)
    }

    // SPEC:ui-design:R16
    @Test
    fun layout_meteredWifiBeforeSelectedNetworks() {
        val activity = Robolectric.buildActivity(ForkThemedActivity::class.java).setup().get()
        val root = activity.layoutInflater.inflate(R.layout.activity_sync_conditions, FrameLayout(activity), false)
        val metered = root.findViewById<View>(R.id.sync_on_metered_wifi_title)
        val selected = root.findViewById<View>(R.id.sync_on_whitelisted_wifi_title)
        // Each switch sits in its own row; the rows share the list's parent.
        val list = metered.parent.parent as ViewGroup
        assertThat(selected.parent.parent).isSameInstanceAs(list)

        assertThat(childHolding(list, metered)).isLessThan(childHolding(list, selected))
    }
}
