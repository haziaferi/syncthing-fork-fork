package com.nutomic.syncthingandroid.activities

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * The scanner's camera prompt survives a rotation: Android answers a second request at once with
 * empty results while the first is open, which is not the user's refusal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class QRScannerActivityTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val camera = Manifest.permission.CAMERA
    private val requestCode = 888

    @Before
    fun setUp() = ShadowDialog.reset()

    private fun open(): ActivityController<QRScannerActivity> =
        Robolectric.buildActivity(QRScannerActivity::class.java).setup()

    private fun ActivityController<QRScannerActivity>.asked() = shadowOf(get()).lastRequestedPermission

    /** The activity Android creates in place of [old] when the phone turns. */
    private fun rotated(old: ActivityController<QRScannerActivity>): ActivityController<QRScannerActivity> {
        val state = Bundle()
        old.pause().saveInstanceState(state).stop().destroy()
        return Robolectric.buildActivity(QRScannerActivity::class.java).setup(state)
    }

    // SPEC:ui-design:R44
    @Test
    fun rotatedDuringThePrompt_doesNotAskAgain() {
        val first = open()
        assertThat(first.asked().requestedPermissions).asList().containsExactly(camera)

        val second = rotated(first)

        assertThat(second.asked()).isNull()
        assertThat(second.get().isFinishing).isFalse()

        second.get().onRequestPermissionsResult(
            requestCode, arrayOf(camera), intArrayOf(PackageManager.PERMISSION_DENIED))
        assertThat(second.get().isFinishing).isTrue()
    }

    // SPEC:ui-design:R44
    @Test
    fun interruptedPrompt_keepsTheScannerOpen_andAsksAgain() {
        val scanner = open()
        val firstRequest = scanner.asked()

        scanner.get().onRequestPermissionsResult(requestCode, emptyArray(), intArrayOf())

        assertThat(scanner.get().isFinishing).isFalse()
        scanner.pause().resume()
        assertThat(scanner.asked()).isNotSameInstanceAs(firstRequest)
    }

    // SPEC:ui-design:R44
    @Test
    fun rotatedDuringTheExplanation_explainsAgain() {
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(camera, true)
        val first = open()
        assertThat(first.asked()).isNull()
        assertThat(ShadowDialog.getLatestDialog()).isNotNull()
        val firstDialog = ShadowDialog.getLatestDialog()

        val second = rotated(first)

        assertThat(second.asked()).isNull()
        assertThat(ShadowDialog.getLatestDialog()).isNotSameInstanceAs(firstDialog)
        assertThat(ShadowDialog.getLatestDialog().isShowing).isTrue()
    }
}
