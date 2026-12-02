package com.nutomic.syncthingandroid.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import java.io.File

/**
 * Generates BrandScheme's constants: SchemeTonalSpot from #0f8ecc at contrast level 0.5, the R05
 * roles and surface-container steps pinned over it, then [ContrastFloors] (R36) for the roles that
 * follow from them (the on-container labels and their containers). Prints the Kotlin lines to paste
 * into BrandScheme.kt (or writes them to the file named by the first argument).
 */
object BrandSchemeGenerator {

    const val SEED = 0xff0f8ecc.toInt()
    const val CONTRAST = 0.5

    fun generate(dark: Boolean): ColorScheme {
        val base = WallpaperScheme.raw(SEED, dark, CONTRAST)
        fun c(light: Long, dk: Long) = Color((if (dark) dk else light).toInt())
        val surface = c(0xfff6fafd, 0xff0f1416)
        val onSurface = c(0xff0b2230, 0xffdfe8ee)
        // The container steps sit closer to surface than MCU's, so muted and error text keep 7:1 on
        // the highest step without merging into body text (R36); same hue as MCU's neutrals.
        val highest = c(0xffe0e3e8, 0xff2a2e32)
        val pinned = base.copy(
            surface = surface,
            background = surface,
            onSurface = onSurface,
            onBackground = onSurface,
            primary = c(0xff004872, 0xff68ccff),
            onPrimary = c(0xffffffff, 0xff0f1416),
            onSurfaceVariant = c(0xff3c4b54, 0xffa8bdc9),
            error = c(0xff970010, 0xffffa197),
            surfaceContainerLowest = c(0xffffffff, 0xff05080b),
            surfaceContainerLow = c(0xfff1f4f9, 0xff1a1e22),
            surfaceContainer = c(0xffeaedf2, 0xff1f2327),
            surfaceContainerHigh = c(0xffe5e8ed, 0xff25292d),
            surfaceContainerHighest = highest,
            surfaceVariant = highest,
        )
        return ContrastFloors.apply(pinned)
    }

    fun render(): String = buildString {
        for (dark in listOf(false, true)) {
            appendLine(if (dark) "    val dark: ColorScheme = darkColorScheme(" else "    val light: ColorScheme = lightColorScheme(")
            for ((name, argb) in generate(dark).roleMap()) {
                appendLine("        $name = Color(0x%08x),".format(argb))
            }
            appendLine("    )")
            appendLine()
        }
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val text = render()
        if (args.isNotEmpty()) File(args[0]).writeText(text) else print(text)
    }
}
