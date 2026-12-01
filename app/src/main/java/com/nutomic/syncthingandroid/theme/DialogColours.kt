package com.nutomic.syncthingandroid.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Text colours for the fork's dialogs, on the dialog container (spec ui-design R36). The theme's
 * onSurfaceVariant and error stay below 7:1 on surfaceContainerHigh (brand 5.42:1 / 4.81:1 and
 * 5.40:1 / 4.82:1, light / dark), and onErrorContainer is meant for errorContainer (1.36:1 /
 * 1.65:1 here), so dialog text uses onSurface and an error shows its error colour on an icon.
 */
object DialogColours {

    /** The dialog container AlertDialog draws on. */
    fun container(scheme: ColorScheme): Color = scheme.surfaceContainerHigh

    /** Body, helper, label and supporting text. */
    fun text(scheme: ColorScheme): Color = scheme.onSurface

    /** Error text, such as "Restore failed: wrong password"; [errorIcon] marks it as an error. */
    fun errorText(scheme: ColorScheme): Color = scheme.onSurface

    /** The error icon beside error text; an icon needs 3:1. */
    fun errorIcon(scheme: ColorScheme): Color = scheme.error

    /** Button labels: the primary colour, as AlertDialog's text buttons draw them. */
    fun action(scheme: ColorScheme): Color = scheme.primary
}
