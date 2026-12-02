package com.nutomic.syncthingandroid.onboarding

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.theme.BrandScheme
import com.nutomic.syncthingandroid.theme.Contrast
import com.nutomic.syncthingandroid.theme.WallpaperScheme
import org.junit.Test

/** The onboarding page dots are graphics that show where the user is: 3:1 on the page (R36). */
class PageDotColourTest {

    private val seeds = listOf(
        0xff0f8ecc.toInt(), 0xffb3261e.toInt(), 0xff808080.toInt(), 0xff2e7d32.toInt(),
        0xffffd600.toInt(), 0xff6750a4.toInt(),
    )

    private fun schemes(): List<Pair<String, ColorScheme>> = buildList {
        add("brand light" to BrandScheme.light)
        add("brand dark" to BrandScheme.dark)
        for (seed in seeds) for (dark in listOf(false, true)) for (level in listOf(0.5, 1.0)) {
            add("wallpaper ${Integer.toHexString(seed)} dark=$dark level=$level" to WallpaperScheme.colorScheme(seed, dark, level))
        }
    }

    // SPEC:ui-design:R36
    @Test
    fun pageDots_reachThreeToOne_onSurface() {
        val failed = mutableListOf<String>()
        for ((tag, s) in schemes()) for (selected in listOf(true, false)) {
            val r = Contrast.ratio(pageDotColour(s, selected).toArgb(), s.surface.toArgb())
            if (r < 3.0) failed += "$tag selected=$selected %.2f".format(r)
        }
        assertWithMessage(failed.joinToString("\n")).that(failed).isEmpty()
    }

    // SPEC:ui-design:R36
    @Test
    fun currentPageDot_differsFromTheOthers() {
        for ((tag, s) in schemes()) {
            assertWithMessage(tag).that(pageDotColour(s, true)).isNotEqualTo(pageDotColour(s, false))
        }
    }
}
