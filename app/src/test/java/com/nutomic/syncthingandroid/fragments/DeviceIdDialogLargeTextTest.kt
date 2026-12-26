package com.nutomic.syncthingandroid.fragments

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeSemantics
import com.nutomic.syncthingandroid.R
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * At 200% text the device ID and its Copy and Share buttons are taller than the dialog, so that
 * part scrolls and Share can still be reached.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "xhdpi")
class DeviceIdDialogLargeTextTest {

    /** A group per line, as a narrow column breaks it at 200%: Robolectric's glyphs have no width. */
    private val deviceId = "AAAAAAA-BBBBBBB-CCCCCCC-DDDDDDD-EEEEEEE-FFFFFFF-GGGGGGG-HHHHHHH".replace("-", "-\n")
    private val qrCode = Bitmap.createBitmap(232, 232, Bitmap.Config.ARGB_8888)

    @Before
    fun setUp() = RuntimeEnvironment.setFontScale(2f)

    /** Whether Share ends inside the area once the part that scrolls is at its end. */
    private fun shareFits(width: Dp, height: Dp, content: @Composable () -> Unit): Boolean {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { MaterialTheme { Box(Modifier.size(width, height)) { content() } } }
        val share = ComposeSemantics.withText(activity, activity.getString(R.string.share_title))
        val scrolls = ComposeSemantics.nodes(activity)
            .mapNotNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
            .sumOf { it.maxValue().toDouble() }
        val bottom = share.positionInRoot.y + share.size.height
        return bottom - scrolls <= height.value * activity.resources.displayMetrics.density + 1
    }

    // SPEC:ui-design:R36
    @Test
    fun landscape_shareCanBeReached() {
        assertThat(shareFits(512.dp, 250.dp) { LandscapeDialogContent(deviceId, qrCode, {}, {}) }).isTrue()
    }

    // SPEC:ui-design:R36
    @Test
    fun portrait_shareCanBeReached() {
        assertThat(shareFits(272.dp, 300.dp) { PortraitDialogContent(deviceId, qrCode, {}, {}) }).isTrue()
    }
}
