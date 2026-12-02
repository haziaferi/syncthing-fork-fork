package com.nutomic.syncthingandroid.settings

import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.theme.BrandScheme
import com.nutomic.syncthingandroid.theme.Contrast
import com.nutomic.syncthingandroid.theme.StatusColors
import com.nutomic.syncthingandroid.util.CertificateValidator
import org.junit.Test

/** The certificate check icons take the theme's status colours and clear 3:1 on the page. */
class CertificateCheckTintTest {

    // SPEC:ui-design:R06
    @Test
    fun checkTint_usesStatusColours() {
        for (dark in listOf(false, true)) {
            val st = StatusColors.brand(dark)
            assertThat(checkTint(CertificateValidator.Status.PASS, st)).isEqualTo(st.success)
            assertThat(checkTint(CertificateValidator.Status.WARN, st)).isEqualTo(st.warning)
            assertThat(checkTint(CertificateValidator.Status.FAIL, st)).isEqualTo(st.error)
        }
    }

    // SPEC:ui-design:R36
    @Test
    fun checkTint_reachesThreeToOne_onSurface() {
        for (dark in listOf(false, true)) {
            val st = StatusColors.brand(dark)
            val surface = (if (dark) BrandScheme.dark else BrandScheme.light).surface.toArgb()
            for (status in CertificateValidator.Status.values()) {
                assertWithMessage("$status dark=$dark")
                    .that(Contrast.ratio(checkTint(status, st).toArgb(), surface)).isAtLeast(3.0)
            }
        }
    }
}
