package com.nutomic.syncthingandroid.activities

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Screens that only the app itself opens are not exported, so no other app can start them:
 * the log shows device and folder names, and the camera screen takes photos into a synced
 * folder. Every caller in the app uses an explicit intent or a PendingIntent, which still work.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class UnexportedScreensTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun exported(activity: Class<*>): Boolean =
        app.packageManager.getActivityInfo(ComponentName(app, activity), PackageManager.MATCH_ALL).exported

    @Test
    fun logScreen_isNotExported() {
        assertThat(exported(LogActivity::class.java)).isFalse()
    }

    @Test
    fun cameraScreen_isNotExported() {
        assertThat(exported(PhotoShootActivity::class.java)).isFalse()
    }
}
