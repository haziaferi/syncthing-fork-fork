package com.nutomic.syncthingandroid.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The notifications for a device that wants to connect and a folder a device wants to share: with
 * several open at once, each one's buttons act on its own device or folder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RequestNotificationTest {

    private lateinit var manager: NotificationManager
    private lateinit var handler: NotificationHandler

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        handler = NotificationHandler(context, PreferenceManager.getDefaultSharedPreferences(context))
    }

    /** The posted request that names [text]. */
    private fun posted(text: String): Notification = shadowOf(manager).allNotifications
        .single { it.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains(text) }

    private fun intentOf(pending: PendingIntent): Intent = shadowOf(pending).savedIntent

    private fun ignoreOf(text: String): Intent = intentOf(posted(text).actions[1].actionIntent)

    @Test
    fun twoDevices_ignoreActsOnItsOwn() {
        handler.showDeviceConnectNotification("AAAAAAA-1", "Phone A", "tcp://10.0.0.1")
        handler.showDeviceConnectNotification("BBBBBBB-2", "Phone B", "tcp://10.0.0.2")

        val a = ignoreOf("Phone A")
        assertThat(a.action).isEqualTo(SyncthingService.ACTION_IGNORE_DEVICE)
        assertThat(a.getStringExtra(SyncthingService.EXTRA_DEVICE_ID)).isEqualTo("AAAAAAA-1")
        assertThat(ignoreOf("Phone B").getStringExtra(SyncthingService.EXTRA_DEVICE_ID)).isEqualTo("BBBBBBB-2")
    }

    @Test
    fun twoDevices_ignoreClosesItsOwnNotification() {
        handler.showDeviceConnectNotification("AAAAAAA-1", "Phone A", "tcp://10.0.0.1")
        handler.showDeviceConnectNotification("BBBBBBB-2", "Phone B", "tcp://10.0.0.2")

        handler.cancelConsentNotification(
            ignoreOf("Phone A").getIntExtra(SyncthingService.EXTRA_NOTIFICATION_ID, 0))

        assertThat(shadowOf(manager).allNotifications).containsExactly(posted("Phone B"))
    }

    @Test
    fun twoFolders_ignoreActsOnItsOwn() {
        handler.showFolderShareNotification("DEV", "Phone A", "photos-id", "Photos", false, false, true)
        handler.showFolderShareNotification("DEV", "Phone A", "music-id", "Music", false, false, true)

        val photos = ignoreOf("Photos")
        assertThat(photos.action).isEqualTo(SyncthingService.ACTION_IGNORE_FOLDER)
        assertThat(photos.getStringExtra(SyncthingService.EXTRA_FOLDER_ID)).isEqualTo("photos-id")
        assertThat(ignoreOf("Music").getStringExtra(SyncthingService.EXTRA_FOLDER_ID)).isEqualTo("music-id")
    }

    /** Below 1000 are the app's own ids: 1 and 4 persistent, 9 crash, 10 permission, 20 backup. */
    @Test
    fun requestIds_stayOutOfTheReservedOnes() {
        val texts = (0 until 5000).map { "Device \"phone $it\" wants to connect" }
        // Half of all texts hash below zero, which is what the ids got wrong.
        assertThat(texts.any { it.hashCode() < 0 }).isTrue()
        for (text in texts) {
            assertWithMessage(text).that(handler.getNotificationIdFromText(text)).isIn(1000..1999)
        }
    }
}
