package com.nutomic.syncthingandroid.status

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.util.TypedValue
import androidx.annotation.ColorInt
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.theme.BrandScheme
import com.nutomic.syncthingandroid.theme.UiPrefs
import com.nutomic.syncthingandroid.theme.schemeFor
import com.nutomic.syncthingandroid.theme.sourceFor

/**
 * The colours the home-screen widget draws with (SPEC:ui-design:R04, R36): the background is the
 * scheme's surfaceContainer; text and icons are drawn on it.
 */
data class WidgetPalette(
    @ColorInt val surface: Int,
    @ColorInt val onSurface: Int,
    @ColorInt val onSurfaceVariant: Int,
    @ColorInt val primary: Int,
    @ColorInt val error: Int,
) {
    /** The colour of the icon for [t] (SPEC:ui-design:R06). */
    @ColorInt
    fun tint(t: WidgetTint): Int = when (t) {
        WidgetTint.PRIMARY -> primary
        WidgetTint.MUTED -> onSurfaceVariant
        WidgetTint.ERROR -> error
    }
}

object WidgetColours {

    /** The palette for the app's current colour choice (brand, or wallpaper from Android 12). */
    @JvmStatic
    fun palette(context: Context, dark: Boolean): WidgetPalette {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val source = sourceFor(UiPrefs.useWallpaper(prefs, Build.VERSION.SDK_INT), allowWallpaper = true, Build.VERSION.SDK_INT)
        return of(schemeFor(context, source, dark))
    }

    @JvmStatic
    fun brand(dark: Boolean): WidgetPalette = of(if (dark) BrandScheme.dark else BrandScheme.light)

    @JvmStatic
    fun of(scheme: ColorScheme): WidgetPalette = WidgetPalette(
        surface = scheme.surfaceContainer.toArgb(),
        onSurface = scheme.onSurface.toArgb(),
        onSurfaceVariant = scheme.onSurfaceVariant.toArgb(),
        primary = scheme.primary.toArgb(),
        error = scheme.error.toArgb(),
    )
}

/**
 * Which of the widget's two layouts fits a width (SPEC:ui-design:R26). The switch grows with the
 * user's text size: at 200% the 4 x 1 layout's labelled button left the word too little room.
 */
object WidgetLayouts {
    const val WIDE_MIN_DP = 250

    /**
     * How much larger the 14 sp word and button are than at 100% text. Read through
     * [TypedValue], so Android 14's non-linear font scaling is applied as the views apply it.
     */
    @JvmStatic
    fun textScale(metrics: DisplayMetrics): Float {
        val sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, metrics)
        val dp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 14f, metrics)
        val scale = sp / dp
        return if (scale.isFinite()) scale else 1f
    }

    /** The width from which the 4 x 1 layout shows: 250 dp, more with larger text, never less. */
    @JvmStatic
    fun wideMinDp(textScale: Float = 1f): Float = WIDE_MIN_DP * maxOf(1f, textScale)

    @JvmStatic
    fun isWide(minWidthDp: Int, textScale: Float = 1f): Boolean = minWidthDp >= wideMinDp(textScale)
}
