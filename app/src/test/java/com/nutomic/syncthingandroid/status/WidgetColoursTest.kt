package com.nutomic.syncthingandroid.status

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.theme.Contrast
import com.nutomic.syncthingandroid.theme.WallpaperScheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class WidgetColoursTest {

    private fun resourcePalette(): WidgetPalette {
        val c = ApplicationProvider.getApplicationContext<Context>()
        return WidgetPalette(
            surface = c.getColor(R.color.fork_widget_surface),
            onSurface = c.getColor(R.color.fork_widget_on_surface),
            onSurfaceVariant = c.getColor(R.color.fork_widget_on_surface_variant),
            primary = c.getColor(R.color.fork_widget_primary),
            error = c.getColor(R.color.fork_widget_error),
        )
    }

    // SPEC:ui-design:R04
    @Test
    fun brandResources_matchBrandScheme() {
        assertThat(resourcePalette()).isEqualTo(WidgetColours.brand(false))
    }

    // SPEC:ui-design:R04
    @Test
    @Config(qualifiers = "night")
    fun brandResources_matchBrandScheme_night() {
        assertThat(resourcePalette()).isEqualTo(WidgetColours.brand(true))
    }

    // SPEC:ui-design:R36
    @Test
    fun palette_textAndIcons_meetFloors() {
        val seeds = listOf(0xff0f8ecc.toInt(), 0xffb3261e.toInt(), 0xffffd600.toInt())
        for (dark in listOf(false, true)) {
            val palettes = listOf("brand" to WidgetColours.brand(dark)) +
                seeds.map { "seed=${Integer.toHexString(it)}" to WidgetColours.of(WallpaperScheme.colorScheme(it, dark, 0.5)) }
            for ((tag, p) in palettes) {
                fun check(name: String, fg: Int, floor: Double) {
                    val r = Contrast.ratio(fg, p.surface)
                    assertWithMessage("$tag dark=$dark $name").that(r).isAtLeast(floor)
                }
                check("onSurface", p.onSurface, 7.0)
                check("onSurfaceVariant", p.onSurfaceVariant, 7.0)
                check("primary", p.primary, 3.0)
                check("error", p.error, 3.0)
            }
        }
    }

    @Test
    fun tint_picksTheRoleColour() {
        val p = WidgetColours.brand(false)
        assertThat(p.tint(WidgetTint.PRIMARY)).isEqualTo(p.primary)
        assertThat(p.tint(WidgetTint.MUTED)).isEqualTo(p.onSurfaceVariant)
        assertThat(p.tint(WidgetTint.ERROR)).isEqualTo(p.error)
    }

    @Test
    fun isWide_threshold() {
        assertThat(WidgetLayouts.isWide(249)).isFalse()
        assertThat(WidgetLayouts.isWide(250)).isTrue()
        assertThat(WidgetLayouts.isWide(400)).isTrue()
    }
}
