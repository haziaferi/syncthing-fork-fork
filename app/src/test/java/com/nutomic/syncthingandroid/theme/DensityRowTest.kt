package com.nutomic.syncthingandroid.theme

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.google.common.truth.Truth.assertThat
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A settings row's height is its text plus R09's padding, in each density, measured on a real
 * Compose layout (SPEC:ui-design:R09 acceptance: within 1 dp).
 */
@RunWith(RobolectricTestRunner::class)
// xxhdpi, as on a phone.
@Config(application = Application::class, sdk = [37], qualifiers = "xxhdpi")
class DensityRowTest {

    /** The row's height minus its text's height, in dp. */
    private fun padding(density: UiDensity, twoLines: Boolean): Float {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var rowPx = 0
        var textTop = 0f
        var textBottom = 0f
        activity.setContent {
            CompositionLocalProvider(LocalUiDensity provides density) {
                ProvidePreferenceLocals(theme = densityPreferenceTheme()) {
                    Preference(
                        title = {
                            Text("Backup folder", Modifier.onGloballyPositioned {
                                textTop = it.positionInRoot().y
                                if (!twoLines) textBottom = textTop + it.size.height
                            })
                        },
                        summary = if (twoLines) {
                            {
                                Text("Internal storage", Modifier.onGloballyPositioned {
                                    textBottom = it.positionInRoot().y + it.size.height
                                })
                            }
                        } else null,
                        modifier = Modifier.onGloballyPositioned { rowPx = it.size.height },
                        onClick = {},
                    )
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        val scale = activity.resources.displayMetrics.density
        return (rowPx - (textBottom - textTop)) / scale
    }

    // SPEC:ui-design:R09
    @Test
    fun standard_oneAndTwoLineRows() {
        assertThat(padding(UiDensity.STANDARD, twoLines = false)).isWithin(1f).of(24f)
        assertThat(padding(UiDensity.STANDARD, twoLines = true)).isWithin(1f).of(26f)
    }

    // SPEC:ui-design:R09
    @Test
    fun compact_oneAndTwoLineRows() {
        assertThat(padding(UiDensity.COMPACT, twoLines = false)).isWithin(1f).of(12f)
        assertThat(padding(UiDensity.COMPACT, twoLines = true)).isWithin(1f).of(12f)
    }
}
