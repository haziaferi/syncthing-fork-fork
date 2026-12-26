package com.nutomic.syncthingandroid.permissions

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.permissions.PermissionPrompt.Step
import com.nutomic.syncthingandroid.permissions.PermissionPrompt.Use
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowApplicationPackageManager

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class PermissionPromptTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    // SPEC:ui-design:R44
    @Test
    fun step_goExplainOrAsk() {
        assertThat(PermissionPrompt.step(granted = true, showRationale = false)).isEqualTo(Step.GO)
        assertThat(PermissionPrompt.step(granted = true, showRationale = true)).isEqualTo(Step.GO)
        assertThat(PermissionPrompt.step(granted = false, showRationale = true)).isEqualTo(Step.EXPLAIN)
        assertThat(PermissionPrompt.step(granted = false, showRationale = false)).isEqualTo(Step.ASK)
    }

    // SPEC:ui-design:R44
    @Test
    fun blocked_onlyWhenDeniedAgainWithoutRationale() {
        assertThat(PermissionPrompt.blocked(granted = false, showRationale = false, deniedBefore = true)).isTrue()
        assertThat(PermissionPrompt.blocked(granted = false, showRationale = true, deniedBefore = true)).isFalse()
        assertThat(PermissionPrompt.blocked(granted = true, showRationale = false, deniedBefore = true)).isFalse()
        // The first prompt closed without an answer also leaves no rationale: not blocked.
        assertThat(PermissionPrompt.blocked(granted = false, showRationale = false, deniedBefore = false)).isFalse()
    }

    // SPEC:ui-design:R44
    @Test
    fun blockedAfterDenial_notOnTheFirstDenial() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val camera = Manifest.permission.CAMERA
        assertThat(PermissionPrompt.blockedAfterDenial(activity, camera)).isFalse()
        assertThat(PermissionPrompt.blockedAfterDenial(activity, camera)).isTrue()
        // Each permission keeps its own record.
        assertThat(PermissionPrompt.blockedAfterDenial(activity, Manifest.permission.ACCESS_FINE_LOCATION)).isFalse()
    }

    /** From Android 11 this request has no prompt to close: with no rationale left, it is blocked for good. */
    // SPEC:ui-design:R44
    @Test
    fun blockedAfterDenial_locationAllTheTime_alreadyOnTheFirst() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val background = Manifest.permission.ACCESS_BACKGROUND_LOCATION
        assertThat(PermissionPrompt.blockedAfterDenial(activity, background)).isTrue()

        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(background, true)
        assertThat(PermissionPrompt.blockedAfterDenial(activity, background)).isFalse()
    }

    /** Up to Android 10 the prompt cannot be closed without an answer: no rationale means blocked. */
    // SPEC:ui-design:R44
    @Test
    @Config(sdk = [24, 29])
    fun blockedAfterDenial_upToAndroid10_alreadyOnTheFirst() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val permissions = listOf(
            Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        )
        for (permission in permissions) {
            shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(permission, true)
            assertThat(PermissionPrompt.blockedAfterDenial(activity, permission)).isFalse()
        }
        app.getSharedPreferences("permission_prompt", Context.MODE_PRIVATE).edit().clear().commit()
        for (permission in permissions) {
            shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(permission, false)
            assertThat(PermissionPrompt.blockedAfterDenial(activity, permission)).isTrue()
        }
    }

    /** Android can take a granted permission back (an unused app, "ask every time") and prompts anew. */
    // SPEC:ui-design:R44
    @Test
    fun deniedThenGranted_theNextDenialCountsAsTheFirst() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val camera = Manifest.permission.CAMERA
        PermissionPrompt.blockedAfterDenial(activity, camera)
        shadowOf(app).grantPermissions(camera)
        assertThat(PermissionPrompt.step(activity, camera)).isEqualTo(Step.GO)

        shadowOf(app).denyPermissions(camera)
        assertThat(PermissionPrompt.step(activity, camera)).isEqualTo(Step.ASK)

        assertThat(PermissionPrompt.blockedAfterDenial(activity, camera)).isFalse()
        assertThat(PermissionPrompt.blockedAfterDenial(activity, camera)).isTrue()
    }

    @Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
    class PhoneWithItsOwnWords : ShadowApplicationPackageManager() {
        @Implementation(minSdk = 30)
        fun getBackgroundPermissionOptionLabel(): CharSequence = "Permit always"
    }

    // SPEC:ui-design:R44
    @Test
    @Config(shadows = [PhoneWithItsOwnWords::class])
    fun allTheTimeLabel_isThisPhonesOwn() {
        assertThat(PermissionPrompt.allTheTimeLabel(app)).isEqualTo("Permit always")
    }

    // SPEC:ui-design:R44
    @Test
    fun words_matchTheSpec() {
        fun s(id: Int) = app.getString(id)
        assertThat(s(Use.CAMERA_QR.explainTitle)).isEqualTo("Allow camera access?")
        assertThat(s(Use.CAMERA_QR.explainBody))
            .isEqualTo("Syncthing-Fork uses the camera only to read a device ID from a QR code.")
        assertThat(s(Use.CAMERA_PHOTO.explainBody))
            .isEqualTo("Syncthing-Fork takes pictures with the camera into a synced folder.")
        assertThat(s(Use.LOCATION_WIFI.explainTitle)).isEqualTo("Allow location access?")
        assertThat(s(Use.LOCATION_WIFI.explainBody)).isEqualTo(
            "Android shows the Wi-Fi network's name only to apps with location access. " +
                "Syncthing-Fork uses it only to decide whether to run on the networks you chose."
        )
        assertThat(s(Use.STORAGE.explainTitle)).isEqualTo("Allow storage access?")
        assertThat(s(Use.STORAGE.explainBody))
            .isEqualTo("Syncthing-Fork needs storage access to read and write the folders it syncs.")
        assertThat(s(Use.CAMERA_QR.blockedTitle)).isEqualTo("Camera access is off")
        assertThat(s(Use.CAMERA_PHOTO.blockedBody))
            .isEqualTo("Turn on camera access for Syncthing-Fork in Android settings.")
        assertThat(s(Use.LOCATION_WIFI.blockedTitle)).isEqualTo("Location access is off")
        assertThat(s(Use.LOCATION_WIFI.blockedBody))
            .isEqualTo("Turn on location access for Syncthing-Fork in Android settings.")
        assertThat(s(Use.PRECISE_LOCATION_WIFI.explainTitle)).isEqualTo("Allow precise location?")
        assertThat(s(Use.PRECISE_LOCATION_WIFI.explainBody)).isEqualTo(
            "Android shows the Wi-Fi network's name only to apps with precise location. " +
                "Syncthing-Fork uses it only to decide whether to run on the networks you chose."
        )
        assertThat(s(Use.PRECISE_LOCATION_WIFI.blockedTitle)).isEqualTo("Precise location is off")
        assertThat(s(Use.PRECISE_LOCATION_WIFI.blockedBody)).isEqualTo(
            "Syncthing-Fork has approximate location only, which doesn't show the Wi-Fi network's name. " +
                "Turn on precise location for Syncthing-Fork in Android settings."
        )
        assertThat(s(Use.STORAGE.blockedTitle)).isEqualTo("Storage access is off")
        assertThat(s(Use.STORAGE.blockedBody))
            .isEqualTo("Turn on storage access for Syncthing-Fork in Android settings.")
        val always = PermissionPrompt.allTheTimeLabel(app)
        assertThat(always).isEqualTo("Allow all the time")
        assertThat(s(Use.BACKGROUND_LOCATION_WIFI.explainTitle)).isEqualTo("Allow location all the time?")
        assertThat(app.getString(Use.BACKGROUND_LOCATION_WIFI.explainBody, always)).isEqualTo(
            "With location allowed only while the app is open, Android hides the Wi-Fi network's name once you " +
                "leave the app, and Syncthing pauses. To keep it running on the networks you chose, select " +
                "\"Allow all the time\" next. Syncthing-Fork uses location only to read that name."
        )
        assertThat(s(Use.BACKGROUND_LOCATION_WIFI.blockedTitle))
            .isEqualTo("Location is allowed only while the app is open")
        assertThat(app.getString(Use.BACKGROUND_LOCATION_WIFI.blockedBody, always)).isEqualTo(
            "Android hides the Wi-Fi network's name once you leave the app, and Syncthing pauses. " +
                "In Android settings, set location for Syncthing-Fork to \"Allow all the time\"."
        )
        assertThat(s(Use.BACKGROUND_LOCATION_ONBOARDING.blockedTitle))
            .isEqualTo("Location is allowed only while the app is open")
        assertThat(app.getString(Use.BACKGROUND_LOCATION_ONBOARDING.blockedBody, always)).isEqualTo(
            "Android hides the Wi-Fi network's name once you leave the app. If you run Syncthing only on selected " +
                "Wi-Fi networks, it then pauses. In Android settings, set location for Syncthing-Fork to " +
                "\"Allow all the time\"."
        )
        assertThat(s(Use.NOTIFICATIONS.explainTitle)).isEqualTo("Continue without notifications?")
        assertThat(s(Use.NOTIFICATIONS.explainBody)).isEqualTo(
            "Syncthing still runs, but Syncthing-Fork can't tell you when a device wants to connect, a folder " +
                "is shared with you or something goes wrong. Connection and folder requests then show only in the Web GUI."
        )
        assertThat(s(Use.NOTIFICATIONS.blockedTitle)).isEqualTo("Notifications are off")
        assertThat(s(Use.NOTIFICATIONS.blockedBody))
            .isEqualTo("Turn on notifications for Syncthing-Fork in Android settings.")
        assertThat(s(Use.LOCAL_NETWORK.explainTitle)).isEqualTo("Continue without local network access?")
        assertThat(s(Use.LOCAL_NETWORK.explainBody)).isEqualTo(
            "Syncthing can't find or reach devices on your own network directly. " +
                "It can still sync with them over the internet, which is usually slower."
        )
        assertThat(s(Use.LOCAL_NETWORK.blockedTitle)).isEqualTo("Local network access is off")
        assertThat(s(Use.LOCAL_NETWORK.blockedBody)).isEqualTo(
            "In Android settings, turn on \"Nearby devices\" for Syncthing-Fork. " +
                "It includes access to the local network."
        )
    }

    // SPEC:ui-design:R44
    @Test
    fun openSettings_opensTheAppsInfoPage() {
        val intent = PermissionPrompt.appSettingsIntent(app)
        assertThat(intent.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(intent.data.toString()).isEqualTo("package:" + app.packageName)
    }
}
