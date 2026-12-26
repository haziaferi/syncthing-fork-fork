package com.nutomic.syncthingandroid.service

import android.app.Application
import android.content.Intent
import android.service.quicksettings.TileService
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.TileStarts
import com.nutomic.syncthingandroid.activities.PhotoShootActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The camera tile opens the camera screen. From Android 14 a tile may start an activity only with
 * startActivityAndCollapse and a PendingIntent; a plain start from the background does nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class QuickSettingsTileCameraTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val tile = Robolectric.buildService(QuickSettingsTileCamera::class.java).create().get()

    @Test
    fun tap_android14AndLater_startsThroughThePanel() {
        val starts = TileStarts.record(tile)

        tile.onClick()

        assertThat(shadowOf(app).nextStartedActivity).isNull()
        val pending = starts.single()
        assertThat(pending.isActivity).isTrue()
        assertThat(pending.isImmutable).isTrue()
        assertThat(shadowOf(pending).savedIntent.component?.className).isEqualTo(PhotoShootActivity::class.java.name)
    }

    @Test
    @Config(sdk = [30])
    fun tap_belowAndroid14_startsTheIntent() {
        tile.onClick()

        val started = shadowOf(app).nextStartedActivity
        assertThat(started.component?.className).isEqualTo(PhotoShootActivity::class.java.name)
        assertThat(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
    }

    @Test
    fun tap_onALockedPhone_unlocksFirst() {
        TileStarts.record(tile)
        shadowOf(tile as TileService).setLocked(true)

        tile.onClick()

        assertThat(tile.isLocked).isFalse()
    }
}
