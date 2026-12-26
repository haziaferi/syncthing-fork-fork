package com.nutomic.syncthingandroid.status

import android.content.Context
import android.util.DisplayMetrics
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
                // The button's label is primary too, not only the icon.
                check("primary", p.primary, 7.0)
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

    // SPEC:ui-design:R26 — the switch grows with the text size and never drops below 250 dp.
    @Test
    fun isWide_growsWithTextScale() {
        assertThat(WidgetLayouts.isWide(499, 2f)).isFalse()
        assertThat(WidgetLayouts.isWide(500, 2f)).isTrue()
        assertThat(WidgetLayouts.isWide(324, 1.3f)).isFalse()
        assertThat(WidgetLayouts.isWide(325, 1.3f)).isTrue()
        assertThat(WidgetLayouts.isWide(249, 0.85f)).isFalse()
        assertThat(WidgetLayouts.isWide(250, 0.85f)).isTrue()
    }

    @Test
    fun textScale_isSpOverDp() {
        val metrics = DisplayMetrics().apply {
            density = 2f
            @Suppress("DEPRECATION")
            scaledDensity = 4f
        }
        assertThat(WidgetLayouts.textScale(metrics)).isWithin(0.001f).of(2f)
        // A metrics with no density cannot say; the switch stays at 250 dp.
        assertThat(WidgetLayouts.textScale(DisplayMetrics())).isEqualTo(1f)
    }
}
