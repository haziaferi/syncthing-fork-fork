package com.nutomic.syncthingandroid.status

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class StatusDetailsTest {

    private lateinit var res: Resources

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        res = context.resources
    }

    private fun rows(
        uptimeSeconds: Long = 0,
        memoryBytes: Long = 0,
        inBytesPerSecond: Long = 0,
        inTotal: Long = 0,
        outBytesPerSecond: Long = 0,
        outTotal: Long = 0,
        announceConnected: Int = 0,
        announceTotal: Int = 0,
    ) = StatusDetails.rows(
        res, uptimeSeconds, memoryBytes, inBytesPerSecond, inTotal,
        outBytesPerSecond, outTotal, announceConnected, announceTotal,
    )

    private fun value(rows: List<DetailRow>, label: String) = rows.single { it.label == label }.value

    // SPEC:ui-design:R23
    @Test
    fun rows_labelsAndOrder() {
        assertThat(rows(announceConnected = 1, announceTotal = 2).map { it.label })
            .containsExactly("Uptime", "Memory", "Download", "Upload", "Announce servers")
            .inOrder()
    }

    // SPEC:ui-design:R23
    @Test
    fun announce_noServers_rowHidden() {
        assertThat(rows(announceTotal = 0).map { it.label })
            .containsExactly("Uptime", "Memory", "Download", "Upload")
            .inOrder()
    }

    // SPEC:ui-design:R23
    @Test
    fun uptime_format() {
        assertThat(value(rows(uptimeSeconds = 93_784), "Uptime")).isEqualTo("1d 02h 03m")
    }

    // SPEC:ui-design:R23
    @Test
    fun uptime_underOneDay_keepsZeros() {
        assertThat(value(rows(uptimeSeconds = 300), "Uptime")).isEqualTo("0d 00h 05m")
    }

    // SPEC:ui-design:R23
    @Test
    fun rate_underOneKiB_isZero() {
        val list = rows(inBytesPerSecond = 1023, inTotal = 2048, outBytesPerSecond = 2048, outTotal = 0)
        assertThat(value(list, "Download")).isEqualTo("0 B/s (2 KB)")
        assertThat(value(list, "Upload")).isEqualTo("2 KB/s (0 B)")
    }

    // SPEC:ui-design:R23
    @Test
    fun announce_twoOfThree() {
        assertThat(value(rows(announceConnected = 2, announceTotal = 3), "Announce servers"))
            .isEqualTo("2 of 3 connected")
    }
}
