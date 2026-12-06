package com.nutomic.syncthingandroid.status

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import com.nutomic.syncthingandroid.service.SyncthingService
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The Quick Settings tile can be tapped on a locked phone, so, like the notification's buttons
 * (R24), its tap asks to unlock before it changes the run state.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RunStateTileUnlockTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        LiveRunState.resetForTest()
        LiveRunState.onServiceState(SyncthingService.State.DISABLED)
        LiveRunState.onDecision(Decision(false, listOf(Reason.MOBILE_DATA_DISALLOWED), false, 0, true))
    }

    @After
    fun tearDown() {
        LiveRunState.resetForTest()
    }

    // SPEC:ui-design:R25
    @Test
    fun tapOnLockedPhone_unlocksFirst_thenRunsAnyway() {
        val tile = Robolectric.buildService(RunStateTile::class.java).create().get()
        shadowOf(tile).setLocked(true)

        tile.onClick()

        // Robolectric's unlockAndRun unlocks, then runs the action; a direct run leaves it locked.
        assertThat(tile.isLocked).isFalse()
        assertThat(PreferenceManager.getDefaultSharedPreferences(context)
            .getInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, -1)).isEqualTo(Constants.BTNSTATE_FORCE_START)
    }
}
