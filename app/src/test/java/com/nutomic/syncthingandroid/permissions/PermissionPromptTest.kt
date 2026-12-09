package com.nutomic.syncthingandroid.permissions

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.permissions.PermissionPrompt.Step
import com.nutomic.syncthingandroid.permissions.PermissionPrompt.Use
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
    fun blocked_onlyWhenDeniedWithoutRationale() {
        assertThat(PermissionPrompt.blocked(granted = false, showRationale = false)).isTrue()
        assertThat(PermissionPrompt.blocked(granted = false, showRationale = true)).isFalse()
        assertThat(PermissionPrompt.blocked(granted = true, showRationale = false)).isFalse()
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
        assertThat(s(Use.STORAGE.blockedTitle)).isEqualTo("Storage access is off")
        assertThat(s(Use.STORAGE.blockedBody))
            .isEqualTo("Turn on storage access for Syncthing-Fork in Android settings.")
    }

    // SPEC:ui-design:R44
    @Test
    fun openSettings_opensTheAppsInfoPage() {
        val intent = PermissionPrompt.appSettingsIntent(app)
        assertThat(intent.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(intent.data.toString()).isEqualTo("package:" + app.packageName)
    }
}
