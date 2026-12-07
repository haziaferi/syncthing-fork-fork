package com.nutomic.syncthingandroid.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import me.zhanghai.compose.preference.PreferenceTheme
import me.zhanghai.compose.preference.preferenceTheme

/**
 * The settings library's theme with R09's row and heading spacing for [density]
 * (SPEC:ui-design:R09). Every settings screen gets it through `ProvidePreferenceLocals`.
 */
@Composable
fun densityPreferenceTheme(density: UiDensity = LocalUiDensity.current): PreferenceTheme = preferenceTheme(
    categoryPadding = PaddingValues(
        start = density.horizontalMargin,
        top = density.headingSpaceAbove,
        end = density.horizontalMargin,
        bottom = density.headingSpaceBelow,
    ),
    padding = PaddingValues(
        start = density.horizontalMargin,
        top = density.settingsRowPaddingTop,
        end = density.horizontalMargin,
        bottom = density.settingsRowPaddingBottom,
    ),
)
