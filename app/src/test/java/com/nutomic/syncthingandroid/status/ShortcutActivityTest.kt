package com.nutomic.syncthingandroid.status

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.activities.DeviceActivity
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.onboarding.OnboardingActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.util.ConfigXmlTestSupport
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class ShortcutActivityTest {

    private lateinit var app: Application
    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        prefs = PreferenceManager.getDefaultSharedPreferences(app)
        prefs.edit().clear().commit()
        LiveRunState.resetForTest()
        // The storage check reads the primary external volume, which Robolectric has none of.
        ShadowEnvironment.addExternalDir("sdcard")
    }

    @After
    fun tearDown() {
        LiveRunState.resetForTest()
    }

    /** What the launcher activity needs to skip onboarding: permissions and a readable config. */
    private fun finishOnboarding() {
        shadowOf(app).grantPermissions(
            Manifest.permission.MANAGE_EXTERNAL_STORAGE,
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.ACCESS_LOCAL_NETWORK,
        )
        ConfigXmlTestSupport.installFixture(app, "basic.xml")
    }

    private fun launch(id: String?): ShortcutActivity {
        val intent = Intent(app, ShortcutActivity::class.java)
            .setAction(app.packageName + ".SHORTCUT")
        if (id != null) {
            intent.putExtra("shortcut", id)
        }
        val activity = Robolectric.buildActivity(ShortcutActivity::class.java, intent).create().get()
        assertThat(activity.isFinishing).isTrue()
        return activity
    }

    private fun force() = prefs.getInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, -1)

    // SPEC:ui-design:R27 — a shortcut opens no window of its own: a translucent window still
    // repainted the navigation bar for a moment on both phones.
    @Test
    fun theme_isNoDisplay() {
        val info = app.packageManager.getActivityInfo(ComponentName(app, ShortcutActivity::class.java), 0)

        assertThat(info.theme).isEqualTo(android.R.style.Theme_NoDisplay)
    }

    // SPEC:ui-design:R27
    @Test
    fun pause_storesForceStop_startsNothing() {
        finishOnboarding()

        val activity = launch("state_PAUSE")

        assertThat(force()).isEqualTo(Constants.BTNSTATE_FORCE_STOP)
        assertThat(shadowOf(app).nextStartedService).isNull()
        assertThat(shadowOf(activity).nextStartedActivity).isNull()
    }

    // SPEC:ui-design:R27
    @Test
    fun runAnyway_appExited_startsService() {
        finishOnboarding()
        assertThat(LiveRunState.current().serviceRunning).isFalse()

        val activity = launch("state_RUN_ANYWAY")

        assertThat(force()).isEqualTo(Constants.BTNSTATE_FORCE_START)
        val service = shadowOf(app).nextStartedService
        assertThat(service.component).isEqualTo(ComponentName(app, SyncthingService::class.java))
        assertThat(service.action).isEqualTo(SyncthingService.ACTION_START_IF_ALLOWED)
        assertThat(shadowOf(activity).nextStartedActivity).isNull()
    }

    // SPEC:ui-design:R27
    @Test
    fun followRules_appExited_startsService() {
        finishOnboarding()
        prefs.edit().putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_STOP).commit()

        launch("state_FOLLOW_RULES")

        assertThat(force()).isEqualTo(Constants.BTNSTATE_NO_FORCE_START_STOP)
        val service = shadowOf(app).nextStartedService
        assertThat(service.component).isEqualTo(ComponentName(app, SyncthingService::class.java))
    }

    // SPEC:ui-design:R27
    @Test
    fun runAnyway_serviceRunning_startsServiceAgain() {
        finishOnboarding()
        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        assertThat(LiveRunState.current().serviceRunning).isTrue()

        launch("state_RUN_ANYWAY")

        assertThat(force()).isEqualTo(Constants.BTNSTATE_FORCE_START)
        // A started service ignores a repeated start, as on every MainActivity create.
        val service = shadowOf(app).nextStartedService
        assertThat(service.component).isEqualTo(ComponentName(app, SyncthingService::class.java))
    }

    // SPEC:ui-design:R27
    @Test
    fun pause_serviceRunning_startsNothing() {
        finishOnboarding()
        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)

        launch("state_PAUSE")

        assertThat(force()).isEqualTo(Constants.BTNSTATE_FORCE_STOP)
        assertThat(shadowOf(app).nextStartedService).isNull()
    }

    // SPEC:ui-design:R27
    @Test
    fun serviceRunning_skipsOnboardingCheck() {
        // No permissions and no config: onboarding would be due, but a running service means
        // it is finished, and the check (which can rewrite config.xml) is not made.
        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        assertThat(Constants.getConfigFile(app).exists()).isFalse()

        val activity = launch("device_id")

        val started = shadowOf(activity).nextStartedActivity
        assertThat(started.component).isEqualTo(ComponentName(app, MainActivity::class.java))
        assertThat(Constants.getConfigFile(app).exists()).isFalse()
    }

    // SPEC:ui-design:R27
    @Test
    fun deviceId_opensMainWithExtra() {
        finishOnboarding()

        val activity = launch("device_id")

        val started = shadowOf(activity).nextStartedActivity
        assertThat(started.component).isEqualTo(ComponentName(app, MainActivity::class.java))
        assertThat(started.getBooleanExtra(MainActivity.EXTRA_SHOW_DEVICE_ID, false)).isTrue()
        assertThat(force()).isEqualTo(-1)
    }

    // SPEC:ui-design:R27
    @Test
    fun addDevice_opensDeviceFormWithScan() {
        finishOnboarding()

        val activity = launch("add_device")

        val started = shadowOf(activity).nextStartedActivity
        assertThat(started.component).isEqualTo(ComponentName(app, DeviceActivity::class.java))
        assertThat(started.getBooleanExtra(DeviceActivity.EXTRA_IS_CREATE, false)).isTrue()
        assertThat(started.getBooleanExtra(DeviceActivity.EXTRA_SCAN_QR, false)).isTrue()
        assertThat(force()).isEqualTo(-1)
    }

    // SPEC:ui-design:R27
    @Test
    fun beforeOnboarding_opensOnboarding() {
        for (id in listOf("state_PAUSE", "state_RUN_ANYWAY", "device_id", "add_device")) {
            val activity = launch(id)

            val started = shadowOf(activity).nextStartedActivity
            assertThat(started.component)
                .isEqualTo(ComponentName(app, OnboardingActivity::class.java))
        }
        assertThat(force()).isEqualTo(-1)
        assertThat(shadowOf(app).nextStartedService).isNull()
    }

    /** Left out in onboarding, which the launcher icon then skips too (OnboardingOptionalPermissionTest). */
    // SPEC:ui-design:R44
    @Test
    fun notificationsAndLocalNetworkLeftOut_theShortcutsWork() {
        finishOnboarding()
        val optional = arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.ACCESS_LOCAL_NETWORK)
        shadowOf(app).denyPermissions(*optional)
        val choices = app.getSharedPreferences("permission_prompt", Context.MODE_PRIVATE)
        choices.edit().putBoolean("declined_" + optional[0], true).commit()
        assertThat(shadowOf(launch("state_PAUSE")).nextStartedActivity.component)
            .isEqualTo(ComponentName(app, OnboardingActivity::class.java))

        choices.edit().putBoolean("declined_" + optional[1], true).commit()
        assertThat(shadowOf(launch("state_PAUSE")).nextStartedActivity).isNull()
        assertThat(force()).isEqualTo(Constants.BTNSTATE_FORCE_STOP)
    }

    // SPEC:ui-design:R27
    @Test
    fun unknown_doesNothing() {
        finishOnboarding()

        for (id in listOf("state_OPEN_STATUS", "nope", null)) {
            val activity = launch(id)

            assertThat(shadowOf(activity).nextStartedActivity).isNull()
        }
        assertThat(force()).isEqualTo(-1)
        assertThat(shadowOf(app).nextStartedService).isNull()
    }
}
