package com.nutomic.syncthingandroid.service

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Schedule tile's label follows the sync duration setting. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class QuickSettingsTileScheduleTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun setDuration(minutes: Int) {
        PreferenceManager.getDefaultSharedPreferences(app).edit()
            .putBoolean(Constants.PREF_RUN_ON_TIME_SCHEDULE, true)
            .putString(Constants.PREF_SYNC_DURATION_MINUTES, minutes.toString())
            .commit()
    }

    @Test
    fun durationChanged_labelFollows_thoughTheStateIsTheSame() {
        // The tile is available only while the app's service runs.
        val running = ActivityManager.RunningServiceInfo()
        running.service = ComponentName(app, SyncthingService::class.java)
        shadowOf(app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).setServices(listOf(running))
        val service = Robolectric.buildService(QuickSettingsTileSchedule::class.java).create().get()
        service.qsTile.state = Tile.STATE_UNAVAILABLE
        setDuration(5)
        service.onStartListening()
        assertThat(service.qsTile.state).isEqualTo(Tile.STATE_INACTIVE)
        assertThat(service.qsTile.label).isEqualTo(app.getString(R.string.qs_schedule_label_minutes, 5))

        setDuration(30)
        service.onStartListening()

        assertThat(service.qsTile.state).isEqualTo(Tile.STATE_INACTIVE)
        assertThat(service.qsTile.label).isEqualTo(app.getString(R.string.qs_schedule_label_minutes, 30))
    }
}
