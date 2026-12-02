package com.nutomic.syncthingandroid.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * R36's floors on every container a text colour is drawn on, not only on `surface`: dialogs sit on
 * surfaceContainerHigh, cards and sheets on the other container steps, chips and fields on
 * surfaceVariant. Both modes, both colour sources (brand, and wallpaper from several seeds at the
 * levels the app uses).
 */
class ContainerContrastTest {

    private val seeds = listOf(
        0xff0f8ecc.toInt(), 0xffb3261e.toInt(), 0xff808080.toInt(), 0xff2e7d32.toInt(),
        0xffffd600.toInt(), 0xff6750a4.toInt(),
    )

    /** Every background a text or icon colour of the app is drawn on. */
    private val surfaces: List<Pair<String, (ColorScheme) -> Color>> = listOf(
        "surface" to { it.surface },
        "surfaceContainerLowest" to { it.surfaceContainerLowest },
        "surfaceContainerLow" to { it.surfaceContainerLow },
        "surfaceContainer" to { it.surfaceContainer },
        "surfaceContainerHigh" to { it.surfaceContainerHigh },
        "surfaceContainerHighest" to { it.surfaceContainerHighest },
        "surfaceVariant" to { it.surfaceVariant },
    )

    /** Every role the app draws text in on those backgrounds. */
    private val textRoles: List<Pair<String, (ColorScheme) -> Color>> = listOf(
        "onSurface" to { it.onSurface },
        "onSurfaceVariant" to { it.onSurfaceVariant },
        "primary" to { it.primary },
        "error" to { it.error },
        "secondary" to { it.secondary },
        "tertiary" to { it.tertiary },
    )

    /** Text on a filled role: the label colour and the fill it sits on. */
    private val filledPairs: List<Triple<String, (ColorScheme) -> Color, (ColorScheme) -> Color>> = listOf(
        Triple("onPrimary/primary", { it.onPrimary }, { it.primary }),
        Triple("onPrimaryContainer/primaryContainer", { it.onPrimaryContainer }, { it.primaryContainer }),
        Triple("onSecondaryContainer/secondaryContainer", { it.onSecondaryContainer }, { it.secondaryContainer }),
        Triple("onTertiaryContainer/tertiaryContainer", { it.onTertiaryContainer }, { it.tertiaryContainer }),
        Triple("onError/error", { it.onError }, { it.error }),
        Triple("onErrorContainer/errorContainer", { it.onErrorContainer }, { it.errorContainer }),
        Triple("inverseOnSurface/inverseSurface", { it.inverseOnSurface }, { it.inverseSurface }),
        // A snackbar's action label.
        Triple("inversePrimary/inverseSurface", { it.inversePrimary }, { it.inverseSurface }),
    )

    private fun schemes(): List<Pair<String, ColorScheme>> = buildList {
        add("brand light" to BrandScheme.light)
        add("brand dark" to BrandScheme.dark)
        for (seed in seeds) for (dark in listOf(false, true)) for (level in listOf(0.5, 1.0)) {
            val tag = "wallpaper seed=${Integer.toHexString(seed)} ${if (dark) "dark" else "light"} level=$level"
            add(tag to WallpaperScheme.colorScheme(seed, dark, level))
        }
    }

    private fun ratio(a: Color, b: Color) = Contrast.ratio(a.toArgb(), b.toArgb())

    private fun failures(floor: Double, check: (ColorScheme, MutableList<Pair<String, Double>>) -> Unit): List<String> {
        val out = mutableListOf<String>()
        for ((tag, scheme) in schemes()) {
            val measured = mutableListOf<Pair<String, Double>>()
            check(scheme, measured)
            for ((pair, r) in measured) if (r < floor) out += "$tag: $pair %.2f".format(r)
        }
        return out
    }

    // SPEC:ui-design:R36
    @Test
    fun textColours_reachSevenToOne_onEveryContainer() {
        val failed = failures(7.0) { s, m ->
            for ((text, fg) in textRoles) for ((surface, bg) in surfaces) {
                m += "$text on $surface" to ratio(fg(s), bg(s))
            }
        }
        assertWithMessage(failed.joinToString("\n")).that(failed).isEmpty()
    }

    // SPEC:ui-design:R36
    @Test
    fun labelsOnFilledRoles_reachSevenToOne() {
        val failed = failures(7.0) { s, m ->
            for ((name, fg, bg) in filledPairs) m += name to ratio(fg(s), bg(s))
        }
        assertWithMessage(failed.joinToString("\n")).that(failed).isEmpty()
    }

    /** Control boundaries (text-field and button outlines) are drawn in outline: 3:1 on every container. */
    // SPEC:ui-design:R36
    @Test
    fun outline_reachesThreeToOne_onEveryContainer() {
        val failed = failures(3.0) { s, m ->
            for ((surface, bg) in surfaces) m += "outline on $surface" to ratio(s.outline, bg(s))
        }
        assertWithMessage(failed.joinToString("\n")).that(failed).isEmpty()
    }

    /** Status icons (R06) take the brand status colours on every container, whatever the colour source. */
    // SPEC:ui-design:R36
    @Test
    fun statusIcons_reachThreeToOne_onEveryContainer() {
        val failed = mutableListOf<String>()
        for ((tag, scheme) in schemes()) {
            val st = StatusColors.brand(tag.contains("dark"))
            for ((name, colour) in listOf(
                "running" to st.running, "paused" to st.paused, "warning" to st.warning,
                "error" to st.error, "success" to st.success,
            )) for ((surface, bg) in surfaces) {
                val r = ratio(colour, bg(scheme))
                if (r < 3.0) failed += "$tag: $name icon on $surface %.2f".format(r)
            }
        }
        assertWithMessage(failed.joinToString("\n")).that(failed).isEmpty()
    }
}
