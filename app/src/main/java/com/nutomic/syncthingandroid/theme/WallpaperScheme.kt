package com.nutomic.syncthingandroid.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.nutomic.syncthingandroid.theme.mcu.dynamiccolor.DynamicColor
import com.nutomic.syncthingandroid.theme.mcu.dynamiccolor.MaterialDynamicColors
import com.nutomic.syncthingandroid.theme.mcu.hct.Hct
import com.nutomic.syncthingandroid.theme.mcu.scheme.SchemeTonalSpot

/**
 * Material You scheme built from the wallpaper's accent colour at a chosen contrast level,
 * with the vendored Material Color Utilities (the platform's own scheme is fixed at level 0).
 */
@RequiresApi(31)
object WallpaperScheme {

    /** The wallpaper accent, `system_accent1_500`, as ARGB. */
    fun seed(context: Context): Int = context.getColor(android.R.color.system_accent1_500)

    /** 1.0 when the system contrast setting is high (API 34+), otherwise 0.5. */
    fun contrastLevel(context: Context): Double {
        if (Build.VERSION.SDK_INT >= 34) {
            val manager = context.getSystemService(UiModeManager::class.java)
            if (manager != null && manager.contrast >= 1.0f) return 1.0
        }
        return 0.5
    }

    private data class Key(val seed: Int, val dark: Boolean, val contrastLevel: Double)

    private const val CACHE_SIZE = 4

    /** The last few schemes built, so nested theme roots and recompositions do not rebuild them. */
    private val cache = object : LinkedHashMap<Key, ColorScheme>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, ColorScheme>?) = size > CACHE_SIZE
    }

    /** The scheme for [seed] at [contrastLevel]; the same inputs return the same instance while it is cached. */
    fun colorScheme(seed: Int, dark: Boolean, contrastLevel: Double): ColorScheme {
        val key = Key(seed, dark, contrastLevel)
        synchronized(cache) { cache[key]?.let { return it } }
        val built = build(seed, dark, contrastLevel)
        synchronized(cache) { cache[key] = built }
        return built
    }

    private fun build(seed: Int, dark: Boolean, contrastLevel: Double): ColorScheme {
        val scheme = SchemeTonalSpot(Hct.fromInt(seed), dark, contrastLevel)
        val c = MaterialDynamicColors()
        // Every role is given, so the light and dark factories differ in nothing; one call serves both.
        // ContrastFloors then lifts what MCU leaves under 7:1 on the containers, and keeps the
        // fixed status icons at 3:1 on them (R36).
        val st = StatusColors.brand(dark)
        return ContrastFloors.apply(raw(scheme, c), listOf(st.running, st.paused, st.warning, st.error, st.success))
    }

    /** The scheme exactly as Material Color Utilities builds it, before [ContrastFloors]. */
    internal fun raw(seed: Int, dark: Boolean, contrastLevel: Double): ColorScheme =
        raw(SchemeTonalSpot(Hct.fromInt(seed), dark, contrastLevel), MaterialDynamicColors())

    private fun raw(scheme: SchemeTonalSpot, c: MaterialDynamicColors): ColorScheme {
        fun DynamicColor.col() = Color(getArgb(scheme))
        return lightColorScheme(
            primary = c.primary().col(),
            onPrimary = c.onPrimary().col(),
            primaryContainer = c.primaryContainer().col(),
            onPrimaryContainer = c.onPrimaryContainer().col(),
            inversePrimary = c.inversePrimary().col(),
            secondary = c.secondary().col(),
            onSecondary = c.onSecondary().col(),
            secondaryContainer = c.secondaryContainer().col(),
            onSecondaryContainer = c.onSecondaryContainer().col(),
            tertiary = c.tertiary().col(),
            onTertiary = c.onTertiary().col(),
            tertiaryContainer = c.tertiaryContainer().col(),
            onTertiaryContainer = c.onTertiaryContainer().col(),
            background = c.background().col(),
            onBackground = c.onBackground().col(),
            surface = c.surface().col(),
            onSurface = c.onSurface().col(),
            surfaceVariant = c.surfaceVariant().col(),
            onSurfaceVariant = c.onSurfaceVariant().col(),
            surfaceTint = c.surfaceTint().col(),
            inverseSurface = c.inverseSurface().col(),
            inverseOnSurface = c.inverseOnSurface().col(),
            error = c.error().col(),
            onError = c.onError().col(),
            errorContainer = c.errorContainer().col(),
            onErrorContainer = c.onErrorContainer().col(),
            outline = c.outline().col(),
            outlineVariant = c.outlineVariant().col(),
            scrim = c.scrim().col(),
            surfaceBright = c.surfaceBright().col(),
            surfaceDim = c.surfaceDim().col(),
            surfaceContainer = c.surfaceContainer().col(),
            surfaceContainerHigh = c.surfaceContainerHigh().col(),
            surfaceContainerHighest = c.surfaceContainerHighest().col(),
            surfaceContainerLow = c.surfaceContainerLow().col(),
            surfaceContainerLowest = c.surfaceContainerLowest().col(),
            primaryFixed = c.primaryFixed().col(),
            primaryFixedDim = c.primaryFixedDim().col(),
            onPrimaryFixed = c.onPrimaryFixed().col(),
            onPrimaryFixedVariant = c.onPrimaryFixedVariant().col(),
            secondaryFixed = c.secondaryFixed().col(),
            secondaryFixedDim = c.secondaryFixedDim().col(),
            onSecondaryFixed = c.onSecondaryFixed().col(),
            onSecondaryFixedVariant = c.onSecondaryFixedVariant().col(),
            tertiaryFixed = c.tertiaryFixed().col(),
            tertiaryFixedDim = c.tertiaryFixedDim().col(),
            onTertiaryFixed = c.onTertiaryFixed().col(),
            onTertiaryFixedVariant = c.onTertiaryFixedVariant().col(),
        )
    }
}
