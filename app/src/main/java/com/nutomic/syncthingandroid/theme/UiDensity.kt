package com.nutomic.syncthingandroid.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Row and heading spacing; Compact halves the row padding (SPEC:ui-design:R09). */
enum class UiDensity(val key: String) {
    STANDARD("standard"),
    COMPACT("compact");

    /** The space above the text, which equals the space below it; lines below 1 count as 1. */
    fun rowPadding(lines: Int): Dp {
        val standardHalf = when {
            lines <= 1 -> 12
            lines == 2 -> 13
            lines <= 5 -> 14
            else -> 16
        }
        return (if (this == STANDARD) standardHalf else standardHalf / 2).dp
    }

    /**
     * The settings library's row padding above and below the text: one value for every row, as
     * the library cannot vary it by line count. Standard is 12 above and 13 below, 25 in all,
     * between [rowPadding]'s one-line 24 and two-line 26, so both stay within R09's 1 dp at any
     * screen density (a 12.5 dp half rounds to whole pixels and drifts). Compact's 6 + 6 is exact
     * for both. Rows of three lines or more come out 3 to 7 dp shorter than [rowPadding] says.
     */
    val settingsRowPaddingTop: Dp get() = if (this == STANDARD) 12.dp else 6.dp
    val settingsRowPaddingBottom: Dp get() = if (this == STANDARD) 13.dp else 6.dp

    // A heading's space above and below its text also takes in the neighbouring row's padding:
    // 20 + 13 = 33 and 4 + 12 = 16 in Standard, 12 + 6 = 18 and 2 + 6 = 8 in Compact.
    val headingSpaceAbove: Dp get() = if (this == STANDARD) 20.dp else 12.dp
    val headingSpaceBelow: Dp get() = if (this == STANDARD) 4.dp else 2.dp
    val horizontalMargin: Dp get() = 16.dp
}

val LocalUiDensity = staticCompositionLocalOf { UiDensity.STANDARD }
