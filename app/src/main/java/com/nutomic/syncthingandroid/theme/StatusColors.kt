package com.nutomic.syncthingandroid.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Colours for sync and folder state. The five status colours are semantic and fixed (the brand
 * palette's primary, muted and error roles, plus fixed warning and success, R05), so they stay
 * apart for colour-blind users whatever the wallpaper; wallpaper mode does not change them.
 *
 * Per SPEC:ui-design:R06, text may be drawn in a status colour only where it reaches 7:1 on every
 * surface it is drawn on; otherwise the colour goes on the icon and the word stays in the body-text colour.
 */
data class StatusColors(
    val running: Color,
    val paused: Color,
    val warning: Color,
    val error: Color,
    val success: Color,
) {
    companion object {
        fun brand(dark: Boolean): StatusColors {
            val scheme = if (dark) BrandScheme.dark else BrandScheme.light
            return StatusColors(
                running = scheme.primary,
                paused = scheme.onSurfaceVariant,
                // Warning and success are icon colours: 3:1 on every brand container (SPEC:ui-design:R36); the
                // wallpaper scheme moves its containers until they clear it too (ContrastFloors).
                warning = if (dark) Color(0xffffc107) else Color(0xffa47b00),
                error = scheme.error,
                success = if (dark) Color(0xff38863b) else Color(0xff277c3e),
            )
        }
    }
}

val LocalStatusColors = staticCompositionLocalOf { StatusColors.brand(false) }
