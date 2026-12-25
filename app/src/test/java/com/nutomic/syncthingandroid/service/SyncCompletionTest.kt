package com.nutomic.syncthingandroid.service

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.volley.RequestQueue
import com.android.volley.toolbox.NoCache
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.http.ApiRequest
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import java.net.URL
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * The sync percentage goes when the folder it came from is paused or removed: here another device
 * pulls from this one, so the folder is idle and Syncthing sends no new summary for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class SyncCompletionTest {

    /** A service that is never created, so nothing starts and nothing listens to the run state. */
    class FakeService : SyncthingService() {
        override fun getCurrentState(): State = State.ACTIVE
    }

    private val device = "AAAAAAA-BBBBBBB"
    private lateinit var api: RestApi

    @Before
    fun setUp() {
        LiveRunState.resetForTest()
        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        val service = Robolectric.buildService(FakeService::class.java).get()
        // The requests a config reload sends wait in a queue that never starts.
        ReflectionHelpers.setStaticField(ApiRequest::class.java, "sVolleyQueue", RequestQueue(NoCache(), { null }, 0))
        api = RestApi(service, URL("http://127.0.0.1:8384"), "key", {}, {})
    }

    @After
    fun tearDown() {
        ReflectionHelpers.setStaticField(ApiRequest::class.java, "sVolleyQueue", null)
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    private fun loadConfig(vararg folderIds: String) {
        val folders = folderIds.joinToString {
            """{"id":"$it","label":"$it","path":"/sdcard/$it","devices":[{"deviceID":"$device"}]}"""
        }
        val json = """{"version":37,"folders":[$folders],"devices":[{"deviceID":"$device","name":"Laptop"}]}"""
        ReflectionHelpers.callInstanceMethod<Void>(api, "onReloadConfigComplete",
            ClassParameter.from(String::class.java, json))
    }

    /** The laptop is connected and has 42% of "photos". */
    private fun laptopPulls() {
        loadConfig("photos", "music")
        api.updateRemoteDeviceConnected(device, true)
        api.setRemoteCompletionInfo(device, "photos", 58.0, 42.0)
        assertThat(LiveRunState.current().state).isEqualTo(RunState.SYNCING)
        assertThat(LiveRunState.current().syncCompletion).isEqualTo(42)
    }

    // SPEC:ui-design:R20
    @Test
    fun folderPaused_percentageGoes() {
        laptopPulls()

        api.updateLocalFolderPause("photos", true)

        assertThat(LiveRunState.current().state).isEqualTo(RunState.RUNNING)
        assertThat(LiveRunState.current().syncCompletion).isEqualTo(100)
        assertThat(api.getRemoteDeviceCompletion(device)).isEqualTo(100)
        assertThat(api.getRemoteDeviceNeedBytes(device)).isEqualTo(0.0)
    }

    // SPEC:ui-design:R20
    @Test
    fun otherFolderPaused_percentageStays() {
        laptopPulls()

        api.updateLocalFolderPause("music", true)

        assertThat(LiveRunState.current().syncCompletion).isEqualTo(42)
    }

    // SPEC:ui-design:R20
    @Test
    fun folderRemoved_percentageGoes() {
        laptopPulls()

        loadConfig("music")

        assertThat(LiveRunState.current().state).isEqualTo(RunState.RUNNING)
        assertThat(LiveRunState.current().syncCompletion).isEqualTo(100)
    }

    /** SyncthingService draws the notification once per run-state change; the API draws none. */
    // SPEC:ui-design:R24
    @Test
    fun percentageChange_doesNotDrawTheNotificationItself() {
        laptopPulls()

        val manager = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }
}
