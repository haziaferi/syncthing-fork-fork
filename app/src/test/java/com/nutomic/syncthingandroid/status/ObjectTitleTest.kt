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
import java.io.File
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
    fun layout_rowsInTheOrderOfTheAppWideScreen() {
        val activity = Robolectric.buildActivity(ForkThemedActivity::class.java).setup().get()
        val root = activity.layoutInflater.inflate(R.layout.activity_sync_conditions, FrameLayout(activity), false)
        // Each row's control here, and the value the same row shows on the app-wide screen.
        val rows = mapOf(
            R.id.sync_on_wifi_title to "runOnWifi",
            R.id.sync_on_metered_wifi_title to "runOnMeteredWifi",
            R.id.sync_on_whitelisted_wifi_title to "runOnSpecifiedSsid",
            R.id.sync_on_mobile_data_title to "runOnMobileData",
            R.id.sync_on_power_source_title to "powerSource",
        )
        // Each control sits in its own row; the rows share the list's parent.
        val list = root.findViewById<View>(R.id.sync_on_wifi_title).parent.parent as ViewGroup
        val here = rows.keys.sortedBy { childHolding(list, root.findViewById(it)) }.map { rows.getValue(it) }

        val screen = "src/main/java/com/nutomic/syncthingandroid/settings/SettingsRunConditionsScreen.kt"
        val appWide = Regex("\\bvalue = (\\w+),").findAll(File(screen).readText())
            .map { it.groupValues[1] }.filter { it in rows.values }.toList()
        assertThat(appWide).hasSize(rows.size)
        assertThat(here).containsExactlyElementsIn(appWide).inOrder()
    }
}
