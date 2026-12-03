package com.nutomic.syncthingandroid.status

import android.content.Context
import android.os.Build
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

/** Which of the widget's two layouts fits a width (SPEC:ui-design:R26). */
object WidgetLayouts {
    const val WIDE_MIN_DP = 250

    @JvmStatic
    fun isWide(minWidthDp: Int): Boolean = minWidthDp >= WIDE_MIN_DP
}
