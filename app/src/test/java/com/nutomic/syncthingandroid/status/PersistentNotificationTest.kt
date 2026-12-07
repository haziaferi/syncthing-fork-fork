package com.nutomic.syncthingandroid.status

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.NotificationHandler
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import com.nutomic.syncthingandroid.service.SyncthingService
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class PersistentNotificationTest {

    /** A service that reports a fixed state and is never created, so nothing starts. */
    class FakeService : SyncthingService() {
        var state = State.DISABLED
        override fun getCurrentState(): State = state
    }

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // English resources, whatever the test machine's locale is.
        val res = context.resources
        val config = android.content.res.Configuration(res.configuration)
        config.setLocale(Locale.ENGLISH)
        @Suppress("DEPRECATION")
        res.updateConfiguration(config, res.displayMetrics)
        LiveRunState.resetForTest()
    }

    @After
    fun tearDown() {
        LiveRunState.resetForTest()
    }

    private fun posted(): Notification {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val all = shadowOf(manager).allNotifications
        assertThat(all).hasSize(1)
        return all[0]
    }

    // SPEC:ui-design:R24
    @Test
    fun upgradedInstall_persistentChannelsBecomePrivateOnTheLockScreen() {
        // Upstream created these two channels hidden on the lock screen, and Android keeps a
        // channel's lock-screen setting once it exists, whatever the app asks for later.
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        for (id in listOf("01_syncthing_persistent", "03_syncthing_persistent_waiting")) {
            val old = NotificationChannel(id, id, NotificationManager.IMPORTANCE_MIN)
            old.lockscreenVisibility = NotificationCompat.VISIBILITY_SECRET
            manager.createNotificationChannel(old)
        }

        NotificationHandler(context, PreferenceManager.getDefaultSharedPreferences(context))

        val ids = manager.notificationChannels.map { it.id }
        assertThat(ids).containsNoneOf("01_syncthing_persistent", "03_syncthing_persistent_waiting")
        val persistent = manager.notificationChannels.filter { it.id.contains("persistent") }
        assertThat(persistent).hasSize(2)
        for (channel in persistent) {
            assertThat(channel.lockscreenVisibility).isEqualTo(NotificationCompat.VISIBILITY_PRIVATE)
        }
    }

    // SPEC:ui-design:R24
    @Test
    fun upgradedInstall_keepsAPersistentChannelTheUserTurnedOff() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel("01_syncthing_persistent", "old", NotificationManager.IMPORTANCE_NONE))
        manager.createNotificationChannel(
            NotificationChannel("03_syncthing_persistent_waiting", "old", NotificationManager.IMPORTANCE_MIN))

        NotificationHandler(context, PreferenceManager.getDefaultSharedPreferences(context))

        val byId = manager.notificationChannels.associateBy { it.id }
        assertThat(byId["01_syncthing_persistent_private"]!!.importance)
            .isEqualTo(NotificationManager.IMPORTANCE_NONE)
        assertThat(byId["03_syncthing_persistent_waiting_private"]!!.importance)
            .isEqualTo(NotificationManager.IMPORTANCE_MIN)
    }

    // SPEC:ui-design:R24
    @Test
    fun pausedOnMobileData_wordsButtonsAndLockScreen() {
        LiveRunState.onServiceState(SyncthingService.State.DISABLED)
        LiveRunState.onDecision(Decision(false, listOf(Reason.MOBILE_DATA_DISALLOWED), false, 0, true))
        val service = Robolectric.buildService(FakeService::class.java).get()
        val handler = NotificationHandler(context, PreferenceManager.getDefaultSharedPreferences(context))

        handler.updatePersistentNotification(service)

        val n = posted()
        assertThat(n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            .isEqualTo("Paused by your rules")
        assertThat(n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            .isEqualTo("On mobile data")
        assertThat(n.actions).hasLength(2)
        assertThat(n.actions[0].title.toString()).isEqualTo("Run anyway")
        assertThat(n.actions[1].title.toString()).isEqualTo("Exit")
        val public = n.publicVersion
        assertThat(public).isNotNull()
        assertThat(public.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            .isEqualTo("Paused by your rules")
        assertThat(public.extras.getCharSequence(Notification.EXTRA_TEXT)).isNull()
        assertThat(n.visibility).isEqualTo(NotificationCompat.VISIBILITY_PRIVATE)
    }
}
