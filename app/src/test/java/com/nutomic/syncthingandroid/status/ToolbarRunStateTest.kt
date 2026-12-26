package com.nutomic.syncthingandroid.status

import android.os.Looper
import android.widget.ImageView
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.SyncthingService
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The main screen's toolbar icon, on the real screen. Its colours are in ToolbarContrastTest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "en")
class ToolbarRunStateTest {

    @Before
    @After
    fun reset() = LiveRunState.resetForTest()

    // SPEC:ui-design:R06
    @Test
    fun mainScreen_iconFollowsTheRunState_whileVisible() {
        val screen = Robolectric.buildActivity(MainActivity::class.java).create().start().postCreate(null)
        val icon = screen.get().findViewById<ImageView>(R.id.forkRunState)
        fun word(): String {
            shadowOf(Looper.getMainLooper()).idle()
            return icon.contentDescription.toString()
        }
        assertThat(word()).isEqualTo("Not running")
        LiveRunState.onServiceState(SyncthingService.State.STARTING)
        assertThat(word()).isEqualTo("Starting")

        // Hidden, it stops listening; shown again, it catches up.
        screen.stop()
        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        assertThat(word()).isEqualTo("Starting")
        screen.start()
        assertThat(word()).isEqualTo("Running")
        screen.stop()
    }
}
