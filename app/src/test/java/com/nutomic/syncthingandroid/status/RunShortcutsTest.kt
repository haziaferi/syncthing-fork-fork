package com.nutomic.syncthingandroid.status

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ShortcutManager
import android.content.res.Configuration
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.service.Constants
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RunShortcutsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // English resources, whatever the test machine's locale is.
        val res = context.resources
        val config = Configuration(res.configuration)
        config.setLocale(Locale.ENGLISH)
        @Suppress("DEPRECATION")
        res.updateConfiguration(config, res.displayMetrics)
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        GlanceSurfaces.resetForTest()
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
        RunShortcuts.publishesForTest = null
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun published() =
        context.getSystemService(ShortcutManager::class.java).dynamicShortcuts.sortedBy { it.rank }

    // SPEC:ui-design:R27
    @Test
    fun forForce_followRules_runAnywayAndPause() {
        assertThat(RunShortcuts.forForce(Constants.BTNSTATE_NO_FORCE_START_STOP))
            .containsExactly(StateAction.RUN_ANYWAY, StateAction.PAUSE).inOrder()
    }

    // SPEC:ui-design:R27
    @Test
    fun forForce_runAnyway_pauseAndFollowRules() {
        assertThat(RunShortcuts.forForce(Constants.BTNSTATE_FORCE_START))
            .containsExactly(StateAction.PAUSE, StateAction.FOLLOW_RULES).inOrder()
    }

    // SPEC:ui-design:R27
    @Test
    fun forForce_pause_runAnywayAndFollowRules() {
        assertThat(RunShortcuts.forForce(Constants.BTNSTATE_FORCE_STOP))
            .containsExactly(StateAction.RUN_ANYWAY, StateAction.FOLLOW_RULES).inOrder()
    }

    // SPEC:ui-design:R27
    @Test
    fun update_fourShortcuts_inOrder() {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_START)
            .commit()

        RunShortcuts.update(context)

        val shortcuts = published()
        assertThat(shortcuts.map { it.id })
            .containsExactly("state_PAUSE", "state_FOLLOW_RULES", "device_id", "add_device").inOrder()
        assertThat(shortcuts.map { it.shortLabel.toString() })
            .containsExactly("Pause", "Follow rules", "Device ID", "Add device").inOrder()
        assertThat(shortcuts.map { it.longLabel.toString() })
            .containsExactly("Pause", "Follow rules", "Show device ID", "Add device").inOrder()
        assertThat(shortcuts.map { it.rank }).containsExactly(0, 1, 2, 3).inOrder()
        for (shortcut in shortcuts) {
            val intent = shortcut.intent!!
            assertThat(intent.component)
                .isEqualTo(ComponentName(context, ShortcutActivity::class.java))
            assertThat(intent.action).isEqualTo(context.packageName + ".SHORTCUT")
            assertThat(intent.getStringExtra("shortcut")).isEqualTo(shortcut.id)
        }
    }

    // SPEC:ui-design:R27
    @Test
    fun update_onTv_publishesNone() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)

        RunShortcuts.update(context)

        assertThat(published()).isEmpty()
    }

    // SPEC:ui-design:R27
    @Test
    fun install_forceChange_republishes() {
        GlanceSurfaces.install(context)
        idle()
        assertThat(published().map { it.id })
            .containsExactly("state_RUN_ANYWAY", "state_PAUSE", "device_id", "add_device").inOrder()

        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_STOP)
            .commit()
        idle()

        assertThat(published().map { it.id })
            .containsExactly("state_RUN_ANYWAY", "state_FOLLOW_RULES", "device_id", "add_device").inOrder()
    }

    // SPEC:ui-design:R27
    @Test
    fun install_localeChange_republishesLabels() {
        GlanceSurfaces.install(context)
        idle()
        val res = context.resources
        val italian = Configuration(res.configuration)
        italian.setLocale(Locale.ITALIAN)
        @Suppress("DEPRECATION")
        res.updateConfiguration(italian, res.displayMetrics)

        (context as Application).onConfigurationChanged(italian)
        idle()

        assertThat(published().map { it.shortLabel.toString() })
            .containsExactly("Forza avvio", "Pausa", "Il mio ID", "Aggiungi")
            .inOrder()
        assertThat(published().map { it.longLabel.toString() })
            .containsExactly("Esegui comunque", "Metti in pausa", "Mostra ID dispositivo", "Aggiungi dispositivo")
            .inOrder()
        // Launchers cut a short label past about 10 characters; "Forza avvio" is the agreed one over.
        assertThat(published().map { it.shortLabel.toString().length }.max()).isAtMost(11)
    }

    // SPEC:ui-design:R27
    @Test
    fun update_sameSet_doesNotRepublish() {
        var publishes = 0
        RunShortcuts.publishesForTest = { publishes++ }

        RunShortcuts.update(context)
        assertThat(publishes).isEqualTo(1)
        // A dark mode switch or a process start publishes the same ids and labels again.
        RunShortcuts.update(context)
        RunShortcuts.update(context)
        assertThat(publishes).isEqualTo(1)

        // A force change publishes other ids.
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_FORCE_STOP)
            .commit()
        RunShortcuts.update(context)
        assertThat(publishes).isEqualTo(2)
        RunShortcuts.update(context)
        assertThat(publishes).isEqualTo(2)

        // A language change publishes other labels.
        val res = context.resources
        val italian = Configuration(res.configuration)
        italian.setLocale(Locale.ITALIAN)
        @Suppress("DEPRECATION")
        res.updateConfiguration(italian, res.displayMetrics)
        RunShortcuts.update(context)
        assertThat(publishes).isEqualTo(3)
        assertThat(published().map { it.shortLabel.toString() }.first()).isEqualTo("Forza avvio")
    }
}
