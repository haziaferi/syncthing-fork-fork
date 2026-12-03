package com.nutomic.syncthingandroid.fragments

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The Device ID dialog's Copy and Share buttons sit side by side only when each fits on one line
 * in half the width; otherwise they stack, so no label breaks mid-word (Italian "Condividi").
 * Widths are in px; the gap is 12.
 */
class CopyShareButtonsTest {

    // SPEC:ui-design:R36
    @Test
    fun bothFitInHalf_sideBySide() {
        assertThat(fitsSideBySide(listOf(120, 148), available = 322, gap = 12)).isTrue()
    }

    /**
     * Together they fit (120 + 168 + 12 = 300 of 322), which kept a weighted FlowRow on one line,
     * but each button only gets 155: "Condividi" broke mid-word at about 130% text.
     */
    // SPEC:ui-design:R36
    @Test
    fun oneTooWideForHalf_stacks_evenWhenTheSumFits() {
        assertThat(fitsSideBySide(listOf(120, 168), available = 322, gap = 12)).isFalse()
    }

    // SPEC:ui-design:R36
    @Test
    fun exactlyHalf_sideBySide() {
        assertThat(fitsSideBySide(listOf(155, 155), available = 322, gap = 12)).isTrue()
    }

    // SPEC:ui-design:R36
    @Test
    fun onePxOverHalf_stacks() {
        assertThat(fitsSideBySide(listOf(156, 100), available = 322, gap = 12)).isFalse()
    }
}
