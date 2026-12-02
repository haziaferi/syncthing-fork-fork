package com.nutomic.syncthingandroid.theme

import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nutomic.syncthingandroid.theme.mcu.hct.Hct

/**
 * Spec ui-design R36's text floor (7:1) on every container a text colour is drawn on, for any
 * scheme: Material Color Utilities targets its contrast at the scheme's extreme surface, which
 * leaves surfaceVariant (dark) and the on-container labels short of 7:1. Colours that fall short
 * move in HCT tone only, so their hue and chroma stay; nothing that already clears the floor moves.
 * API 31 like the vendored Material Color Utilities: at runtime only the wallpaper scheme uses it;
 * the brand scheme's constants were built with it in a test.
 */
@RequiresApi(31)
object ContrastFloors {

    const val TEXT = 7.0
    const val ICON = 3.0
    private const val STEP = 0.25

    /** Backgrounds that text is drawn on, after surfaceVariant is folded into surfaceContainerHighest. */
    fun surfaces(s: ColorScheme): List<Color> = listOf(
        s.surface,
        s.surfaceContainerLowest,
        s.surfaceContainerLow,
        s.surfaceContainer,
        s.surfaceContainerHigh,
        s.surfaceContainerHighest,
        s.surfaceVariant,
    )

    /**
     * [scheme] with every text role at [TEXT] or more on every surface and on its own fill, and
     * every colour in [icons] at [ICON] or more on every surface. The icons are fixed colours drawn
     * whatever the scheme (the status colours, R06), so the container steps move towards surface,
     * as little as they need, until the icons clear the floor.
     */
    fun apply(scheme: ColorScheme, icons: List<Color> = emptyList()): ColorScheme {
        // Material 3 now draws chips and fields on surfaceContainerHighest; the older surfaceVariant
        // (tone 30 in dark) sits above every container and would pull muted text towards body text.
        var s = scheme.copy(surfaceVariant = scheme.surfaceContainerHighest)
        if (icons.isNotEmpty()) {
            val surfaceTone = Hct.fromInt(s.surface.toArgb()).tone
            fun fit(container: Color) = towardsSurface(container, surfaceTone, icons)
            s = s.copy(
                surfaceContainerLowest = fit(s.surfaceContainerLowest),
                surfaceContainerLow = fit(s.surfaceContainerLow),
                surfaceContainer = fit(s.surfaceContainer),
                surfaceContainerHigh = fit(s.surfaceContainerHigh),
                surfaceContainerHighest = fit(s.surfaceContainerHighest),
            )
            s = s.copy(surfaceVariant = s.surfaceContainerHighest)
        }
        val grounds = surfaces(s)
        s = s.copy(
            onSurface = onGrounds(s.onSurface, grounds),
            onSurfaceVariant = onGrounds(s.onSurfaceVariant, grounds),
            primary = onGrounds(s.primary, grounds),
            error = onGrounds(s.error, grounds),
            secondary = onGrounds(s.secondary, grounds),
            tertiary = onGrounds(s.tertiary, grounds),
        )
        val (onPrimary, primary) = labelOnFill(s.onPrimary, s.primary, fillFixed = true)
        val (onError, error) = labelOnFill(s.onError, s.error, fillFixed = true)
        val (onPc, pc) = labelOnFill(s.onPrimaryContainer, s.primaryContainer)
        val (onSc, sc) = labelOnFill(s.onSecondaryContainer, s.secondaryContainer)
        val (onTc, tc) = labelOnFill(s.onTertiaryContainer, s.tertiaryContainer)
        val (onEc, ec) = labelOnFill(s.onErrorContainer, s.errorContainer)
        val (inverseOn, inverse) = labelOnFill(s.inverseOnSurface, s.inverseSurface)
        // Snackbar actions draw inversePrimary on inverseSurface: check it again on the final fill.
        val (inversePrimary, _) = labelOnFill(s.inversePrimary, inverse, fillFixed = true)
        return s.copy(
            inversePrimary = inversePrimary,
            onPrimary = onPrimary, primary = primary,
            onError = onError, error = error,
            onPrimaryContainer = onPc, primaryContainer = pc,
            onSecondaryContainer = onSc, secondaryContainer = sc,
            onTertiaryContainer = onTc, tertiaryContainer = tc,
            onErrorContainer = onEc, errorContainer = ec,
            inverseOnSurface = inverseOn, inverseSurface = inverse,
        )
    }

    private fun ratio(a: Color, b: Color) = Contrast.ratio(a.toArgb(), b.toArgb())

    private fun worst(text: Color, grounds: List<Color>) = grounds.minOf { ratio(text, it) }

    /** [container] moved towards [surfaceTone] until every icon clears [ICON] on it, or it reaches surface. */
    private fun towardsSurface(container: Color, surfaceTone: Double, icons: List<Color>): Color {
        fun ok(c: Color) = icons.all { ratio(it, c) >= ICON }
        if (ok(container)) return container
        val hct = Hct.fromInt(container.toArgb())
        val up = hct.tone < surfaceTone
        var tone = hct.tone
        var c = container
        while (!ok(c)) {
            tone += if (up) STEP else -STEP
            if (if (up) tone > surfaceTone else tone < surfaceTone) return c
            c = Color(Hct.from(hct.hue, hct.chroma, tone).toInt())
        }
        return c
    }

    /** [text] moved away from [grounds] (lighter on dark grounds, darker on light) until it clears the floor on all. */
    private fun onGrounds(text: Color, grounds: List<Color>): Color {
        if (worst(text, grounds) >= TEXT) return text
        val darkGrounds = Hct.fromInt(grounds.first().toArgb()).tone < 50.0
        return walk(text, up = darkGrounds) { worst(it, grounds) >= TEXT }
    }

    /**
     * A label and the fill it sits on. The label moves first, away from the fill; if it reaches
     * black or white and still falls short, the fill moves away from the label. A fill that is
     * itself a text colour ([fillFixed]) never moves: only its label does.
     */
    private fun labelOnFill(label: Color, fill: Color, fillFixed: Boolean = false): Pair<Color, Color> {
        if (ratio(label, fill) >= TEXT) return label to fill
        val labelUp = Hct.fromInt(fill.toArgb()).tone < 50.0
        val moved = walk(label, up = labelUp) { ratio(it, fill) >= TEXT }
        if (ratio(moved, fill) >= TEXT || fillFixed) return moved to fill
        return moved to walk(fill, up = !labelUp) { ratio(moved, it) >= TEXT }
    }

    /** Steps [colour]'s tone up or down, hue and chroma kept, until [done] or the tone runs out. */
    private fun walk(colour: Color, up: Boolean, done: (Color) -> Boolean): Color {
        val hct = Hct.fromInt(colour.toArgb())
        var tone = hct.tone
        var c = colour
        while (!done(c)) {
            tone += if (up) STEP else -STEP
            if (tone !in 0.0..100.0) return c
            c = Color(Hct.from(hct.hue, hct.chroma, tone).toInt())
        }
        return c
    }
}
