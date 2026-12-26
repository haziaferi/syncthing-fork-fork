package com.nutomic.syncthingandroid.receiver

import android.app.Application
import android.app.ForegroundServiceStartNotAllowedException
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.InjectingApp
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The exported control receiver ignores intents that are not its own, instead of crashing. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class AppConfigReceiverTest {

    private val pkg = "com.example.app"

    @Test
    fun actionSuffix_ownActions() {
        assertThat(AppConfigReceiver.actionSuffix("$pkg.action.START", pkg)).isEqualTo(".action.START")
        assertThat(AppConfigReceiver.actionSuffix("$pkg.action.STOP", pkg)).isEqualTo(".action.STOP")
    }

    @Test
    fun actionSuffix_noneOrForeign() {
        assertThat(AppConfigReceiver.actionSuffix(null, pkg)).isNull()
        assertThat(AppConfigReceiver.actionSuffix("other.app.action.START", pkg)).isNull()
        // A regex would have matched the dots as any character.
        assertThat(AppConfigReceiver.actionSuffix("comXexampleXapp.action.START", pkg)).isNull()
    }

    @Test
    fun startServiceFromBroadcast_refusedInBackground_doesNotCrash() {
        val refusing = object : ContextWrapper(ApplicationProvider.getApplicationContext<Application>()) {
            override fun startForegroundService(service: Intent): ComponentName? =
                throw ForegroundServiceStartNotAllowedException("app is in the background")
        }
        assertThat(AppConfigReceiver.startServiceFromBroadcast(refusing)).isFalse()
    }

    @Test
    fun startServiceFromBroadcast_allowed_starts() {
        assertThat(AppConfigReceiver.startServiceFromBroadcast(ApplicationProvider.getApplicationContext<Application>()))
            .isTrue()
    }

    @Test
    fun onReceive_intentWithNoAction_doesNotCrash() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        // Returns before the app's dependency injection, which a plain Application lacks.
        AppConfigReceiver().onReceive(context, Intent())
    }

    // As the "Run anyway" and "Follow rules" shortcuts: a plain start leaves a Syncthing that ended
    // by itself stopped.
    @Test
    @Config(application = InjectingApp::class)
    fun startAndFollow_askTheServiceToStartSyncthing() {
        for ((action, force) in listOf(
            ".action.START" to Constants.BTNSTATE_FORCE_START,
            ".action.FOLLOW" to Constants.BTNSTATE_NO_FORCE_START_STOP,
        )) {
            val service = receive(action)
            assertThat(service?.component).isEqualTo(ComponentName(app(), SyncthingService::class.java))
            assertThat(service?.action).isEqualTo(SyncthingService.ACTION_START_IF_ALLOWED)
            assertThat(force()).isEqualTo(force)
        }
    }

    @Test
    @Config(application = InjectingApp::class)
    fun stop_storesTheChoiceAndStartsNothing() {
        assertThat(receive(".action.STOP")).isNull()
        assertThat(force()).isEqualTo(Constants.BTNSTATE_FORCE_STOP)
    }

    /** Sends the broadcast with service control turned on; returns the service start it led to. */
    private fun receive(action: String): Intent? {
        prefs().edit().putBoolean(Constants.PREF_BROADCAST_SERVICE_CONTROL, true).commit()
        AppConfigReceiver().onReceive(app(), Intent(app().packageName + action))
        return shadowOf(app()).nextStartedService
    }

    private fun app() = ApplicationProvider.getApplicationContext<Application>()

    private fun prefs() = PreferenceManager.getDefaultSharedPreferences(app())

    private fun force() = prefs().getInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, -1)
}
