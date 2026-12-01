package com.nutomic.syncthingandroid.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class DialogColoursTest {

    private val seeds = listOf(0xff0f8ecc.toInt(), 0xffb3261e.toInt(), 0xff808080.toInt(), 0xff2e7d32.toInt())

    /** Every scheme the app can draw with: brand light and dark, and wallpaper at both levels. */
    private fun schemes(): List<Pair<String, ColorScheme>> =
        listOf("brand light" to BrandScheme.light, "brand dark" to BrandScheme.dark) +
            seeds.flatMap { seed ->
                listOf(false, true).flatMap { dark ->
                    listOf(0.5, 1.0).map { level ->
                        "wallpaper seed=${Integer.toHexString(seed)} dark=$dark level=$level" to
                            WallpaperScheme.colorScheme(seed, dark, level)
                    }
                }
            }

    private fun ratio(fg: Color, bg: Color) = Contrast.ratio(fg.toArgb(), bg.toArgb())

    // SPEC:ui-design:R36
    @Test
    fun dialogTextAndErrorText_reachSevenToOneOnTheDialog() {
        val failures = mutableListOf<String>()
        for ((name, s) in schemes()) {
            val bg = DialogColours.container(s)
            val text = ratio(DialogColours.text(s), bg)
            val error = ratio(DialogColours.errorText(s), bg)
            val action = ratio(DialogColours.action(s), bg)
            if (text < 7.0) failures += "$name text %.2f".format(text)
            if (error < 7.0) failures += "$name error text %.2f".format(error)
            if (action < 7.0) failures += "$name button text %.2f".format(action)
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    // SPEC:ui-design:R36
    @Test
    fun dialogErrorIcon_reachesThreeToOneOnTheDialog() {
        val failures = mutableListOf<String>()
        for ((name, s) in schemes()) {
            val icon = ratio(DialogColours.errorIcon(s), DialogColours.container(s))
            if (icon < 3.0) failures += "$name error icon %.2f".format(icon)
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    // SPEC:ui-design:R36
    @Test
    fun container_isWhatAlertDialogDrawsOn() {
        assertWithMessage("brand light").that(DialogColours.container(BrandScheme.light))
            .isEqualTo(BrandScheme.light.surfaceContainerHigh)
        assertWithMessage("brand dark").that(DialogColours.container(BrandScheme.dark))
            .isEqualTo(BrandScheme.dark.surfaceContainerHigh)
    }
}
