package com.nutomic.syncthingandroid.fragments

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.theme.LocalUiDensity
import com.nutomic.syncthingandroid.theme.UiDensity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A drawer row is the 24 dp icon plus R09's one-line padding: 48 dp in Standard and 36 dp in
 * Compact (SPEC:ui-design:R09, within 1 dp).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "xxhdpi")
class DrawerItemDensityTest {

    private fun rowHeightDp(density: UiDensity, enabled: Boolean = true): Float {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var rowPx = 0
        activity.setContent {
            CompositionLocalProvider(LocalUiDensity provides density) {
                DrawerItem(
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                    label = { Text("Settings") },
                    onClick = {},
                    modifier = Modifier.onGloballyPositioned { rowPx = it.size.height },
                    enabled = enabled,
                )
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        return rowPx / activity.resources.displayMetrics.density
    }

    // SPEC:ui-design:R09
    @Test
    fun standard_48dp() {
        assertThat(rowHeightDp(UiDensity.STANDARD)).isWithin(1f).of(48f)
        assertThat(rowHeightDp(UiDensity.STANDARD, enabled = false)).isWithin(1f).of(48f)
    }

    // SPEC:ui-design:R09
    @Test
    fun compact_36dp() {
        assertThat(rowHeightDp(UiDensity.COMPACT)).isWithin(1f).of(36f)
        assertThat(rowHeightDp(UiDensity.COMPACT, enabled = false)).isWithin(1f).of(36f)
    }
}
